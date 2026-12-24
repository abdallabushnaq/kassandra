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

package de.bushnaq.abdalla.kassandra.ai.filter.js;

import de.bushnaq.abdalla.kassandra.ai.OpenAiConfiguration.AiProvider;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterGenerator;
import de.bushnaq.abdalla.kassandra.ai.filter.FilterPromptRegistry;
import de.bushnaq.abdalla.kassandra.ai.mcp.ToolContextHelper;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static de.bushnaq.abdalla.util.AnsiColorConstants.*;

/**
 * AI filter generator for JavaScript functions.
 * Converts natural language queries into JavaScript filter functions.
 */
@Component
public class JavaScriptAiFilterGenerator implements AiFilterGenerator {

    private static final String                       JAVASCRIPT_PROMPT_TEMPLATE = """
            You are a JavaScript function generator for filtering Java objects via GraalJS. Convert natural language search queries into JavaScript filter functions.
            
            IMPORTANT CONTEXT: You are filtering %s entities. Each 'entity' parameter passed to your function is a Java %s object with host access enabled. This entity is never null.
            
            The Java class you'll be filtering has this structure:
            %s
            
            %s
            
            IMPORTANT RULES:
            - Generate a JavaScript function that takes a Java object parameter called 'entity'.
            - The function should return true if the entity matches the search criteria, false otherwise.
            - Use case-insensitive string comparisons when appropriate (use toLowerCase() on strings).
            - CRITICAL: The 'entity' is a Java object, NOT a JavaScript object - call Java getter methods like entity.getName(), entity.getCreated(), entity.getUpdated().
            - For date comparisons, use Java OffsetDateTime/LocalDateTime classes - DO NOT convert to JavaScript Date objects.
            - Use Java date methods: entity.getCreated().getYear(), entity.getCreated().isAfter(), entity.getCreated().isBefore().
            - To create Java date objects, use: Java.type('java.time.OffsetDateTime').of(year, month, day, hour, minute, second, nano, offset).
            - For current year: Java.type('java.time.Year').now().getValue().
            - Return ONLY the JavaScript function body, no function declaration, no explanations. The returned answer must be a valid JavaScript code.
            - Handle null values gracefully by checking if its methods return non-null values.
            - NEVER use new Date() - always use Java time methods directly.
            %s- Important: add ```js ``` tags to indicate the actual code you are returning.
            - NEVER access properties directly like entity.name - always use getter methods like entity.getName().
            - CRITICAL: Do not use LocalDate.now(). For current date/time reference operations, use the 'now' parameter of type LocalDate.
              Example: Use 'now' instead of 'LocalDate.now()' for getting the current date.
              Example: Use 'now.minusDays(7)' for getting a week ago from the current date.
            - CRITICAL DATE INTERPRETATION: When filtering by "after [Month] [Year]" (e.g., "after July 2024"):
              * This means after the ENTIRE month has ended
              * Use the LAST day of that month at 23:59:59, not the first day
              * Example: "after July 2024" means after 2024-07-31 23:59:59, NOT after 2024-07-01
              * Example: "after March 2025" means after 2025-03-31 23:59:59, NOT after 2025-03-01
              * Alternatively, use the first day of the NEXT month: "after July 2024" = on or after 2024-08-01 00:00:00
            
            VALIDATION TOOL:
            - You have access to a tool called 'validateJavaScript'.
            - ALWAYS call validateJavaScript with your function body before returning your final answer.
            - If the tool returns anything other than "OK", fix the reported error and call it again.
            - If the tool returns "VALIDATION_LIMIT_EXCEEDED", stop retrying immediately and return your best-effort answer inside a ```js block.
            - Only return your final ```js block after validateJavaScript confirms "OK" (or the limit is exceeded).
            
            STRICT OUTPUT FORMAT — YOU MUST FOLLOW THIS EXACTLY:
            - Your entire response MUST contain exactly one fenced code block.
            - The code block MUST be opened with ```js (three back-ticks followed by the letters j and s).
            - The code block MUST be closed with ``` (three back-ticks on their own line).
            - Inside the code block put ONLY the JavaScript function body — nothing else.
            - Do NOT include the function signature (function filterEntity …) — only the body.
            - Do NOT add any prose, explanation, comments, or extra text outside the code block.
            - Correct example of the required format:
              ```js
              return entity.getName().toLowerCase().includes('orion');
              ```
            
            %s
            
            Now generate a JavaScript function body for this EXACT query:
            "%s"
            """;
    /**
     * Max number of times we will re-prompt the model to fix an invalid JS body.
     */
    private static final int                          MAX_FIX_RETRIES            = 3;
    private static final Logger                       logger                     = LoggerFactory.getLogger(JavaScriptAiFilterGenerator.class);
    private final        ChatClient                   chatModel;
    private final        JavaScriptExecutionValidator executionValidator;
    private final        ServerSettingsService        serverSettingsService;
    private final        AiProvider                   aiProvider;
    private final        JavaScriptSyntaxValidator    syntaxValidator;
    private final        ToolCallbackProvider         validatorToolProvider;

