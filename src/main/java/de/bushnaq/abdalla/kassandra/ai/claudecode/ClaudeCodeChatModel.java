/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai.claudecode;

import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.util.FileSystemUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.core.scheduler.Schedulers;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

/**
 * Chat model that runs the locally installed Claude Code CLI with the signed-in user's own subscription.
 * <p>
 * Claude Code executes its own tool loop. The tools of each request are offered through
 * {@link ClaudeCodeMcpController}, and only the final answer is returned, so callers never see tool-call responses.
 * The model is read from the settings for every request; model, temperature, seed and token limits in the
 * prompt's options describe local models and are ignored.
 */
@Slf4j
public class ClaudeCodeChatModel implements ChatModel {
    private static final String                DEFAULT_SYSTEM_PROMPT = "Follow the user's instructions exactly.";
    private static final List<String>          REMOVED_ENVIRONMENT   = List.of("ANTHROPIC_API_KEY", "ANTHROPIC_AUTH_TOKEN",
            "ANTHROPIC_BASE_URL", "CLAUDE_CODE_USE_BEDROCK", "CLAUDE_CODE_USE_VERTEX", "CLAUDE_CODE_USE_FOUNDRY");
    private static final String                SERVER_NAME           = "kassandra";
    private static final int                   STDERR_LIMIT          = 2000;
    private static final String                TOKEN_VARIABLE        = "KASSANDRA_MCP_TOKEN";
    private final        List<String>          command;
    private final        JsonMapper            jsonMapper            = JsonMapper.builder().build();
    private final        IntSupplier           serverPort;
    private final        ServerSettingsService serverSettingsService;
    private final        ClaudeCodeToolRuns    toolRuns;

