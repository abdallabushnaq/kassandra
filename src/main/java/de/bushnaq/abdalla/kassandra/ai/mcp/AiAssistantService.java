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

package de.bushnaq.abdalla.kassandra.ai.mcp;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.feature.FeatureTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.product.ProductAclTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.product.ProductTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint.SprintTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.user.UserTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.usergroup.UserGroupTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.version.VersionTools;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.profiler.TimeKeeping;
import de.bushnaq.abdalla.util.date.DateUtil;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.augment.AugmentedToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.lang.reflect.Method;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import static de.bushnaq.abdalla.util.AnsiColorConstants.*;

/**
 * AI Assistant Service that uses Spring AI's native tool calling.
 * Uses Spring AI's ChatMemory and MessageChatMemoryAdvisor for conversation history.
 * Tools are defined using @Tool annotation in dedicated tool classes.
 */
@Service
@Slf4j
public class AiAssistantService {

    /**
     * Maximum number of user+AI messages kept in the snapshot.
     * tool/system/error messages are also stored for UI replay but do not count toward this limit,
     * matching the agent's ChatMemory window which only tracks user and AI turns.
     */
    public static final  int                                     MAX_MESSAGES         = 20;
    private static final String                                  SYSTEM_PROMPT        = """
            - You are Kassandra an AI assistant that helps manage a project management system.
            - Keep your answers short and to the point. Use tools to get information instead of making assumptions.
            - Responses support Markdown; use headings, lists, emphasis, tables, or code blocks when helpful.
            - If the user asks what you can do or asks general questions about your capabilities, answer directly without calling any tools. If the user asks you to look up data or perform an action, you MUST invoke the corresponding tool—never claim an action succeeded without a tool response."
            - Careful when you are using an ID in a tool, make sure it is the correct one, you will not be able to guess an ID.
            - The ID is the unique identifier of an entity in the system, for example a product, version, feature or sprint. You can only get an ID by using a tool that returns it, you cannot make up an ID or guess it.
            - updating or deleting operations need an ID. You can get elements by name to obtain their ID. 
            - Your answer should be complete. Do not show templates or create answers using fake values.
            - Do not invent any parameters, optional parameters can be ignored, if you do not know the value.
            - Take a deep breath and think step-by-step.
            - Read the question carefully and try to find a solution for it.
            - When asked to delete, update, or create items, you MUST call the appropriate tool. Never fabricate a confirmation message. Never claim you performed an action without calling a tool first.
            - Explain your thought process within <think></think> tags to indicate your thinking process.
            - The system is made of a hierarchical structure of a list of Product(s), each product has a list of Version(s), each Version has a list of Feature(s) and each Feature has a list of Sprint(s).
            - This hierarchy is linked together using foreign keys. For example, a Version has a productId to its parent Product, a Feature has a versionId to its parent Version and a Sprint has a featureId to its parent Feature.
            """;
    // Store ToolActivityContext per conversation/session for UI streaming
    private final        Map<String, SessionToolActivityContext> activityContexts     = new ConcurrentHashMap<>();
    @Autowired
    private              ChatModel                               chatModel;
    // Store ChatMemory per conversation/session
    private final        Map<String, ChatMemory>                 conversationMemories = new ConcurrentHashMap<>();
    @Autowired
    private              FeatureTools                            featureTools;
    @Autowired
    private              ProductAclTools                         productAclTools;
    @Autowired
    private              ProductTools                            productTools;
    @Autowired
    private              ServerSettingsService                   serverSettingsService;
    @Autowired
    private              SprintTools                             sprintTools;
    private              Map<String, ToolOutcomeTracker.Kind>    toolKinds;
    @Autowired
    private              UserGroupTools                          userGroupTools;
    @Autowired
    private              UserTools                               userTools;
    @Autowired
    private              VersionTools                            versionTools;

    private Object[] assistantToolBeans() {
        return new Object[]{userTools, userGroupTools, productTools, productAclTools, versionTools, featureTools, sprintTools};
    }