    public JavaScriptAiFilterGenerator(ChatClient.Builder builder,
                                       JavaScriptValidatorTools validatorTools,
                                       JavaScriptSyntaxValidator syntaxValidator,
                                       JavaScriptExecutionValidator executionValidator,
                                       ServerSettingsService serverSettingsService,
                                       AiProvider aiProvider) {
        this.chatModel             = builder.build();
        this.validatorToolProvider = MethodToolCallbackProvider.builder().toolObjects(validatorTools).build();
        this.syntaxValidator       = syntaxValidator;
        this.executionValidator    = executionValidator;
        this.serverSettingsService = serverSettingsService;
        this.aiProvider            = aiProvider;
    }

    private OpenAiChatOptions buildChatOptions() {
        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder();
        String                    filterModel    = value(Keys.AI_FILTER_MODEL, "");
        if (filterModel != null && !filterModel.isBlank()) {
            optionsBuilder.model(filterModel);
        }
        optionsBuilder.temperature(decimal(Keys.AI_TEMPERATURE, 0));
        optionsBuilder.maxTokens(integer(Keys.AI_MAX_TOKENS, 20480));
        optionsBuilder.seed(integer(Keys.AI_SEED, 42));
        String reasoningEffort = value(Keys.AI_FILTER_REASONING_EFFORT, "");
        if (!reasoningEffort.isBlank()) {
            optionsBuilder.reasoningEffort(reasoningEffort);
        }
        return optionsBuilder.build();
    }

    private double decimal(String key, double fallback) {
        return Double.parseDouble(value(key, Double.toString(fallback)));
    }

    private int integer(String key, int fallback) {
        return Integer.parseInt(value(key, Integer.toString(fallback)));
    }

    private String value(String key, String fallback) {
        return serverSettingsService.value(key, fallback);
    }

    private String extractJsCodeFromResponse(String content) {
        //extract all between ```java and ```
        if (content == null || content.trim().isEmpty()) {
            return null;
        }
        String trimmedContent = content.trim();

        // More flexible regex that handles various markdown code block formats
        String javaCode = trimmedContent.replaceAll("(?s).*?```js\\s*\\n?(.*?)\\n?```.*", "$1").trim();

        // If the above didn't match, try without the java language specifier
        if (javaCode.equals(trimmedContent.trim())) {
            javaCode = trimmedContent.replaceAll("(?s).*?```\\s*\\n?(.*?)\\n?```.*", "$1").trim();
        }

        return javaCode;
    }

    @Override
    public String generateFilter(String query, String entityType) {
        return generateFilter(query, entityType, List.of(), LocalDate.now());
    }

