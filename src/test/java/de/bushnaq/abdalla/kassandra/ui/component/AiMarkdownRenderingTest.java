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

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.select.Select;
import com.sun.net.httpserver.HttpServer;
import de.bushnaq.abdalla.kassandra.ai.OpenAiConfiguration;
import de.bushnaq.abdalla.kassandra.ai.OpenAiConfiguration.AiProvider;
import de.bushnaq.abdalla.kassandra.ai.lmstudio.LmStudioService;
import de.bushnaq.abdalla.kassandra.ai.mcp.AiAssistantService;
import de.bushnaq.abdalla.kassandra.dao.ServerSettingDAO;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.repository.ServerSettingRepository;
import de.bushnaq.abdalla.kassandra.rest.api.ServerSettingsApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.security.SecuritySecretService;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.ui.view.ServerSettingsView;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
class AiMarkdownRenderingTest extends AbstractTestUtil {
    private static final String RESPONSE = "## Heading\n\n- **Bold**\n- [Link](https://example.com)\n\n| A | B |\n| - | - |\n| 1 | 2 |";

    /**
     * Supplies an executable tool for the OpenAI-compatible streaming test.
     */
    public static class TestSprintTool {
        private final AtomicInteger calls = new AtomicInteger();

        /**
         * Returns a small tool result.
         *
         * @return tool result
         */
        @Tool(description = "Check a sprint")
        public String checkSprint() {
            calls.incrementAndGet();
            return "sprint checked";
        }
    }

    @Test
    void providerSelectionKeepsLmStudioManagementConsistentWithStartup() {
        ServerSettingsService settings = mock(ServerSettingsService.class);
        when(settings.isCategoryEnabled("lm-studio")).thenReturn(true);
        assertTrue(new LmStudioService(settings, AiProvider.LM_STUDIO).isEnabledForChat());
        assertFalse(new LmStudioService(settings, AiProvider.UNSLOTH).isEnabledForChat());
        verify(settings, times(1)).isCategoryEnabled("lm-studio");
    }

    @Test
    void startupSettingsUseEnvironmentOnlyWhenNoDatabaseValueExists() {
        ServerSettingsCatalogue catalogue = new ServerSettingsCatalogue();
        catalogue.initializeDefinitions();
        ServerSettingRepository repository = mock(ServerSettingRepository.class);
        SecuritySecretService secrets = mock(SecuritySecretService.class);
        MockEnvironment environment = new MockEnvironment()
                .withProperty(Keys.AI_PROVIDER, "unsloth")
                .withProperty(Keys.UNSLOTH_BASE_URL, "http://127.0.0.1:8888")
                .withProperty(Keys.UNSLOTH_API_KEY, "environment-key");
        ServerSettingsService settings = new ServerSettingsService();
        ReflectionTestUtils.setField(settings, "serverSettingsCatalogue", catalogue);
        ReflectionTestUtils.setField(settings, "serverSettingRepository", repository);
        ReflectionTestUtils.setField(settings, "securitySecretService", secrets);
        ReflectionTestUtils.setField(settings, "environment", environment);

        assertEquals("unsloth", settings.value(Keys.AI_PROVIDER));
        assertEquals("environment-key", settings.secretValue(Keys.UNSLOTH_API_KEY));
        OpenAiConfiguration configuration = new OpenAiConfiguration();
        ReflectionTestUtils.setField(configuration, "serverSettingsService", settings);
        AiProvider provider = configuration.aiProvider();
        assertEquals(AiProvider.UNSLOTH, provider);

        ServerSettingDAO storedProvider = new ServerSettingDAO();
        storedProvider.setValue("openai");
        when(repository.findById(Keys.AI_PROVIDER)).thenReturn(Optional.of(storedProvider));
        assertEquals("openai", settings.value(Keys.AI_PROVIDER));
        ServerSettingDAO clearedSecret = new ServerSettingDAO();
        clearedSecret.setValue("");
        when(repository.findById(Keys.UNSLOTH_API_KEY)).thenReturn(Optional.of(clearedSecret));
        assertEquals("", settings.secretValue(Keys.UNSLOTH_API_KEY));
        assertEquals(AiProvider.UNSLOTH, provider);

        when(repository.findById(Keys.AI_PROVIDER)).thenReturn(Optional.empty());
        environment.setProperty(Keys.AI_PROVIDER, "invalid");
        assertThrows(IllegalArgumentException.class, () -> settings.value(Keys.AI_PROVIDER));
    }