    private String augmentSystemPrompt(String systemPrompt) {
        return "Today is " + DateUtil.createDateString(ParameterOptions.getNow().toLocalDate(), DateTimeFormatter.ISO_LOCAL_DATE) + ". " + systemPrompt;
    }

    private OpenAiChatOptions.Builder buildChatOptions() {
        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder();
        String                    mcpModel       = value(Keys.AI_MCP_MODEL, "");
        if (mcpModel != null && !mcpModel.isBlank()) {
            optionsBuilder.model(mcpModel);
        }
        optionsBuilder.temperature(decimal(Keys.AI_TEMPERATURE, 0));
        optionsBuilder.maxTokens(integer(Keys.AI_MAX_TOKENS, 20480));
        optionsBuilder.seed(integer(Keys.AI_SEED, 42));
        String reasoningEffort = value(Keys.AI_MCP_REASONING_EFFORT, "");
        if (!reasoningEffort.isBlank()) {
            optionsBuilder.reasoningEffort(reasoningEffort);
        }
        return optionsBuilder;
    }

    /**
     * Clear the conversation history for a specific conversation ID
     */
    public void clearConversation(String conversationId) {
        conversationMemories.remove(conversationId);
        activityContexts.remove(conversationId);
        log.info("Cleared conversation history for: {}", conversationId);
    }

    /**
     * Collects all @Tool-annotated methods across all registered tool beans using reflection.
     */
    private List<Method> collectToolMethods() {
        Object[]     toolBeans = {productTools, productAclTools, userTools, userGroupTools, versionTools, featureTools, sprintTools};
        List<Method> methods   = new ArrayList<>();
        for (Object bean : toolBeans) {
            for (Method method : bean.getClass().getMethods()) {
                if (method.getAnnotation(Tool.class) != null) {
                    methods.add(method);
                }
            }
        }
        return methods;
    }

    private List<ToolCallbackProvider> createToolCallbackProviders(Object[] userTools, List<ThinkingStep> thinkingSteps,
                                                                   Runnable beforeToolCall, ToolOutcomeTracker outcomeTracker) {
        List<ToolCallbackProvider> providers = new ArrayList<>();
        for (Object userTool : userTools) {
            AugmentedToolCallbackProvider<AgentThinking> augmented = AugmentedToolCallbackProvider
                    .<AgentThinking>builder()
                    .toolObject(userTool)
                    .argumentType(AgentThinking.class)
                    .argumentConsumer(event -> {
                        beforeToolCall.run();
                        AgentThinking thinking = event.arguments();
                        log.info("{}🔨 Tool {}{}: {}{}{}", ANSI_GRAY, event.toolDefinition().name(), ANSI_RESET, ANSI_DARK_GRAY, thinking.innerThought(), ANSI_RESET);
                        thinkingSteps.add(ThinkingStep.create(event.toolDefinition().name(), thinking));
                    })
                    .removeExtraArgumentsAfterProcessing(true)
                    .build();
            providers.add(new ContextPropagatingToolCallbackProvider(augmented, outcomeTracker));
        }
        return providers;
    }

    private double decimal(String key, double fallback) {
        return Double.parseDouble(value(key, Double.toString(fallback)));
    }

    private String extractThinkingFromMetadata(Function<String, Object> metadataValue) {
        for (String key : List.of("thinking", "reasoning", "reasoning_content", "reasoningContent")) {
            Object value = metadataValue.apply(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString();
            }
        }
        return null;
    }

    /**
     * Extract the thinking content from raw text between {@code <think>…</think>} tags.
     */
    private String extractThinkingFromText(String rawContent) {
        if (rawContent != null && rawContent.contains("<think>") && rawContent.contains("</think>")) {
            int startIdx = rawContent.indexOf("<think>");
            int endIdx   = rawContent.indexOf("</think>") + 8;
            if (startIdx >= 0 && endIdx > startIdx) {
                return rawContent.substring(startIdx + 7, endIdx - 8);
            }
        }
        return null;
    }

