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

import de.bushnaq.abdalla.kassandra.ai.mcp.api.feature.FeatureTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint.SprintTools;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class AgentHarnessServiceTest extends AbstractTestUtil {
    @Test
    void distinguishesClaimsFromQuestionsAndCapabilities() {
        assertTrue(AgentHarnessService.claimsCompletedAction("✅ Sprint **Muenchen** added to Game Dashboard.", true));
        assertTrue(AgentHarnessService.claimsCompletedAction("I have created the product.", true));
        assertTrue(AgentHarnessService.claimsCompletedAction("The sprint has been added. What next?", true));
        assertTrue(AgentHarnessService.claimsCompletedAction("Deleted ✅ **Elke Mustafa** has been removed from the system.", true));
        assertTrue(AgentHarnessService.claimsCompletedAction("Done! **Elke Mueller** is now **Elke Mustafa**.", true));
        assertFalse(AgentHarnessService.claimsCompletedAction("I can create products and sprints.", false));
        assertFalse(AgentHarnessService.claimsCompletedAction("Which sprint was created?", true));
        assertFalse(AgentHarnessService.claimsCompletedAction("The sprint has not been added. Which feature should I use?", true));
        assertFalse(AgentHarnessService.claimsCompletedAction("A sprint can be added after choosing a feature.", false));
        assertFalse(AgentHarnessService.claimsCompletedAction("Done! Which feature should I use?", true));
        assertFalse(AgentHarnessService.claimsCompletedAction("Done!", false));
    }

    @Test
    void retriesAnUnsupportedClaimWithoutExposingIt() {
        ToolOutcomeTracker      outcomes   = newTracker();
        AgentHarnessService     harness    = new AgentHarnessService(outcomes, text -> text);
        StreamAdvisorChain      chain      = mock(StreamAdvisorChain.class);
        List<ChatClientRequest> requests   = new ArrayList<>();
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
    void doesNotRetryAfterAWriteAndFailsAfterRepeatedUnsupportedClaims() {
        ToolOutcomeTracker  outcomes = newTracker();
        record(outcomes, "createSprint", "{\"name\":\"Alpha\"}", true);
        AgentHarnessService harness    = new AgentHarnessService(outcomes, text -> text);
        StreamAdvisorChain  chain      = mock(StreamAdvisorChain.class);
        when(chain.copy(harness)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response("I created the sprint.")));

        assertNotNull(harness.adviseStream(request(), chain).collectList().block());
        verify(chain, times(1)).nextStream(any());

        ToolOutcomeTracker empty = newTracker();
        AgentHarnessService retryHarness = new AgentHarnessService(empty, text -> text);
        when(chain.copy(retryHarness)).thenReturn(chain);
        assertThrows(IllegalStateException.class, () -> retryHarness.adviseStream(request(), chain).collectList().block());
        verify(chain, times(4)).nextStream(any());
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
    void reportsFailuresAfterAReadAndPreservesOrdinaryAnswers() {
        ToolOutcomeTracker outcomes = newTracker();
        record(outcomes, "getFeatureByName", "not-json", false);
        assertTrue(answer(outcomes, "I created the sprint.").contains("invalid arguments"));
        assertEquals("Which feature should I use?", answer(outcomes, "Which feature should I use?"));
    }

    @Test
    void tracksRealCallbackReturnAndException() {
        ToolOutcomeTracker outcomes = newTracker();
        ToolCallback callback = mock(ToolCallback.class);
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

    @Test
    void tracksConcurrentCallsAndSurfacesSerializationFailure() {
        ToolOutcomeTracker outcomes = newTracker();
        IntStream.range(0, 100).parallel().forEach(i -> record(outcomes, "createSprint", "{\"name\":\"" + i + "\"}", true));
        assertEquals(100, outcomes.snapshot().size());
        assertTrue(outcomes.snapshot().stream().allMatch(outcome -> outcome.state() == ToolOutcomeTracker.State.RETURNED));
        assertThrows(IllegalStateException.class, () -> new KassandraToolCallResultConverter().convert(new Object(), Object.class));
    }

    @Test
    void preservesStreamFailureAndReportsUncertainWrite() {
        ToolOutcomeTracker outcomes = newTracker();
        record(outcomes, "createSprint", "{\"name\":\"Alpha\"}", false);
        AgentHarnessService harness = new AgentHarnessService(outcomes, text -> text);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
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
    void discoversEffectsUsingSpringToolNames() {
        Object featureTools = new ProxyFactory(new FeatureTools()).getProxy();
        SprintTools sprintTools = new SprintTools();
        Map<String, ToolOutcomeTracker.Kind> kinds = ToolOutcomeTracker.discoverKinds(featureTools, sprintTools);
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
    void rejectsMissingEffectsAndDuplicateToolNames() {
        IllegalStateException missing = assertThrows(IllegalStateException.class,
                () -> ToolOutcomeTracker.discoverKinds(new MissingEffectTools()));
        assertTrue(missing.getMessage().contains("missingEffect"));

        IllegalStateException duplicate = assertThrows(IllegalStateException.class,
                () -> ToolOutcomeTracker.discoverKinds(new AliasedTools(), new DuplicateTools()));
        assertTrue(duplicate.getMessage().contains("customName"));
    }

    private static ToolOutcomeTracker newTracker() {
        return new ToolOutcomeTracker(ToolOutcomeTracker.discoverKinds(new FeatureTools(), new SprintTools()));
    }

    private static class AliasedTools {
        @Tool(name = "customName")
        @ToolEffect(ToolEffect.Type.READ)
        String read() {
            return "";
        }

        String notATool() {
            return "";
        }
    }

    private static class MissingEffectTools {
        @Tool
        String missingEffect() {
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

    private static String answer(ToolOutcomeTracker outcomes, String modelAnswer) {
        AgentHarnessService harness = new AgentHarnessService(outcomes, text -> text);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.copy(harness)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response(modelAnswer)));
        List<ChatClientResponse> result = harness.adviseStream(request(), chain).collectList().block();
        verify(chain, times(1)).nextStream(any());
        assertNotNull(result);
        return result.getFirst().chatResponse().getResult().getOutput().getText();
    }

    private static ChatClientRequest request() {
        return new ChatClientRequest(new Prompt(new UserMessage("Add a sprint")), Map.of());
    }

    private static ChatClientResponse response(String text) {
        return new ChatClientResponse(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))), Map.of());
    }
}
