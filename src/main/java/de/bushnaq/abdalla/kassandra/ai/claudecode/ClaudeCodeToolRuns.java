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

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks the tools each active Claude Code run may call through the MCP endpoint.
 * A run is addressed by an unguessable token that stops working when the run is closed.
 */
@Component
public class ClaudeCodeToolRuns {
    private final SecureRandom     random = new SecureRandom();
    private final Map<String, Run> runs   = new ConcurrentHashMap<>();

    /**
     * Opens a run exposing exactly the supplied tools.
     *
     * @param tools       tools supplied with the chat request
     * @param toolContext request context, including the user's security context
     * @return the open run
     */
    public Run open(List<ToolCallback> tools, Map<String, Object> toolContext) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        Run run = new Run(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes), tools, toolContext);
        runs.put(run.token(), run);
        return run;
    }

    /**
     * Finds an active run.
     *
     * @param token bearer token presented by the caller
     * @return the active run, or empty when the token is unknown or revoked
     */
    public Optional<Run> find(String token) {
        return token == null ? Optional.empty() : Optional.ofNullable(runs.get(token));
    }

    /**
     * Result of one tool call.
     *
     * @param text  text returned to the model
     * @param error whether the call failed
     */
    public record ToolResult(String text, boolean error) {
    }

    /**
     * Tools and request context available to one Claude Code process.
     */
    public final class Run implements AutoCloseable {
        private volatile boolean                   closed;
        private final    String                    token;
        private final    ToolContext               toolContext;
        private final    Map<String, ToolCallback> tools = new LinkedHashMap<>();

        private Run(String token, List<ToolCallback> tools, Map<String, Object> toolContext) {
            this.token       = token;
            this.toolContext = new ToolContext(toolContext);
            tools.forEach(tool -> this.tools.put(tool.getToolDefinition().name(), tool));
        }

        /**
         * Calls a tool. Calls of one run are serialized, as they are for the local models.
         *
         * @param name  tool name
         * @param input JSON arguments
         * @return tool output or a failure description for the model
         */
        public synchronized ToolResult call(String name, String input) {
            ToolCallback tool = tools.get(name);
            if (tool == null) {
                return new ToolResult("Unknown tool: " + name, true);
            }
            if (closed) {
                return new ToolResult("This request has ended.", true);
            }
            // The tools call the REST API with the chat user's credentials. Hide the MCP request so that
            // AbstractApi does not mistake it for that user's browser request.
            RequestAttributes mcpRequest = RequestContextHolder.getRequestAttributes();
            RequestContextHolder.resetRequestAttributes();
            try {
                String result = tool.call(input, toolContext);
                return new ToolResult(result == null ? "" : result, false);
            } catch (ToolExecutionException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                return new ToolResult(describe(cause), true);
            } catch (RuntimeException e) {
                return new ToolResult(describe(e), true);
            } finally {
                RequestContextHolder.setRequestAttributes(mcpRequest);
            }
        }

        /**
         * Revokes the token. A tool call that already started is allowed to finish.
         */
        @Override
        public void close() {
            closed = true;
            runs.remove(token);
        }

        private String describe(Throwable error) {
            return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        }

        /**
         * Gets the bearer token identifying this run.
         *
         * @return secret token
         */
        public String token() {
            return token;
        }

        /**
         * Lists the tools of this run.
         *
         * @return available tools
         */
        public List<ToolCallback> tools() {
            return List.copyOf(tools.values());
        }
    }
}
