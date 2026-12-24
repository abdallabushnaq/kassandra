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

import de.bushnaq.abdalla.kassandra.ai.OpenAiConfiguration.AiProvider;
import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeChatModel;
import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeToolRuns;
import de.bushnaq.abdalla.kassandra.ai.mcp.AiAssistantService;
import de.bushnaq.abdalla.kassandra.ai.mcp.ContextPropagatingToolCallbackProvider;
import de.bushnaq.abdalla.kassandra.ai.mcp.ToolContextHelper;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.product.ProductTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.usergroup.UserGroupTools;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractUiTestUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies provider selection and access to the real tools through the secured MCP endpoint.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"kassandra.ai.provider=claude-code", "kassandra.claude-code.model=haiku"})
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class ClaudeCodeMcpEndpointTest extends AbstractUiTestUtil {
    @Autowired
    private AiAssistantService aiAssistantService;
    @Autowired
    private AiProvider         aiProvider;
    @Autowired
    private ChatModel          chatModel;
    @Autowired
    private MockMvc            mockMvc;
    @LocalServerPort
    private int                port;
    @Autowired
    private ProductTools       productTools;
    @Autowired
    private ClaudeCodeToolRuns toolRuns;
    @Autowired
    private UserGroupTools     userGroupTools;

    private HttpResponse<String> call(String token, String tool, String arguments) throws Exception {
        return send(token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
                + "\",\"arguments\":" + arguments + "}}");
    }

    private ClaudeCodeToolRuns.Run open(Object tools) {
        return toolRuns.open(List.of(new ContextPropagatingToolCallbackProvider(
                        MethodToolCallbackProvider.builder().toolObjects(tools).build()).getToolCallbacks()),
                ToolContextHelper.buildContextMap(SecurityContextHolder.getContext(), null));
    }

    private HttpResponse<String> send(String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp"))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Selects Claude Code from the ordinary provider setting.
     */
    @Test
    public void providerSettingSelectsClaudeCode() {
        assertEquals(AiProvider.CLAUDE_CODE, aiProvider);
        assertInstanceOf(ClaudeCodeChatModel.class, chatModel);
        assertEquals("Claude Code (haiku)", aiAssistantService.getModelName());
    }

    /**
     * Rejects callers without an active token or from another computer.
     *
     * @throws Exception if a request fails
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void rejectsUnknownTokensAndRemoteCallers() throws Exception {
        String list = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";
        assertEquals(401, send(null, list).statusCode());
        assertEquals(401, send("wrong", list).statusCode());
        ClaudeCodeToolRuns.Run run = open(productTools);
        try (run) {
            assertEquals(200, send(run.token(), list).statusCode());
            mockMvc.perform(post("/mcp").content(list).header("Authorization", "Bearer " + run.token())
                    .with(request -> {
                        request.setRemoteAddr("192.0.2.1");
                        return request;
                    })).andExpect(status().isForbidden());
        }
        assertEquals(401, send(run.token(), list).statusCode());
    }

    /**
     * Creates, reads and deletes a product, and exposes no tool outside the run.
     *
     * @throws Exception if a request fails
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void readsAndWritesAsTheChatUser() throws Exception {
        try (ClaudeCodeToolRuns.Run run = open(productTools)) {
            String tools = send(run.token(), "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}").body();
            assertTrue(tools.contains("\"createProduct\"") && tools.contains("\"inputSchema\""), tools);
            assertFalse(tools.contains("deleteUser"), tools);
            assertTrue(call(run.token(), "deleteUser", "{}").body().contains("Unknown tool"));

            String created = call(run.token(), "createProduct", "{\"name\":\"Claude Orion\"}").body();
            assertTrue(created.contains("\"isError\":false"), created);
            assertTrue(call(run.token(), "getAllProducts", "{}").body().contains("Claude Orion"));
            String deleted = call(run.token(), "deleteProductByName", "{\"name\":\"Claude Orion\"}").body();
            assertTrue(deleted.contains("\"isError\":false"), deleted);
            assertFalse(call(run.token(), "getAllProducts", "{}").body().contains("Claude Orion"));
        }
    }

    /**
     * Applies the chat user's permissions to tool calls.
     *
     * @throws Exception if a request fails
     */
    @Test
    @WithMockUser(username = "user", roles = "USER")
    public void ordinaryUserCannotUseAdministratorTools() throws Exception {
        try (ClaudeCodeToolRuns.Run run = open(userGroupTools)) {
            String response = call(run.token(), "getAllUserGroups", "{}").body();
            assertTrue(response.contains("\"isError\":true"), response);
        }
    }
}