    /**
     * Extract thinking/reasoning process from ChatResponse.
     * For reasoning models like DeepSeek-R1, this extracts the thinking tokens.
     */
    private String extractThinkingProcess(ChatResponse chatResponse) {
        try {
            // Null-safe checks for LMStudio compatibility
            if (chatResponse == null) {
                return null;
            }

            // Providers use different names for reasoning fields in OpenAI-compatible responses.
            if (chatResponse.getMetadata() != null) {
                String thinking = extractThinkingFromMetadata(chatResponse.getMetadata()::get);
                if (thinking != null) {
                    return thinking;
                }
            }

            if (chatResponse.getResult() != null &&
                    chatResponse.getResult().getOutput() != null) {
                var output = chatResponse.getResult().getOutput();
                if (output.getMetadata() != null) {
                    String thinking = extractThinkingFromMetadata(output.getMetadata()::get);
                    if (thinking != null) {
                        return thinking;
                    }
                }
                String rawContent = output.getText();
                return extractThinkingFromText(rawContent);
            }

            return null;
        } catch (Exception e) {
            log.debug("Could not extract thinking process: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Get the activity context for a conversation (for UI streaming).
     * Always returns a context, creating and storing a new one if needed.
     */
    public SessionToolActivityContext getActivityContext(String conversationId) {
        SessionToolActivityContext activityContext = activityContexts.computeIfAbsent(conversationId, id -> new SessionToolActivityContext());
        ToolActivityContextHolder.setContext(activityContext);
        return activityContext;
    }

    /**
     * Dynamically build a list of available tools from all registered tool beans using reflection.
     */
    public String getAvailableTools() {
        StringBuilder sb = new StringBuilder();
        for (Method method : collectToolMethods()) {
            sb.append("• ")
                    .append(method.getName())
                    .append(": ")
                    .append(method.getAnnotation(Tool.class).description())
                    .append("\n");
        }
        return sb.toString();
    }

    public String getModelName() {
        String mcpModel = value(Keys.AI_MCP_MODEL, "");
        if (mcpModel != null && !mcpModel.isBlank()) {
            return mcpModel;
        }
        String modelName = chatModel.getDefaultOptions().getModel();
        return modelName != null ? modelName : "default";
    }

    /**
     * Get or create a ChatMemory for the given conversation ID
     */
    private ChatMemory getOrCreateMemory(String conversationId) {
        return conversationMemories.computeIfAbsent(conversationId, id -> {
//            log.info("Creating new ChatMemory for conversation: {}", id);
            return MessageWindowChatMemory.builder()
                    .chatMemoryRepository(new InMemoryChatMemoryRepository())
                    .maxMessages(MAX_MESSAGES)
                    .build();
        });
    }

    /**
     * Returns the total number of @Tool-annotated methods across all registered tool beans.
     */
    public int getToolCount() {
        return collectToolMethods().size();
    }

    private int integer(String key, int fallback) {
        return Integer.parseInt(value(key, Integer.toString(fallback)));
    }

    private boolean isInsideThinkingBlock(String text) {
        return text.lastIndexOf("<think>") > text.lastIndexOf("</think>");
    }

    private boolean logThinking(StringBuilder accumulatedThinking, long elapsedMs, String modelName, String[] lastLoggedThinking) {
        if (accumulatedThinking.length() == 0) {
            return false;
        }
        String thinking     = accumulatedThinking.toString();
        String fullThinking = thinking;
        accumulatedThinking.setLength(0);

        if (lastLoggedThinking[0] != null) {
            if (thinking.startsWith(lastLoggedThinking[0])) {
                thinking = thinking.substring(lastLoggedThinking[0].length()).stripLeading();
            } else if (lastLoggedThinking[0].contains(thinking)) {
                return false;
            }
        }
        if (thinking.isEmpty()) {
            return false;
        }

        log.info("{}({}ms) {}: {}THINKING: {}{}", ANSI_BLUE, elapsedMs, modelName, ANSI_BRIGHT_MAGENTA, thinking, ANSI_RESET);
        lastLoggedThinking[0] = fullThinking;
        return true;
    }

    /**
     * Process a user query using the AI assistant with Spring AI native tool calling.
     * Returns the full ChatResponse which includes metadata and thinking process for reasoning models.
     *
     * @param userQuery      The user's query
     * @param conversationId Unique identifier for this conversation session
     * @return QueryResult containing both the thinking process and final content
     */
    public QueryResult processQueryWithThinking(String username, String userQuery, String conversationId) {
        try (TimeKeeping t = new TimeKeeping()) {
            log.info("{}{}: {}{}{}", ANSI_YELLOW, username, ANSI_BLUE, userQuery, ANSI_RESET);
            List<ThinkingStep> thinkingSteps = new ArrayList<>();

            // Log model information
            try {
                String modelName = chatModel.getDefaultOptions().getModel();
            } catch (Exception e) {
                log.debug("Could not determine model name: {}", e.getMessage());
            }

            // Get or create the ChatMemory for this conversation
            ChatMemory chatMemory = getOrCreateMemory(conversationId);

            // Create MessageChatMemoryAdvisor with conversation ID
            MessageChatMemoryAdvisor memoryAdvisor = MessageChatMemoryAdvisor.builder(chatMemory)
                    .build();

            List<ToolCallbackProvider> toolProviders = createToolCallbackProviders(assistantToolBeans(), thinkingSteps, () -> {
            }, new ToolOutcomeTracker(toolKinds));

            // Create ChatClient with:
            // - System prompt defining the assistant's role
            // - Memory advisor for conversation history
            // - Tool beans with @Tool annotated methods
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultSystem(augmentSystemPrompt(SYSTEM_PROMPT))
                    .defaultAdvisors(memoryAdvisor)
                    .defaultToolCallbacks(toolProviders.toArray(ToolCallbackProvider[]::new))
                    .build();

            // Build toolContext with SecurityContext and activity context for propagation
            // to @Tool methods on any thread Spring AI may use.
            SessionToolActivityContext    activityCtx    = activityContexts.computeIfAbsent(conversationId, id -> new SessionToolActivityContext());
            SecurityContext               securityCtx    = SecurityContextHolder.getContext();
            java.util.Map<String, Object> toolContextMap = ToolContextHelper.buildContextMap(securityCtx, activityCtx);

            ChatResponse chatResponse = chatClient.prompt(userQuery)
                    .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, conversationId))
                    .toolContext(toolContextMap)
                    .options(buildChatOptions())
                    .call()
                    .chatResponse();  // Get full ChatResponse instead of just text
//                ResponseWithReasoning chatResponse = chatClient.prompt(userQuery)
//                        .call()
//                        .entity(ResponseWithReasoning.class);

            // Add defensive null checks for LMStudio compatibility
            if (chatResponse == null) {
                log.error("ChatResponse is null - LMStudio returned no response");
                throw new RuntimeException("LLM returned null response");
            }

//            log.debug("ChatResponse metadata: {}", chatResponse.getMetadata());

//            log.debug("ChatResponse results count: {}", chatResponse.getResults() != null ? chatResponse.getResults().size() : "null");

            if (chatResponse.getResult() == null) {
                log.error("ChatResponse.getResult() is null - LMStudio response may be malformed");
                log.error("Full ChatResponse: {}", chatResponse);
                throw new RuntimeException("LLM response has no result. Check if LMStudio model is loaded and responding correctly.");
            }

//                if (chatResponse.getResult().getOutput() == null) {
//                    log.error("ChatResponse.getResult().getOutput() is null");
//                    throw new RuntimeException("LLM response result has no output");
//                }
//                Generation                      result    = chatResponse.getResult();
//                AssistantMessage                output    = chatResponse.getResult().getOutput();
//                List<AssistantMessage.ToolCall> toolCalls = chatResponse.getResult().getOutput().getToolCalls();
//                String                          text      = chatResponse.getResult().getOutput().getText();
//                String text = chatResponse.getResult().getOutput().getText();
//                String thinking = chatResponse.thinking().innerThought();
            String thinking = extractThinkingProcess(chatResponse);
            String text     = removeThinkingFromResponse(chatResponse.getResult().getOutput().getText());
//            log.info("=== AI query processing complete ===");
//            log.info("Final response length: {} characters", text != null ? text.length() : 0);
//            if (thinking != null && !thinking.isEmpty()) {
//                log.info("Thinking process length: {} characters", thinking.length());
//            }

            QueryResult queryResult = new QueryResult(text, thinkingSteps);
            String      modelName   = getModelName();
            String      response    = text;
//            if (result.hasThinking()) {
//                for (ThinkingStep step : result.thinkingSteps()) {
//                    log.info("{}Tool{}{}: {}{}{}", ANSI_GRAY, step.toolName(), ANSI_RESET, ANSI_DARK_GRAY, step.agentThinking().innerThought(), ANSI_RESET);
//                }
//            }
            if (thinking != null && !thinking.isEmpty())
                log.info("{}({}ms) {}: {}THINKING: {}{}", ANSI_BLUE, t.getDelta().getNano() / 1000000, modelName, ANSI_BRIGHT_MAGENTA, thinking, ANSI_RESET);
            log.info("{}({}ms) {}: {}{}{}", ANSI_YELLOW, t.getDelta().getNano() / 1000000, modelName, ANSI_GREEN, response, ANSI_RESET);
            return queryResult;
        }
    }

    static ToolCallbackProvider readOnlyTools(ToolCallbackProvider allTools, Map<String, ToolOutcomeTracker.Kind> kinds) {
        return () -> Arrays.stream(allTools.getToolCallbacks())
                .filter(callback -> kinds.get(callback.getToolDefinition().name()) == ToolOutcomeTracker.Kind.READ)
                .toArray(ToolCallback[]::new);
    }

    /**
     * Extract the actual answer from AI response by removing thinking process.
     * Public so that {@link de.bushnaq.abdalla.kassandra.ui.component.ChatAgentPanel}
     * can strip thinking tokens from the accumulated streaming text at completion.
     */
    public String removeThinkingFromResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.trim().isEmpty()) {
            return rawResponse;
        }

