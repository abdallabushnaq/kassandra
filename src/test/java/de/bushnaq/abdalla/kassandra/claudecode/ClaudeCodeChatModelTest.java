/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.claudecode;

import com.sun.net.httpserver.HttpServer;
import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeChatModel;
import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeMcpController;
import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeToolRuns;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.http.ResponseEntity;
import reactor.core.Disposable;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies the Claude Code chat model against a fake CLI process, without using a subscription.
 */
@Tag("UnitTest")
@Timeout(60)
public class ClaudeCodeChatModelTest {
    private final ServerSettingsService settings = mock(ServerSettingsService.class);
    @TempDir
    private       Path                  temp;
    private final ClaudeCodeToolRuns    toolRuns = new ClaudeCodeToolRuns();

    /**
     * Provides one data-changing tool.
     */
    public static class RenameTool {
        private final List<String> names = new ArrayList<>();

        /**
         * Records a new name.
         *
         * @param name new name
         * @return confirmation
         */
        @Tool(description = "Rename the product")
        public String rename(String name) {
            names.add(name);
            return "renamed to " + name;
        }
    }

    private String failure(String behaviour) {
        return assertThrows(IllegalStateException.class, () -> model(0, behaviour).call(new Prompt("Hi"))).getMessage();
    }

    private ClaudeCodeChatModel model(int port, String... behaviour) {
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", Path.of("target", "test-classes").toAbsolutePath().toString(), FakeClaude.class.getName()));
        command.addAll(List.of(behaviour));
        return new ClaudeCodeChatModel(command, settings, toolRuns, () -> port);
    }

    @BeforeEach
    void configureSettings() {
        when(settings.value(Keys.CLAUDE_CODE_MODEL)).thenReturn("haiku");
        when(settings.value(Keys.CLAUDE_CODE_TIMEOUT_SECONDS)).thenReturn("30");
    }

    @Test
    void sendsConversationWithConfiguredModelAndKeepsTokenOffCommandLine() {
        String answer = model(1234, "inspect").call(new Prompt(List.of(new SystemMessage("You are \"Kassandra\"."),
                new UserMessage("List products"), new AssistantMessage("Orion"), new UserMessage("Rename it")),
                OpenAiChatOptions.builder().model("local-model").build())).getResult().getOutput().getText();

        assertTrue(answer.contains("--model=haiku"), answer);
        assertFalse(answer.contains("local-model"), answer);
        assertTrue(answer.contains("--tools= "), answer);
        assertFalse(answer.contains("--allowedTools"), answer);
        assertTrue(answer.contains("|system=You are \"Kassandra\".|"), answer);
        assertTrue(answer.contains("<user>\nList products\n</user>\n<assistant>\nOrion\n</assistant>"), answer);
        assertTrue(answer.contains("latest message:\nRename it|"), answer);
        String token = answer.replaceAll("(?s).*\\|token=([^|]+)\\|.*", "$1");
        assertEquals(43, token.length());
        assertEquals(answer.indexOf(token), answer.lastIndexOf(token), "The token must only be in the environment");
        assertTrue(toolRuns.find(token).isEmpty(), "The token must be revoked after the run");
    }

    @Test
    void changingTheModelSettingAppliesToTheNextRequest() {
        ClaudeCodeChatModel model = model(0, "inspect");
        assertTrue(model.call("Hi").contains("--model=haiku"));
        when(settings.value(Keys.CLAUDE_CODE_MODEL)).thenReturn("opus");
        assertTrue(model.call("Hi").contains("--model=opus"));
        assertEquals("opus", model.getOptions().getModel());
    }

    @Test
    void removesApiKeyFromTheProcess() {
        // Only meaningful when the test JVM itself has ANTHROPIC_API_KEY set; Java cannot change its own environment.
        assumeTrue(System.getenv("ANTHROPIC_API_KEY") != null);
        assertTrue(model(0, "inspect").call("Hi").contains("|key=null|"));
    }

    record Rating(int rating, String feedback) {
    }

