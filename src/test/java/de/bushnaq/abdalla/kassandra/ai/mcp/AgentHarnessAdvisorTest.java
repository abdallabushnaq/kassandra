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
 *   distributed under the License is distributed on an "AS IS" BASIS,
 *   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *   See the License for the specific language governing permissions and
 *   limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai.mcp;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.feature.FeatureTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint.SprintTools;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Flux;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class AgentHarnessAdvisorTest extends AbstractTestUtil {
    private static String answer(ToolOutcomeTracker outcomes, String modelAnswer) {
        AgentHarnessAdvisor harness = new AgentHarnessAdvisor(outcomes, text -> text);
        StreamAdvisorChain  chain   = mock(StreamAdvisorChain.class);
        when(chain.copy(harness)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response(modelAnswer)));
        List<ChatClientResponse> result = harness.adviseStream(request(), chain).collectList().block();
        verify(chain, times(1)).nextStream(any());
        assertNotNull(result);
        return result.getFirst().chatResponse().getResult().getOutput().getText();
    }

    @Test
    void discoversEffectsUsingSpringToolNames() {
        Object                               featureTools = new ProxyFactory(new FeatureTools()).getProxy();
        SprintTools                          sprintTools  = new SprintTools();
        Map<String, ToolOutcomeTracker.Kind> kinds        = ToolOutcomeTracker.discoverKinds(featureTools, sprintTools);
        Set<String> callbackNames = Arrays.stream(MethodToolCallbackProvider.builder()
                        .toolObjects(featureTools, sprintTools).build().getToolCallbacks())
                .map(callback -> callback.getToolDefinition().name()).collect(Collectors.toSet());
        assertEquals(callbackNames, kinds.keySet());
        assertEquals(ToolOutcomeTracker.Kind.READ, kinds.get("getFeatureByName"));
        assertEquals(ToolOutcomeTracker.Kind.WRITE, kinds.get("createSprint"));
        Map<String, ToolOutcomeTracker.Kind> aliased = ToolOutcomeTracker.discoverKinds(new AliasedTools());
        assertEquals(ToolOutcomeTracker.Kind.READ, aliased.get("customName"));
        assertFalse(aliased.containsKey("read"));
        assertFalse(aliased.containsKey("notATool"));
    }

    @Test
    void distinguishesClaimsFromQuestionsAndCapabilities() {
        assertTrue(AgentHarnessAdvisor.claimsCompletedAction("✅ Sprint **Muenchen** added to Game Dashboard.", true));
        assertTrue(AgentHarnessAdvisor.claimsCompletedAction("I have created the product.", true));
        assertTrue(AgentHarnessAdvisor.claimsCompletedAction("The sprint has been added. What next?", true));
        assertTrue(AgentHarnessAdvisor.claimsCompletedAction("Deleted ✅ **Elke Mustafa** has been removed from the system.", true));
        assertTrue(AgentHarnessAdvisor.claimsCompletedAction("Done! **Elke Mueller** is now **Elke Mustafa**.", true));
        assertFalse(AgentHarnessAdvisor.claimsCompletedAction("I can create products and sprints.", false));
        assertFalse(AgentHarnessAdvisor.claimsCompletedAction("Which sprint was created?", true));
        assertFalse(AgentHarnessAdvisor.claimsCompletedAction("The sprint has not been added. Which feature should I use?", true));
        assertFalse(AgentHarnessAdvisor.claimsCompletedAction("A sprint can be added after choosing a feature.", false));
        assertFalse(AgentHarnessAdvisor.claimsCompletedAction("Done! Which feature should I use?", true));
        assertFalse(AgentHarnessAdvisor.claimsCompletedAction("Done!", false));
    }

    @Test
    void doesNotRetryAfterAWriteAndFailsAfterRepeatedUnsupportedClaims() {
        ToolOutcomeTracker outcomes = newTracker();
        record(outcomes, "createSprint", "{\"name\":\"Alpha\"}", true);
        AgentHarnessAdvisor harness = new AgentHarnessAdvisor(outcomes, text -> text);
        StreamAdvisorChain  chain   = mock(StreamAdvisorChain.class);
        when(chain.copy(harness)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response("I created the sprint.")));

        assertNotNull(harness.adviseStream(request(), chain).collectList().block());
        verify(chain, times(1)).nextStream(any());

        ToolOutcomeTracker  empty        = newTracker();
        AgentHarnessAdvisor retryHarness = new AgentHarnessAdvisor(empty, text -> text);
        when(chain.copy(retryHarness)).thenReturn(chain);
        long initialInterventions = AgentHarnessAdvisor.interventionCount();
        assertThrows(IllegalStateException.class, () -> retryHarness.adviseStream(request(), chain).collectList().block());
        verify(chain, times(4)).nextStream(any());
        assertEquals(2, AgentHarnessAdvisor.interventionCount() - initialInterventions);
    }

    @Test
    void judgeCanReadStateWithTheRequestingUsersSecurityContext() {
        JudgeTools           tools     = new JudgeTools();
        ToolCallbackProvider callbacks = MethodToolCallbackProvider.builder().toolObjects(tools).build();
        ToolCallbackProvider readOnly  = AiAssistantService.readOnlyTools(callbacks, ToolOutcomeTracker.discoverKinds(tools));
        ChatModel            model     = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test").build());
        AssistantMessage toolCall = AssistantMessage.builder()
                .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", "checkUser", "{}"))).build();
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(toolCall))),
                new ChatResponse(List.of(new Generation(new AssistantMessage(
                        "{\"rating\":4,\"evaluation\":\"User exists\",\"feedback\":\"No changes needed\"}")))));
        ChatClient judgeClient = ChatClient.builder(model)
                .defaultToolCallbacks(new ContextPropagatingToolCallbackProvider(readOnly)).build();
        SecurityContext security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(new UsernamePasswordAuthenticationToken("judge-user", "credentials"));
        SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor(judgeClient,
                OpenAiChatOptions.builder().model("test").temperature(0.0),
                ToolContextHelper.buildContextMap(security, null), "createUser: Create a new user", newTracker(), text -> text);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.copy(judge)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response("User exists")));

        ChatClientRequest conversation = new ChatClientRequest(new Prompt(List.of(
                new SystemMessage("Original assistant instructions"),
                new UserMessage("Create a user"), new AssistantMessage("Which user?"),
                new UserMessage("Create Alice"))), Map.of());
        assertNotNull(judge.adviseStream(conversation, chain).collectList().block());
        assertEquals("judge-user", tools.username);
        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        Prompt evaluationPrompt = prompts.getAllValues().getFirst();
        String instructions = evaluationPrompt.getInstructions().stream().map(message -> message.getText())
                .collect(Collectors.joining("\n"));
        assertTrue(instructions.contains("Create a user"));
        assertTrue(instructions.contains("Which user?"));
        assertTrue(instructions.contains("Create Alice"));
        assertTrue(instructions.contains("User exists"));
        assertTrue(instructions.contains("createUser: Create a new user"));
        assertFalse(instructions.contains("Original assistant instructions"));
        ToolCallingChatOptions judgeOptions = (ToolCallingChatOptions) evaluationPrompt.getOptions();
        assertEquals(List.of("checkUser"), judgeOptions.getToolCallbacks().stream()
                .map(callback -> callback.getToolDefinition().name()).toList());
    }

    @Test
    void judgeLogsStartAndThinkingBeforeItsToolCalls() {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        Logger logger = (Logger) LoggerFactory.getLogger(SelfRefineEvaluationAdvisor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            ChatModel model = mock(ChatModel.class);
            when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test").build());
            AssistantMessage toolCall = AssistantMessage.builder()
                    .properties(Map.of("reasoning_content", "Check the state"))
                    .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", "checkThinking", "{}"))).build();
            AssistantMessage evaluation = AssistantMessage.builder()
                    .properties(Map.of("reasoning_content", "The state is correct"))
                    .content("{\"rating\":4,\"evaluation\":\"Correct\",\"feedback\":\"No changes needed\"}").build();
            when(model.call(any(Prompt.class))).thenAnswer(invocation -> {
                assertTrue(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains("Judge STARTED")));
                return new ChatResponse(List.of(new Generation(toolCall)));
            }).thenReturn(new ChatResponse(List.of(new Generation(evaluation))));
            ToolCallbackProvider callbacks = MethodToolCallbackProvider.builder().toolObjects(new ThinkingTools(events)).build();
            ChatClient judgeClient = ChatClient.builder(model)
                    .defaultAdvisors(new AiAssistantService.ThinkingLoggingAdvisor(thinking -> events.add("thinking: " + thinking)))
                    .defaultToolCallbacks(new ContextPropagatingToolCallbackProvider(callbacks)).build();
            SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor(judgeClient,
                    OpenAiChatOptions.builder().model("test"), Map.of(), "checkThinking: Check state", newTracker(), text -> text);
            StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
            when(chain.copy(judge)).thenReturn(chain);
            when(chain.nextStream(any())).thenReturn(Flux.just(response("Correct")));

            assertNotNull(judge.adviseStream(request(), chain).collectList().block());
            assertEquals(List.of("thinking: Check the state", "tool", "thinking: The state is correct"), events);
            List<String> messages = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
            assertTrue(messages.getFirst().contains("Judge STARTED (attempt 1/3)"));
            assertTrue(messages.getLast().contains("Judge"));
            assertTrue(messages.getLast().contains("PASSED"));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void harnessLogsOnlyPassedChecksAsSuccess() {
        Logger logger = (Logger) LoggerFactory.getLogger(AgentHarnessAdvisor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertEquals("Which feature?", answer(newTracker(), "Which feature?"));
            ToolOutcomeTracker outcomes = newTracker();
            record(outcomes, "getFeatureByName", "{}", true);
            assertEquals("Feature found.", answer(outcomes, "Feature found."));
            ToolOutcomeTracker failed = newTracker();
            record(failed, "createSprint", "{}", false);
            assertTrue(answer(failed, "Done!").contains("outcome uncertain"));
            List<String> messages = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
            assertEquals(2, messages.stream().filter(message -> message.contains("Agent harness PASSED")).count());
            assertTrue(messages.stream().anyMatch(message -> message.contains("no unsupported completion claim")));
            assertTrue(messages.stream().anyMatch(message -> message.contains("response passed tool-outcome checks")));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void judgeDoesNotReplayWritesOrUncertainCalls() {
        for (String tool : List.of("createSprint", "newTool", "getFeatureByName")) {
            ToolOutcomeTracker outcomes = newTracker();
            record(outcomes, tool, "{}", !tool.equals("getFeatureByName"));
            SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor(
                    (request, answer) -> new SelfRefineEvaluationAdvisor.Evaluation(1, "Incorrect", "Check state"),
                    outcomes, text -> text);
            StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
            when(chain.copy(judge)).thenReturn(chain);
            when(chain.nextStream(any())).thenReturn(Flux.just(response("wrong")));

            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> judge.adviseStream(request(), chain).collectList().block());
            assertTrue(error.getMessage().contains("not repeated"));
            verify(chain, times(1)).nextStream(any());
        }
    }

    @Test
    void judgeEnforcesRetryLimitAndRejectsMissingEvaluations() {
        long initialInterventions = SelfRefineEvaluationAdvisor.interventionCount();
        SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor(
                (request, answer) -> new SelfRefineEvaluationAdvisor.Evaluation(1, "Incorrect", "Try again"),
                newTracker(), text -> text);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.copy(judge)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response("wrong")));
        assertThrows(IllegalStateException.class, () -> judge.adviseStream(request(), chain).collectList().block());
        verify(chain, times(3)).nextStream(any());
        assertEquals(2, SelfRefineEvaluationAdvisor.interventionCount() - initialInterventions);

        SelfRefineEvaluationAdvisor emptyJudge = new SelfRefineEvaluationAdvisor((request, answer) -> null, newTracker(), text -> text);
        when(chain.copy(emptyJudge)).thenReturn(chain);
        assertThrows(IllegalStateException.class, () -> emptyJudge.adviseStream(request(), chain).collectList().block());
    }

    @Test
    void judgeReceivesOnlyExplicitlyReadOnlyTools() {
        ToolCallbackProvider allTools = MethodToolCallbackProvider.builder()
                .toolObjects(new FeatureTools(), new SprintTools()).build();
        Map<String, ToolOutcomeTracker.Kind> kinds = ToolOutcomeTracker.discoverKinds(new FeatureTools(), new SprintTools());
        Set<String> names = Arrays.stream(AiAssistantService.readOnlyTools(allTools, kinds).getToolCallbacks())
                .map(callback -> callback.getToolDefinition().name()).collect(Collectors.toSet());
        assertTrue(names.contains("getFeatureByName"));
        assertFalse(names.contains("createSprint"));
        assertTrue(Arrays.stream(AiAssistantService.readOnlyTools(allTools, Map.of()).getToolCallbacks()).findAny().isEmpty());
    }

    @Test
    void judgeRetriesInsideMemoryWithoutSavingRejectedAnswers() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test").build());
        when(model.stream(any(Prompt.class))).thenReturn(
                Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("wrong"))))),
                Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("correct"))))));
        ToolOutcomeTracker outcomes = newTracker();
        SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor(
                (request, answer) -> answer.equals("wrong")
                        ? new SelfRefineEvaluationAdvisor.Evaluation(2, "Incomplete", "Include the feature")
                        : new SelfRefineEvaluationAdvisor.Evaluation(4, "Correct", "No changes needed"),
                outcomes, text -> text);
        ChatMemory memory = MessageWindowChatMemory.builder().chatMemoryRepository(new InMemoryChatMemoryRepository()).build();
        ChatClient client = ChatClient.builder(model)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build(),
                        new AgentHarnessAdvisor(outcomes, text -> text), judge)
                .build();

        List<String> result = client.prompt("List features")
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, "judge-test"))
                .stream().content().collectList().block();

        assertEquals(List.of("correct"), result);
        assertEquals(List.of("List features", "correct"),
                memory.get("judge-test").stream().map(message -> message.getText()).toList());
        verify(model, times(2)).stream(any(Prompt.class));
    }

    @Test
    void judgeRetriesWithFeedbackAndReturnsOnlyTheAcceptedAnswer() {
        List<ChatClientRequest> requests = new ArrayList<>();
        SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor(
                (request, answer) -> answer.equals("wrong")
                        ? new SelfRefineEvaluationAdvisor.Evaluation(2, "Incomplete", "Include the feature")
                        : new SelfRefineEvaluationAdvisor.Evaluation(4, "Correct", "No changes needed"),
                newTracker(), text -> text);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.copy(judge)).thenReturn(chain);
        when(chain.nextStream(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return Flux.just(response(requests.size() == 1 ? "wrong" : "correct"));
        });

        List<ChatClientResponse> result = judge.adviseStream(request(), chain).collectList().block();

        assertNotNull(result);
        assertEquals("correct", result.getFirst().chatResponse().getResult().getOutput().getText());
        assertEquals(2, requests.size());
        assertTrue(requests.getLast().prompt().getInstructions().getLast().getText().contains("Include the feature"));
    }

    @Test
    void logsEachModelRoundsThinkingBeforeItsToolsAndAfterTheLastTool() {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test").build());
        AssistantMessage firstTools = AssistantMessage.builder()
                .properties(Map.of("reasoning_content", "First plan"))
                .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", "checkThinking", "{}"),
                        new AssistantMessage.ToolCall("2", "function", "checkThinking", "{}")))
                .build();
        AssistantMessage nextTool = AssistantMessage.builder()
                .properties(Map.of("reasoning_content", "First plan"))
                .toolCalls(List.of(new AssistantMessage.ToolCall("3", "function", "checkThinking", "{}")))
                .build();
        when(model.stream(any(Prompt.class))).thenReturn(
                Flux.just(new ChatResponse(List.of(new Generation(AssistantMessage.builder()
                                .content("").properties(Map.of("reasoning_content", "First")).build()))),
                        new ChatResponse(List.of(new Generation(firstTools)))),
                Flux.just(new ChatResponse(List.of(new Generation(nextTool)))),
                Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("<think>After ")))),
                        new ChatResponse(List.of(new Generation(new AssistantMessage("the tools</think>Finished"))))));

        ToolOutcomeTracker outcomes = new ToolOutcomeTracker();
        SelfRefineEvaluationAdvisor judge = new SelfRefineEvaluationAdvisor((request, answer) -> {
            events.add("judge");
            return new SelfRefineEvaluationAdvisor.Evaluation(4, "Correct", "No changes needed");
        }, outcomes, text -> text);
        ChatClient client = ChatClient.builder(model)
                .defaultAdvisors(new AgentHarnessAdvisor(outcomes, text -> text), judge,
                        new AiAssistantService.ThinkingLoggingAdvisor(thinking -> events.add("thinking: " + thinking)))
                .defaultTools(new ThinkingTools(events))
                .build();

        String answer = client.prompt("Check state").stream().content().collectList().block().stream()
                .collect(Collectors.joining());

        assertEquals("<think>After the tools</think>Finished", answer);
        assertEquals(List.of("thinking: First plan", "tool", "tool",
                "thinking: First plan", "tool", "thinking: After the tools", "judge"), events);
    }

    @Test
    void logsThinkingWithoutToolsAndSkipsMissingThinking() {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test").build());
        when(model.stream(any(Prompt.class))).thenReturn(
                Flux.just(new ChatResponse(List.of(new Generation(AssistantMessage.builder().content("Answer")
                        .properties(Map.of("reasoning_content", "Answer plan")).build())))),
                Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("No reasoning"))))));
        ChatClient client = ChatClient.builder(model)
                .defaultAdvisors(new AiAssistantService.ThinkingLoggingAdvisor(events::add))
                .build();

        assertEquals(List.of("Answer"), client.prompt("First").stream().content().collectList().block());
        assertEquals(List.of("No reasoning"), client.prompt("Second").stream().content().collectList().block());
        assertEquals(List.of("Answer plan"), events);
    }

    private static ToolOutcomeTracker newTracker() {
        return new ToolOutcomeTracker(ToolOutcomeTracker.discoverKinds(new FeatureTools(), new SprintTools()));
    }

    @Test
    void preservesStreamFailureAndReportsUncertainWrite() {
        ToolOutcomeTracker outcomes = newTracker();
        record(outcomes, "createSprint", "{\"name\":\"Alpha\"}", false);
        AgentHarnessAdvisor harness = new AgentHarnessAdvisor(outcomes, text -> text);
        StreamAdvisorChain  chain   = mock(StreamAdvisorChain.class);
        when(chain.copy(harness)).thenReturn(chain);
        IllegalArgumentException cause = new IllegalArgumentException("serialization failure");
        when(chain.nextStream(any())).thenReturn(Flux.error(cause));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> harness.adviseStream(request(), chain).collectList().block());
        assertSame(cause, error.getCause());
        assertTrue(error.getMessage().contains("name=\"Alpha\"): outcome uncertain"));
        verify(chain, times(1)).nextStream(any());
    }

    private static void record(ToolOutcomeTracker outcomes, String name, String input, boolean returned) {
        int index = outcomes.start(name, input);
        outcomes.finish(index, returned);
    }

    @Test
    void rejectsMissingEffectsAndDuplicateToolNames() {
        IllegalStateException missing = assertThrows(IllegalStateException.class,
                () -> ToolOutcomeTracker.discoverKinds(new MissingEffectTools()));
        assertTrue(missing.getMessage().contains("missingEffect"));

        IllegalStateException duplicate = assertThrows(IllegalStateException.class,
                () -> ToolOutcomeTracker.discoverKinds(new AliasedTools(), new DuplicateTools()));
        assertTrue(duplicate.getMessage().contains("customName"));
    }

    @Test
    void reportsFailuresAfterAReadAndPreservesOrdinaryAnswers() {
        ToolOutcomeTracker outcomes = newTracker();
        record(outcomes, "getFeatureByName", "not-json", false);
        assertTrue(answer(outcomes, "I created the sprint.").contains("invalid arguments"));
        assertEquals("Which feature should I use?", answer(outcomes, "Which feature should I use?"));
    }

    @Test
    void reportsPartialAndUncertainWritesWithoutRetrying() {
        ToolOutcomeTracker outcomes = newTracker();
        record(outcomes, "createSprint", "{\"name\":\"Alpha\"}", true);
        record(outcomes, "createSprint", "{\"name\":\"Beta\"}", false);
        String text = answer(outcomes, "Done!");
        assertTrue(text.contains("name=\"Alpha\"): write returned without error"));
        assertTrue(text.contains("name=\"Beta\"): outcome uncertain"));
        assertFalse(text.contains("Done!"));
        assertTrue(answer(outcomes, "Which feature should I use?").contains("outcome uncertain"));
    }

    @Test
    void reportsReadOnlyAndUnknownCallsInsteadOfUnsupportedSuccess() {
        ToolOutcomeTracker read = newTracker();
        record(read, "getFeatureByName", "{\"name\":\"Alpha\",\"innerThought\":\"private\"}", true);
        String text = answer(read, "Sprint Alpha added.");
        assertTrue(text.contains("could not be fully confirmed"));
        assertTrue(text.contains("getFeatureByName (name=\"Alpha\"): read returned without error"));
        assertFalse(text.contains("private"));
        assertEquals("Which feature should I use?", answer(read, "Which feature should I use?"));

        ToolOutcomeTracker unknown = newTracker();
        record(unknown, "newTool", "{}", true);
        assertTrue(answer(unknown, "I created the sprint.").contains("unclassified tool"));
    }

    private static ChatClientRequest request() {
        return new ChatClientRequest(new Prompt(new UserMessage("Add a sprint")), Map.of());
    }

    private static ChatClientResponse response(String text) {
        return new ChatClientResponse(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))), Map.of());
    }

    @Test
    void retriesAnUnsupportedClaimWithoutExposingIt() {
        ToolOutcomeTracker      outcomes = newTracker();
        AgentHarnessAdvisor     harness  = new AgentHarnessAdvisor(outcomes, text -> text);
        StreamAdvisorChain      chain    = mock(StreamAdvisorChain.class);
        List<ChatClientRequest> requests = new ArrayList<>();
        when(chain.copy(harness)).thenReturn(chain);
        when(chain.nextStream(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            if (requests.size() == 1) {
                return Flux.just(response("Sprint **Muen"), response("chen** added."));
            }
            return Flux.just(response("Which feature should contain the sprint?"));
        });

        List<ChatClientResponse> result = harness.adviseStream(request(), chain).collectList().block();

        assertNotNull(result);
        assertEquals("Which feature should contain the sprint?", result.getFirst().chatResponse().getResult().getOutput().getText());
        assertEquals(2, requests.size());
        assertEquals("Sprint **Muenchen** added.", requests.getLast().prompt().getInstructions().get(1).getText());
        assertTrue(requests.getLast().prompt().getInstructions().get(2).getText().contains("did not call a tool"));
    }

    @Test
    void tracksConcurrentCallsAndSurfacesSerializationFailure() {
        ToolOutcomeTracker outcomes = newTracker();
        IntStream.range(0, 100).parallel().forEach(i -> record(outcomes, "createSprint", "{\"name\":\"" + i + "\"}", true));
        assertEquals(100, outcomes.snapshot().size());
        assertTrue(outcomes.snapshot().stream().allMatch(outcome -> outcome.state() == ToolOutcomeTracker.State.RETURNED));
        assertThrows(IllegalStateException.class, () -> new KassandraToolCallResultConverter().convert(new Object(), Object.class));
    }

    @Test
    void tracksRealCallbackReturnAndException() {
        ToolOutcomeTracker   outcomes = newTracker();
        ToolCallback         callback = mock(ToolCallback.class);
        ToolCallbackProvider delegate = mock(ToolCallbackProvider.class);
        when(callback.getToolDefinition()).thenReturn(ToolDefinition.builder()
                .name("createSprint").description("Create").inputSchema("{}").build());
        when(delegate.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});
        when(callback.call(eq("{\"name\":\"Alpha\"}"), any())).thenReturn("{}");
        when(callback.call(eq("{\"name\":\"Beta\"}"), any())).thenThrow(new IllegalStateException("failed"));
        ToolCallback wrapped = new ContextPropagatingToolCallbackProvider(delegate, outcomes).getToolCallbacks()[0];

        assertEquals("{}", wrapped.call("{\"name\":\"Alpha\"}"));
        assertThrows(IllegalStateException.class, () -> wrapped.call("{\"name\":\"Beta\"}"));
        assertEquals(List.of(ToolOutcomeTracker.State.RETURNED, ToolOutcomeTracker.State.THREW),
                outcomes.snapshot().stream().map(ToolOutcomeTracker.Outcome::state).toList());
        assertTrue(answer(outcomes, "I created both sprints.").contains("name=\"Beta\"): outcome uncertain"));
    }

    private static class AliasedTools {
        String notATool() {
            return "";
        }

        @Tool(name = "customName")
        @ToolEffect(ToolEffect.Type.READ)
        String read() {
            return "";
        }
    }

    private static class DuplicateTools {
        @Tool(name = "customName")
        @ToolEffect(ToolEffect.Type.WRITE)
        String write() {
            return "";
        }
    }

    private static class JudgeTools {
        private String username;

        /**
         * @return an example user
         */
        @Tool(description = "Check whether a user exists")
        @ToolEffect(ToolEffect.Type.READ)
        public String checkUser() {
            username = SecurityContextHolder.getContext().getAuthentication().getName();
            return "User exists";
        }
    }

    private static class ThinkingTools {
        private final List<String> events;

        ThinkingTools(List<String> events) {
            this.events = events;
        }

        /** @return an example result */
        @Tool(description = "Check state")
        public String checkThinking() {
            events.add("tool");
            return "Done";
        }
    }

    private static class MissingEffectTools {
        @Tool
        String missingEffect() {
            return "";
        }
    }
}