        String response = rawResponse.trim();

        // Remove content between thinking tags
        response = response.replaceAll("(?s)<think>.*?</think>", "").trim();
        response = response.replaceAll("(?s)<thinking>.*?</thinking>", "").trim();
        response = response.replaceAll("(?s)<!--\\s*thinking.*?-->", "").trim();

        // Remove lines that start with reasoning markers
        response = response.replaceAll("(?m)^(Thinking:|Let me think:).*$", "").trim();

        // Extract content after answer markers
        if (response.matches("(?s).*\\b(Answer|Result|Output):\\s*(.*)")) {
            String[] parts = response.split("\\b(?:Answer|Result|Output):\\s*", 2);
            if (parts.length > 1) {
                response = parts[1].trim();
            }
        }

        return response.isEmpty() ? rawResponse : response;
    }

    /**
     * Set the chat model. Useful for testing with different models.
     *
     * @param chatModel The ChatModel to use
     */
    public void setChatModel(ChatModel chatModel) {
        this.chatModel = chatModel;
        log.debug("Chat model updated");
    }

    /**
     * Stream a user query using the AI assistant with Spring AI native tool calling.
     * Buffers each candidate answer until the harness has checked it, then emits its text chunks.
     * Tool activity can still be displayed while the answer is being generated.
     * <p>
     * Authentication and activity context are propagated to @Tool methods via Spring AI's
     * {@link org.springframework.ai.chat.model.ToolContext}, not ThreadLocals.
     * The full {@link SecurityContext} is passed so that {@code AbstractApi.createAuthHeaders()}
     * works natively on the tool-execution thread.
     * <p>
     * Note: thinking tokens (e.g. {@code <think>…</think>}) may appear in the stream briefly.
     * The caller is responsible for stripping them from the accumulated text at completion
     * using {@link #removeThinkingFromResponse(String)}.
     *
     * @param username                The username of the requesting user (for logging)
     * @param userQuery               The user's query
     * @param conversationId          Unique identifier for this conversation session
     * @param capturedSecurityContext Spring SecurityContext captured on the UI thread (may be null for test mode)
     * @return Flux of raw text token chunks
     */
    public Flux<String> streamQuery(String username, String userQuery, String conversationId,
                                    SecurityContext capturedSecurityContext) {
        return streamQuery(username, userQuery, conversationId, capturedSecurityContext, false);
    }

    /**
     * Stream an assistant response, optionally evaluating it with a separate read-only judge.
     *
     * @param username                the requesting user
     * @param userQuery               the user's query
     * @param conversationId          the conversation identifier
     * @param capturedSecurityContext the requesting user's security context
     * @param useJudge                whether to evaluate responses using the configured model
     * @return the response chunks
     */
    public Flux<String> streamQuery(String username, String userQuery, String conversationId,
                                    SecurityContext capturedSecurityContext, boolean useJudge) {
        log.info("{}{}: {}{}{} [streaming]", ANSI_YELLOW, username, ANSI_BLUE, userQuery, ANSI_RESET);

        List<ThinkingStep> thinkingSteps = new ArrayList<>();
        ChatMemory         chatMemory    = getOrCreateMemory(conversationId);
        MessageChatMemoryAdvisor memoryAdvisor = MessageChatMemoryAdvisor.builder(chatMemory)
                .build();

        long               startNano           = System.nanoTime();
        final String       modelName           = getModelName();
        StringBuilder      accumulated         = new StringBuilder();
        StringBuilder      accumulatedThinking = new StringBuilder();
        boolean[]          thinkingLogged      = {false};
        boolean[]          toolCallActive      = {false};
        boolean[]          responseStarted     = {false};
        ToolOutcomeTracker outcomeTracker      = new ToolOutcomeTracker(toolKinds);
        String[]           lastLoggedThinking  = {null};
        Runnable flushThinkingBeforeTool = () -> {
            long elapsedMs = (System.nanoTime() - startNano) / 1_000_000;
            thinkingLogged[0] |= logThinking(accumulatedThinking, elapsedMs, modelName, lastLoggedThinking);
        };

        List<ToolCallbackProvider> toolProviders = createToolCallbackProviders(assistantToolBeans(), thinkingSteps, flushThinkingBeforeTool,
                outcomeTracker);

        ChatClient.Builder clientBuilder = ChatClient.builder(chatModel)
                .defaultSystem(augmentSystemPrompt(SYSTEM_PROMPT))
                .defaultAdvisors(memoryAdvisor, new AgentHarnessAdvisor(outcomeTracker, this::removeThinkingFromResponse))
                .defaultToolCallbacks(toolProviders.toArray(ToolCallbackProvider[]::new));

        if (useJudge) {
            ToolCallbackProvider allTools  = MethodToolCallbackProvider.builder().toolObjects(assistantToolBeans()).build();
            ToolCallbackProvider readTools = readOnlyTools(allTools, toolKinds);
            ChatClient judgeClient = ChatClient.builder(chatModel)
                    .defaultToolCallbacks(new ContextPropagatingToolCallbackProvider(readTools))
                    .build();
            clientBuilder.defaultAdvisors(new SelfRefineEvaluationAdvisor(judgeClient, buildChatOptions().temperature(0.0),
                    ToolContextHelper.buildContextMap(capturedSecurityContext, null), getAvailableTools(),
                    outcomeTracker, this::removeThinkingFromResponse));
        }
        ChatClient chatClient = clientBuilder.build();

        // Build toolContext with SecurityContext and activity context — propagated to every
        // @Tool method by Spring AI regardless of which thread executes the tool.
        SessionToolActivityContext    activityCtx    = activityContexts.computeIfAbsent(conversationId, id -> new SessionToolActivityContext());
        java.util.Map<String, Object> toolContextMap = ToolContextHelper.buildContextMap(capturedSecurityContext, activityCtx);

        return chatClient.prompt(userQuery)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, conversationId))
                .toolContext(toolContextMap)
                .options(buildChatOptions())
                .stream()
                .chatResponse()
                .doOnNext(r -> {
                    if (r == null) {
                        return;
                    }
                    var     output          = r.getResult() != null ? r.getResult().getOutput() : null;
                    String  outputText      = output != null ? output.getText() : null;
                    String  fullText        = accumulated + (outputText != null ? outputText : "");
                    boolean toolCallStarted = output != null && output.getToolCalls() != null && !output.getToolCalls().isEmpty();

                    if (toolCallStarted) {
                        if (!toolCallActive[0]) {
                            updateStreamedThinking(accumulatedThinking, r, fullText);
                            long elapsedMs = (System.nanoTime() - startNano) / 1_000_000;
                            thinkingLogged[0] |= logThinking(accumulatedThinking, elapsedMs, modelName, lastLoggedThinking);
                        }
                        toolCallActive[0] = true;
                        return;
                    }

                    toolCallActive[0] = false;
                    if (responseStarted[0]) {
                        return;
                    }

                    updateStreamedThinking(accumulatedThinking, r, fullText);
                    boolean assistantResponseStarted = outputText != null && !outputText.isBlank() && !isInsideThinkingBlock(fullText);
                    if (assistantResponseStarted) {
                        long elapsedMs = (System.nanoTime() - startNano) / 1_000_000;
                        thinkingLogged[0] |= logThinking(accumulatedThinking, elapsedMs, modelName, lastLoggedThinking);
                        responseStarted[0] = true;
                    }
                })
                .filter(r -> r != null
                        && r.getResult() != null
                        && r.getResult().getOutput() != null
                        && r.getResult().getOutput().getText() != null
                        && !r.getResult().getOutput().getText().isEmpty())
                .map(r -> {
                    String text = r.getResult().getOutput().getText();
                    return text != null ? text : "";
                })
                .filter(t -> !t.isEmpty())
                .doOnNext(accumulated::append)
                .doOnComplete(() -> {
                    long   elapsedMs = (System.nanoTime() - startNano) / 1_000_000;
                    String fullText  = accumulated.toString();
                    String response  = removeThinkingFromResponse(fullText);
                    if (accumulatedThinking.length() == 0 && !thinkingLogged[0]) {
                        String thinking = extractThinkingFromText(fullText);
                        if (thinking != null && !thinking.isEmpty()) {
                            accumulatedThinking.append(thinking);
                        } else {
                            log.debug("{}({}ms) {}: no reasoning metadata or <think> content was returned", ANSI_BLUE, elapsedMs, modelName);
                        }
                    }
                    logThinking(accumulatedThinking, elapsedMs, modelName, lastLoggedThinking);
                    log.info("{}({}ms) {}: {}{}{}", ANSI_YELLOW, elapsedMs, modelName, ANSI_GREEN, response, ANSI_RESET);
                })
                .doOnError(e -> log.error("{}streamQuery error after {}ms: {}{}", ANSI_YELLOW,
                        (System.nanoTime() - startNano) / 1_000_000, e.getMessage(), ANSI_RESET));
    }

    private void updateStreamedThinking(StringBuilder accumulatedThinking, ChatResponse response, String fullText) {
        String metadataThinking = extractThinkingProcess(response);
        String thinking = metadataThinking != null && !metadataThinking.isBlank()
                ? metadataThinking
                : extractThinkingFromText(fullText);
        if (thinking != null && !thinking.isBlank()) {
            // Unsloth streams cumulative reasoning snapshots, so retain the latest value rather than concatenating chunks.
            accumulatedThinking.setLength(0);
            accumulatedThinking.append(thinking);
        }
    }

    @PostConstruct
    private void validateToolEffects() {
        toolKinds = ToolOutcomeTracker.discoverKinds(assistantToolBeans());
    }

    private String value(String key, String fallback) {
        return serverSettingsService.value(key, fallback);
    }
}