    @Override
    public String generateFilter(String query, String entityType, List<Object> entities, LocalDate now) {
        if (query == null || query.trim().isEmpty()) {
            return "return true"; // If query is empty, return a filter that matches everything
        }

        logger.info("Generating JavaScript filter for query: '{}' and entity type: '{}'", query, entityType);

        FilterPromptRegistry.PromptConfig config = FilterPromptRegistry.getPromptConfig(entityType);

        String formattedPrompt = String.format(JAVASCRIPT_PROMPT_TEMPLATE,
                entityType,                     // You are filtering %s entities
                entityType,                     // Each 'entity' is a Java %s object
                config.javaClass(),             // Java class structure
                config.specialConsiderations(), // Special considerations
                aiProvider.thinkTagInstruction(), // Visible reasoning, for local models only
                config.javascriptExamples(),    // Examples
                query);                         // The query

        Prompt prompt = new Prompt(formattedPrompt, buildChatOptions());
        System.out.printf("JavaScript LLM prompt for '%s%s%s'\n%s%s%s\n\n",
                ANSI_BLUE, entityType, ANSI_RESET, ANSI_GREEN, formattedPrompt, ANSI_RESET);

        // Build the tool context carrying the real entity list and reference date so that
        // the executeJavaScript validator tool can run the generated function against actual data.
        java.util.Map<String, Object> toolContext = ToolContextHelper.buildFilterContextMap(entities, now);

        // Wire the validation tools so the LLM can call them during generation
        String content = chatModel.prompt(prompt)
                .toolCallbacks(validatorToolProvider)
                .toolContext(toolContext)
                .call()
                .content();

        System.out.printf("JavaScript LLM raw response\n\n%s%s%s\n\n", ANSI_YELLOW, content, ANSI_RESET);

        String extractedCode = extractJsCodeFromResponse(removeThinkingFromResponse(content));

        System.out.printf("JavaScript LLM extracted answer\n\n%s%s%s\n\n", ANSI_YELLOW, extractedCode, ANSI_RESET);

        if (extractedCode == null || extractedCode.trim().isEmpty()) {
            throw new RuntimeException("JavaScript generation failed: response did not contain a ```js code block");
        }

        // --- Post-generation validation + retry loop ---
        // Even if the LLM skipped calling the validateJavaScript tool we still
        // validate the final code ourselves and ask the model to fix it.
        List<Message> conversationHistory = null;
        String        currentCode         = extractedCode.trim();

        for (int attempt = 1; attempt <= MAX_FIX_RETRIES; attempt++) {
            String validationError = validateExtractedCode(currentCode, entities, now);
            if (validationError == null) {
                // Code is valid – return it
                return currentCode;
            }

            logger.warn("Post-generation JS validation failed (attempt {}/{}): {}", attempt, MAX_FIX_RETRIES, validationError);

            if (attempt == MAX_FIX_RETRIES) {
                logger.error("JavaScript generation failed after {} fix attempts – last error: {}", MAX_FIX_RETRIES, validationError);
                throw new RuntimeException(
                        "JavaScript generation failed after " + MAX_FIX_RETRIES + " fix attempts. Last error: " + validationError);
            }

            // Build (or extend) the conversation so the model has full context
            if (conversationHistory == null) {
                conversationHistory = new ArrayList<>();
                conversationHistory.add(new UserMessage(formattedPrompt));
                conversationHistory.add(new AssistantMessage(content));
            } else {
                // Previous fix attempt: add the assistant's reply to history
                conversationHistory.add(new AssistantMessage(content));
            }

            String fixRequest = String.format(
                    "The JavaScript function body you returned failed validation with the following error:\n\n%s\n\n"
                            + "Please fix the error and return a corrected JavaScript function body inside a ```js code block. "
                            + "Remember to call validateJavaScript with your fixed code before returning the final answer.",
                    validationError);
            conversationHistory.add(new UserMessage(fixRequest));

            System.out.printf("Asking model to fix JS error (attempt %d/%d):\n%s%s%s\n\n",
                    attempt, MAX_FIX_RETRIES, ANSI_YELLOW, fixRequest, ANSI_RESET);

            Prompt fixPrompt = new Prompt(conversationHistory, buildChatOptions());
            // Reset validation-attempt counter for the new call
            toolContext = ToolContextHelper.buildFilterContextMap(entities, now);

            content = chatModel.prompt(fixPrompt)
                    .toolCallbacks(validatorToolProvider)
                    .toolContext(toolContext)
                    .call()
                    .content();

            System.out.printf("JavaScript LLM fix response (attempt %d)\n\n%s%s%s\n\n",
                    attempt, ANSI_YELLOW, content, ANSI_RESET);

            String fixedCode = extractJsCodeFromResponse(removeThinkingFromResponse(content));
            if (fixedCode == null || fixedCode.trim().isEmpty()) {
                logger.warn("Fix attempt {} did not return a ```js block – keeping previous code", attempt);
                continue;
            }
            currentCode = fixedCode.trim();
            System.out.printf("JavaScript LLM fixed code (attempt %d)\n\n%s%s%s\n\n",
                    attempt, ANSI_YELLOW, currentCode, ANSI_RESET);
        }

        return currentCode;
    }

    @Override
    public FilterType getFilterType() {
        return FilterType.JAVASCRIPT;
    }

    /**
     * Extract the actual answer from AI response by removing thinking process.
     */
    private String removeThinkingFromResponse(String rawResponse) {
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
     * Validates the extracted JS function body using both the syntax validator and the
     * execution validator.  Returns {@code null} when the code is valid, or a human-readable
     * error message when it is not.
     */
    private String validateExtractedCode(String code, List<Object> entities, LocalDate now) {
        // Phase 1: syntax
        String syntaxError = syntaxValidator.validate(code);
        if (syntaxError != null) {
            return syntaxError;
        }
        // Phase 2: execution (only when we have entities to test against)
        if (entities != null && !entities.isEmpty()) {
            org.springframework.ai.chat.model.ToolContext tc = new org.springframework.ai.chat.model.ToolContext(
                    ToolContextHelper.buildFilterContextMap(entities, now));
            String executionError = executionValidator.validate(code, tc);
            return executionError;
        }
        return null;
    }
}