    /**
     * Creates the model.
     *
     * @param command               Claude Code executable, optionally followed by leading arguments
     * @param serverSettingsService administrator-managed settings
     * @param toolRuns              registry of tools available to active runs
     * @param serverPort            supplies the local HTTP port once the server has started
     */
    public ClaudeCodeChatModel(List<String> command, ServerSettingsService serverSettingsService,
                               ClaudeCodeToolRuns toolRuns, IntSupplier serverPort) {
        this.command               = List.copyOf(command);
        this.serverSettingsService = serverSettingsService;
        this.toolRuns              = toolRuns;
        this.serverPort            = serverPort;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ChatResponse call(Prompt prompt) {
        // Blocking on the stream lets an interrupted caller cancel it, which also stops the process.
        List<ChatResponse> responses = stream(prompt).collectList().block();
        String text = responses == null ? "" : responses.stream()
                .map(response -> response.getResult().getOutput().getText())
                .collect(Collectors.joining());
        return response(text, model());
    }

    private List<String> arguments(Path systemPrompt, Path mcpConfig, String model, boolean hasTools, String outputSchema) {
        List<String> arguments = new ArrayList<>(command);
        arguments.addAll(List.of("-p", "--model=" + model, "--output-format", "stream-json", "--verbose",
                "--include-partial-messages", "--restricted", "--strict-mcp-config", "--mcp-config", mcpConfig.toString(),
                "--tools=", "--permission-mode", "dontAsk", "--no-session-persistence", "--disable-slash-commands",
                "--system-prompt-file", systemPrompt.toString()));
        if (hasTools) {
            arguments.addAll(List.of("--allowedTools", "mcp__" + SERVER_NAME + "__*"));
        }
        if (outputSchema != null && !outputSchema.isBlank()) {
            // The CLI rejects schemas that name a JSON Schema version.
            ObjectNode schema = (ObjectNode) jsonMapper.readTree(outputSchema);
            schema.remove("$schema");
            arguments.addAll(List.of("--json-schema", quote(schema.toString())));
        }
        return arguments;
    }

    private String conversation(Prompt prompt) {
        List<Message> messages = prompt.getInstructions().stream()
                .filter(message -> message.getMessageType() != MessageType.SYSTEM)
                .toList();
        if (messages.isEmpty()) {
            throw new IllegalArgumentException("The prompt contains no user message");
        }
        String latest = messages.getLast().getText();
        if (messages.size() == 1) {
            return latest;
        }
        StringBuilder text = new StringBuilder("Earlier messages of this conversation, for context:\n<conversation_history>\n");
        for (Message message : messages.subList(0, messages.size() - 1)) {
            String role = message.getMessageType().getValue();
            text.append('<').append(role).append(">\n").append(message.getText()).append("\n</").append(role).append(">\n");
        }
        return text.append("</conversation_history>\n\nRespond to this latest message:\n").append(latest).toString();
    }

    private static void deleteQuietly(Path directory) {
        try {
            FileSystemUtils.deleteRecursively(directory);
        } catch (IOException e) {
            log.warn("Could not delete temporary Claude Code files in {}: {}", directory, e.getMessage());
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ChatOptions getOptions() {
        // ChatClient only passes on tools and output schemas that the model's own options support.
        return OpenAiChatOptions.builder().model(model()).build();
    }

    private static void kill(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private String mcpConfig(boolean hasTools) {
        var root    = jsonMapper.createObjectNode();
        var servers = root.putObject("mcpServers");
        if (hasTools) {
            // The CLI expands the variable, which keeps the token out of files and command lines.
            servers.putObject(SERVER_NAME)
                    .put("type", "http")
                    .put("url", "http://127.0.0.1:" + serverPort.getAsInt() + ClaudeCodeMcpController.PATH)
                    .putObject("headers").put("Authorization", "Bearer ${" + TOKEN_VARIABLE + "}");
        }
        return root.toString();
    }

    private String model() {
        return serverSettingsService.value(Keys.CLAUDE_CODE_MODEL).trim();
    }

    private JsonNode parse(String line) {
        try {
            return jsonMapper.readTree(line);
        } catch (JacksonException e) {
            log.debug("Ignoring non-JSON Claude Code output: {}", line);
            return jsonMapper.createObjectNode();
        }
    }

    /**
     * Escapes quotation marks, which Java passes to Windows processes unescaped.
     */
    private static String quote(String argument) {
        return System.getProperty("os.name").startsWith("Windows")
                ? argument.replaceAll("(\\\\*)\"", "$1$1\\\\\"") : argument;
    }

    private static ChatResponse response(String text, String model) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
                ChatResponseMetadata.builder().model(model).build());
    }

    private void run(Prompt prompt, FluxSink<ChatResponse> sink) throws IOException, InterruptedException {
        List<ToolCallback>  tools   = List.of();
        Map<String, Object> context = Map.of();
        if (prompt.getOptions() instanceof ToolCallingChatOptions options) {
            tools   = options.getToolCallbacks() == null ? tools : options.getToolCallbacks();
            context = options.getToolContext() == null ? context : options.getToolContext();
        }
        String outputSchema = prompt.getOptions() instanceof StructuredOutputChatOptions options ? options.getOutputSchema() : null;
        String model        = model();
        if (!model.matches("[A-Za-z0-9][A-Za-z0-9._:/@\\[\\]-]*")) {
            throw new IllegalStateException("Invalid Claude Code model name: " + model);
        }
        int    timeout      = Integer.parseInt(serverSettingsService.value(Keys.CLAUDE_CODE_TIMEOUT_SECONDS));
        String systemPrompt = prompt.getInstructions().stream()
                .filter(SystemMessage.class::isInstance)
                .map(Message::getText)
                .collect(Collectors.joining("\n\n"));
        String input = conversation(prompt);
        Path   files = Files.createTempDirectory("kassandra-claude-code-");
        try (ClaudeCodeToolRuns.Run toolRun = toolRuns.open(tools, context)) {
            // An empty working directory keeps project files and instructions out of the request.
            Path workingDirectory = Files.createDirectory(files.resolve("work"));
            Path systemPromptFile = Files.writeString(files.resolve("system-prompt.txt"),
                    systemPrompt.isBlank() ? DEFAULT_SYSTEM_PROMPT : systemPrompt);
            Path           mcpConfigFile = Files.writeString(files.resolve("mcp.json"), mcpConfig(!tools.isEmpty()));
            ProcessBuilder builder       = new ProcessBuilder(arguments(systemPromptFile, mcpConfigFile, model, !tools.isEmpty(), outputSchema));
            builder.directory(workingDirectory.toFile());
            Map<String, String> environment = builder.environment();
            environment.keySet().removeIf(name -> REMOVED_ENVIRONMENT.contains(name.toUpperCase(java.util.Locale.ROOT)));
            environment.put(TOKEN_VARIABLE, toolRun.token());
            environment.put("CLAUDE_CODE_DISABLE_CLAUDE_MDS", "1");
            environment.put("CLAUDE_CODE_DISABLE_AUTO_MEMORY", "1");
            environment.put("CLAUDE_CODE_MCP_AUTO_BACKGROUND_MS", "0");
            environment.put("ENABLE_TOOL_SEARCH", "false");
            environment.put("MAX_MCP_OUTPUT_TOKENS", "100000");
            Process process;
            try {
                process = builder.start();
            } catch (IOException e) {
                throw new IllegalStateException("Could not start Claude Code ('" + command.getFirst()
                        + "'). Install it or set kassandra.claude-code.path to its full path.", e);
            }
            try {
                sink.onDispose(() -> kill(process));
                runProcess(process, input, model, timeout, !tools.isEmpty(), sink);
            } finally {
                kill(process);
                process.waitFor(5, TimeUnit.SECONDS);
            }
        } finally {
            deleteQuietly(files);
        }
    }

    private void runProcess(Process process, String input, String model, int timeout, boolean hasTools,
                            FluxSink<ChatResponse> sink) throws IOException, InterruptedException {
        AtomicBoolean timedOut = new AtomicBoolean();
        StringBuffer  stderr   = new StringBuffer();
        Thread errorReader = Thread.startVirtualThread(() -> {
            try (BufferedReader reader = process.errorReader(StandardCharsets.UTF_8)) {
                for (String line; (line = reader.readLine()) != null; ) {
                    if (stderr.length() < STDERR_LIMIT) {
                        stderr.append(line).append('\n');
                    }
                }
            } catch (IOException | UncheckedIOException e) {
                log.debug("Claude Code error output ended: {}", e.getMessage());
            }
        });
        Thread.startVirtualThread(() -> {
            try {
                if (!process.waitFor(timeout, TimeUnit.SECONDS)) {
                    timedOut.set(true);
                    kill(process);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        JsonNode result  = null;
        boolean  emitted = false;
        try {
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(input.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                // The process ended early; its own output explains why.
                log.debug("Claude Code closed its input: {}", e.getMessage());
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            for (String line; result == null && (line = reader.readLine()) != null; ) {
                JsonNode event = parse(line);
                switch (event.path("type").asString("")) {
                    case "system" -> {
                        if (hasTools && "init".equals(event.path("subtype").asString(""))) {
                            verifyToolServer(event);
                        }
                    }
                    case "stream_event" -> {
                        // With tools, text before a tool call is commentary; the result holds the answer.
                        JsonNode delta = event.path("event").path("delta");
                        String   text  = delta.path("text").asString("");
                        if (!hasTools && "text_delta".equals(delta.path("type").asString("")) && !text.isEmpty()) {
                            emitted = true;
                            sink.next(response(text, model));
                        }
                    }
                    case "result" -> result = event;
                    default -> {
                    }
                }
            }
        } catch (IOException e) {
            if (!timedOut.get() && !sink.isCancelled()) {
                throw e;
            }
        }
        if (sink.isCancelled()) {
            return;
        }
        if (timedOut.get()) {
            throw new IllegalStateException("Claude Code did not finish within " + timeout + " seconds.");
        }
        if (result == null) {
            process.waitFor(5, TimeUnit.SECONDS);
            errorReader.join(1000);
            throw new IllegalStateException("Claude Code ended without an answer: "
                    + (stderr.isEmpty() ? "no error output" : stderr.toString().trim()));
        }
        String answer = result.path("result").asString("");
        if (result.path("is_error").asBoolean(false) || !"success".equals(result.path("subtype").asString(""))) {
            throw new IllegalStateException("Claude Code failed: "
                    + (answer.isBlank() ? result.path("subtype").asString("unknown error") : answer));
        }
        log.info("Claude Code finished: model={}, turns={}, duration={}ms", model,
                result.path("num_turns").asInt(0), result.path("duration_ms").asLong(0));
        if (!emitted) {
            sink.next(response(answer, model));
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.<ChatResponse>create(sink -> {
            try {
                run(prompt, sink);
                sink.complete();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                sink.error(new IllegalStateException("Interrupted while waiting for Claude Code", e));
            } catch (IOException | RuntimeException e) {
                sink.error(e);
            }
            // The producer blocks its thread, so demand must not be routed through that thread.
        }).subscribeOn(Schedulers.boundedElastic(), false);
    }

    private void verifyToolServer(JsonNode init) {
        for (JsonNode server : init.path("mcp_servers")) {
            if (SERVER_NAME.equals(server.path("name").asString(""))) {
                String status = server.path("status").asString("");
                if ("connected".equals(status) || "pending".equals(status)) {
                    return;
                }
                throw new IllegalStateException("Claude Code could not connect to Kassandra's tools (status: " + status + ").");
            }
        }
        throw new IllegalStateException("Claude Code did not load Kassandra's tools.");
    }
}
