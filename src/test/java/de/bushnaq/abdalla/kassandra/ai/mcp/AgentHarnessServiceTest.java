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
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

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
        AtomicBoolean           toolCalled = new AtomicBoolean();
        AgentHarnessService     harness    = new AgentHarnessService(toolCalled, text -> text);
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
    void doesNotRetryAfterAToolCallAndFailsAfterRepeatedUnsupportedClaims() {
        AtomicBoolean       toolCalled = new AtomicBoolean(true);
        AgentHarnessService harness    = new AgentHarnessService(toolCalled, text -> text);
        StreamAdvisorChain  chain      = mock(StreamAdvisorChain.class);
        when(chain.copy(harness)).thenReturn(chain);
        when(chain.nextStream(any())).thenReturn(Flux.just(response("I created the sprint.")));

        assertNotNull(harness.adviseStream(request(), chain).collectList().block());
        verify(chain, times(1)).nextStream(any());

        toolCalled.set(false);
        assertThrows(IllegalStateException.class, () -> harness.adviseStream(request(), chain).collectList().block());
        verify(chain, times(4)).nextStream(any());
    }

    private static ChatClientRequest request() {
        return new ChatClientRequest(new Prompt(new UserMessage("Add a sprint")), Map.of());
    }

    private static ChatClientResponse response(String text) {
        return new ChatClientResponse(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))), Map.of());
    }
}