    @Test
    void unslothConnectionStreamsAndExecutesToolCalls() throws Exception {
        List<String> bodies = new ArrayList<>();
        List<String> authorizations = new ArrayList<>();
        List<String> paths = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            paths.add(exchange.getRequestURI().getPath());
            authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String delta = bodies.size() == 1
                    ? "{\"role\":\"assistant\",\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"checkSprint\",\"arguments\":\"{}\"}}]}"
                    : "{\"role\":\"assistant\",\"content\":\"Sprint checked.\"}";
            String finish = bodies.size() == 1 ? "tool_calls" : "stop";
            String response = "data: {\"id\":\"test\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\",\"choices\":[{\"index\":0,\"delta\":"
                    + delta + ",\"finish_reason\":null}]}\n\n"
                    + "data: {\"id\":\"test\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\""
                    + finish + "\"}]}\n\n"
                    + "data: [DONE]\n\n";
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            ServerSettingsCatalogue catalogue = new ServerSettingsCatalogue();
            catalogue.initializeDefinitions();
            ServerSettingRepository repository = mock(ServerSettingRepository.class);
            MockEnvironment environment = new MockEnvironment()
                    .withProperty(Keys.AI_PROVIDER, "unsloth")
                    .withProperty(Keys.UNSLOTH_BASE_URL, "http://127.0.0.1:" + server.getAddress().getPort() + "/")
                    .withProperty(Keys.UNSLOTH_API_KEY, "test-key")
                    .withProperty(Keys.AI_MCP_MODEL, "test-model")
                    .withProperty(Keys.AI_MAX_TOKENS, "100");
            ServerSettingsService settings = new ServerSettingsService();
            ReflectionTestUtils.setField(settings, "serverSettingsCatalogue", catalogue);
            ReflectionTestUtils.setField(settings, "serverSettingRepository", repository);
            ReflectionTestUtils.setField(settings, "environment", environment);
            OpenAiConfiguration configuration = new OpenAiConfiguration();
            ReflectionTestUtils.setField(configuration, "serverSettingsService", settings);
            DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
            AiProvider provider = configuration.aiProvider();
            OpenAiChatModel model = configuration.openAiChatModel(
                    beanFactory.getBeanProvider(io.micrometer.observation.ObservationRegistry.class),
                    beanFactory.getBeanProvider(org.springframework.ai.chat.observation.ChatModelObservationConvention.class), provider);
            TestSprintTool tool = new TestSprintTool();
            String answer = ChatClient.builder(model).defaultTools(tool).build().prompt("Check sprint").stream().content()
                    .collectList().block(Duration.ofSeconds(30)).stream().reduce("", String::concat);
            assertEquals(AiProvider.UNSLOTH, provider);
            assertEquals("Sprint checked.", answer);
            assertEquals(1, tool.calls.get());
            assertEquals(List.of("/v1/chat/completions", "/v1/chat/completions"), paths);
            assertEquals(List.of("Bearer test-key", "Bearer test-key"), authorizations);
            assertTrue(bodies.get(0).contains("\"checkSprint\""));
            assertTrue(bodies.get(0).contains("\"model\":\"test-model\""));
            assertTrue(bodies.get(0).contains("\"stream\":true"));
            assertTrue(bodies.get(1).contains("sprint checked"));
            verify(repository, never()).findById(Keys.OPENAI_API_KEY);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void chatReplaysOnlyAssistantMessagesAsMarkdown() {
        ChatPanelSessionState state = new ChatPanelSessionState();
        state.getOrCreateSlot("route").messages.addAll(List.of(
                new ChatPanelSessionState.ChatMessageRecord("user", "**literal**"),
                new ChatPanelSessionState.ChatMessageRecord("ai", RESPONSE),
                new ChatPanelSessionState.ChatMessageRecord("tool", "**tool**")));
        ChatAgentPanel panel = panel(state);

        panel.restoreOrStart("route");
        Div             history  = (Div) ReflectionTestUtils.getField(panel, "conversationHistory");
        List<Component> messages = history.getChildren().toList();
        assertEquals(3, messages.size());
        Span user = (Span) messages.get(0).getChildren().skip(1).findFirst().orElseThrow();
        assertEquals("**literal**", user.getText());
        ChatMarkdown chatMarkdown = (ChatMarkdown) messages.get(1).getChildren().skip(1).findFirst().orElseThrow();
        Markdown response = chatMarkdown.getMarkdown();
        assertFalse(chatMarkdown.getElement().hasAttribute("streaming"));
        assertEquals(RESPONSE, response.getContent());
        assertEquals(ChatAgentPanel.AI_LAST_RESPONSE, response.getId().orElseThrow());
        assertTrue(response.isLineBreaks());
        Span tool = (Span) messages.get(2).getChildren().skip(1).findFirst().orElseThrow();
        assertEquals("**tool**", tool.getText());
    }

    private ChatAgentPanel panel(ChatPanelSessionState state) {
        return new ChatAgentPanel(mock(AiAssistantService.class), mock(UserApi.class), state,
                mock(ServerSettingsService.class));
    }

    @Test
    void reasoningEffortSettingUsesASelectEditor() {
        ServerSettingsApi api = mock(ServerSettingsApi.class);
        when(api.getAll()).thenReturn(List.of());
        ServerSettingsView view    = new ServerSettingsView(api);
        ServerSetting      setting = new ServerSetting();
        setting.setType("TEXT");
        setting.setKey(Keys.AI_FILTER_REASONING_EFFORT);
        setting.setValue("default");
        setting.setOptions(List.of("default", "low", "medium", "high"));

        Div row = ReflectionTestUtils.invokeMethod(view, "createEditor", setting, true);

        assertNotNull(row);
        Select<?> select = (Select<?>) row.getChildren().findFirst().orElseThrow();
        assertEquals("default", select.getValue());
        assertTrue(select.isEnabled());
    }

    @Test
    void streamingBubbleUsesMarkdownAndPreservesSoftBreaks() {
        ChatAgentPanel panel    = panel(null);
        ChatMarkdown   chatMarkdown = ReflectionTestUtils.invokeMethod(panel, "startAiStreamingBubble");
        assertNotNull(chatMarkdown);
        assertTrue(chatMarkdown.getElement().hasAttribute("streaming"));
        Markdown response = chatMarkdown.getMarkdown();
        response.setContent(RESPONSE);
        assertEquals(RESPONSE, response.getContent());
        assertTrue(response.isLineBreaks());
        assertEquals(ChatAgentPanel.AI_LAST_RESPONSE, response.getId().orElseThrow());
        chatMarkdown.finishStreaming();
        assertFalse(chatMarkdown.getElement().hasAttribute("streaming"));
    }
}