    @Test
    void passesOutputSchemaIntact() {
        String answer = ChatClient.create(model(0, "inspect")).prompt("Rate it")
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT).options(OpenAiChatOptions.builder())
                .call().responseEntity(new BeanOutputConverter<>(Rating.class) {
                    @Override
                    public Rating convert(String text) {
                        return new Rating(1, text);
                    }
                }).entity().feedback();
        assertTrue(answer.contains("--json-schema {\""), answer);
        assertTrue(answer.contains("\"rating\":{\"type\":\"integer\""), answer);
        assertFalse(answer.contains("$schema"), answer);
    }

    @Test
    void rejectsModelNamesThatCouldAddArguments() {
        when(settings.value(Keys.CLAUDE_CODE_MODEL)).thenReturn("haiku\" --verbose");
        assertTrue(failure("inspect").contains("Invalid Claude Code model name"));
    }

    @Test
    void streamsTextWithoutTools() {
        List<String> chunks = model(0, "stream").stream("Hi").collectList().block();
        assertEquals(List.of("Grüße ", "🌍"), chunks);
    }

    @Test
    void callsWriteToolOnceAndReturnsOnlyTheFinalAnswer() throws Exception {
        ClaudeCodeMcpController controller = new ClaudeCodeMcpController(toolRuns, JsonMapper.builder().build());
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/mcp", exchange -> {
            ResponseEntity<String> response = controller.handle(exchange.getRequestHeaders().getFirst("Authorization"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = response.getBody() == null ? new byte[0] : response.getBody().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(response.getStatusCode().value(), body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            RenameTool tool = new RenameTool();
            String answer = String.join("", ChatClient.builder(model(server.getAddress().getPort(), "tool"))
                    .defaultTools(tool).build().prompt("Rename it").options(OpenAiChatOptions.builder())
                    .stream().content().collectList().block());
            assertEquals(List.of("Orion"), tool.names);
            assertTrue(answer.startsWith("200 "), answer);
            assertTrue(answer.contains("renamed to Orion"), answer);
            assertFalse(answer.contains("Let me check."), answer);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsFailuresClearly() {
        assertEquals("Claude Code failed: You've hit your session limit", failure("limit"));
        assertTrue(failure("crash").contains("boom"));
        ClaudeCodeChatModel missing = new ClaudeCodeChatModel(List.of("no-such-claude"), settings, toolRuns, () -> 0);
        assertTrue(assertThrows(IllegalStateException.class, () -> missing.call("Hi")).getMessage().contains("kassandra.claude-code.path"));
    }

    @Test
    void failsWhenToolsCannotBeReached() {
        ChatClient client = ChatClient.builder(model(1, "disconnected")).defaultTools(new RenameTool()).build();
        String message = assertThrows(IllegalStateException.class,
                () -> client.prompt("Rename it").options(OpenAiChatOptions.builder()).call().content()).getMessage();
        assertTrue(message.contains("could not connect"), message);
    }

    @Test
    void timeoutStopsTheProcess() throws Exception {
        when(settings.value(Keys.CLAUDE_CODE_TIMEOUT_SECONDS)).thenReturn("3");
        Path pidFile = temp.resolve("timeout.pid");
        String message = assertThrows(IllegalStateException.class,
                () -> model(0, "hang", pidFile.toString()).call("Hi")).getMessage();
        assertTrue(message.contains("within 3 seconds"), message);
        assertStopped(pidFile);
    }

    @Test
    void cancellationStopsTheProcess() throws Exception {
        Path       pidFile      = temp.resolve("cancel.pid");
        Disposable subscription = model(0, "hang", pidFile.toString()).stream("Hi").subscribe();
        for (int i = 0; i < 200 && (!Files.exists(pidFile) || Files.size(pidFile) == 0); i++) {
            Thread.sleep(50);
        }
        subscription.dispose();
        assertStopped(pidFile);
    }

    private static void assertStopped(Path pidFile) throws Exception {
        long pid = Long.parseLong(Files.readString(pidFile));
        for (int i = 0; i < 100 && ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false); i++) {
            Thread.sleep(50);
        }
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "The process should be stopped");
    }
}
