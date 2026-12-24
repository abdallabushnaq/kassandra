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

import org.springframework.ai.tool.ToolCallback;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Optional;

/**
 * Minimal stateless MCP endpoint through which a Claude Code process calls the tools of its own run.
 * It implements only tool listing and tool calls.
 */
@RestController
public class ClaudeCodeMcpController {
    /**
     * Path of the MCP endpoint.
     */
    public static final  String             PATH             = "/mcp";
    private static final String             BEARER           = "Bearer ";
    private static final int                INVALID_PARAMS   = -32602;
    private static final int                INVALID_REQUEST  = -32600;
    private static final int                METHOD_NOT_FOUND = -32601;
    private static final int                PARSE_ERROR      = -32700;
    private static final String             PROTOCOL_VERSION = "2025-06-18";
    private final        JsonMapper         jsonMapper;
    private final        ClaudeCodeToolRuns toolRuns;

    /**
     * Creates the endpoint.
     *
     * @param toolRuns   active runs
     * @param jsonMapper JSON mapper
     */
    public ClaudeCodeMcpController(ClaudeCodeToolRuns toolRuns, JsonMapper jsonMapper) {
        this.toolRuns   = toolRuns;
        this.jsonMapper = jsonMapper;
    }

    private ObjectNode callTool(ClaudeCodeToolRuns.Run run, JsonNode params) {
        JsonNode                      arguments = params.path("arguments");
        ClaudeCodeToolRuns.ToolResult outcome   = run.call(params.path("name").asString(""),
                arguments.isObject() ? arguments.toString() : "{}");
        ObjectNode result = jsonMapper.createObjectNode();
        result.putArray("content").addObject().put("type", "text").put("text", outcome.text());
        result.put("isError", outcome.error());
        return result;
    }

    private ResponseEntity<String> error(JsonNode id, int code, String message) {
        ObjectNode response = envelope(id);
        response.putObject("error").put("code", code).put("message", message);
        return json(response);
    }

    private ObjectNode envelope(JsonNode id) {
        ObjectNode response = jsonMapper.createObjectNode().put("jsonrpc", "2.0");
        response.set("id", id == null ? jsonMapper.nullNode() : id);
        return response;
    }

    /**
     * Handles one MCP JSON-RPC message.
     *
     * @param authorization bearer token of an active run
     * @param body          JSON-RPC message
     * @return JSON-RPC response, or an empty response for notifications
     */
    @PostMapping(PATH)
    public ResponseEntity<String> handle(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                         @RequestBody String body) {
        Optional<ClaudeCodeToolRuns.Run> run = authorization == null || !authorization.startsWith(BEARER)
                ? Optional.empty() : toolRuns.find(authorization.substring(BEARER.length()));
        if (run.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        JsonNode message;
        try {
            message = jsonMapper.readTree(body);
        } catch (JacksonException e) {
            return error(null, PARSE_ERROR, "Invalid JSON");
        }
        if (!message.isObject() || !message.path("method").isString()) {
            return error(null, INVALID_REQUEST, "Expected a JSON-RPC request");
        }
        JsonNode id = message.get("id");
        if (id == null) {
            return ResponseEntity.accepted().build();
        }
        JsonNode params = message.path("params");
        return switch (message.path("method").asString("")) {
            case "initialize" -> result(id, initialize(params));
            case "ping" -> result(id, jsonMapper.createObjectNode());
            case "tools/list" -> result(id, listTools(run.get()));
            case "tools/call" -> params.path("name").isString() ? result(id, callTool(run.get(), params))
                    : error(id, INVALID_PARAMS, "Missing tool name");
            default -> error(id, METHOD_NOT_FOUND, "Method not found");
        };
    }

    private ObjectNode initialize(JsonNode params) {
        ObjectNode result = jsonMapper.createObjectNode();
        result.put("protocolVersion", params.path("protocolVersion").asString(PROTOCOL_VERSION));
        result.putObject("capabilities").putObject("tools");
        result.putObject("serverInfo").put("name", "kassandra").put("version", "1.0");
        return result;
    }

    private ResponseEntity<String> json(ObjectNode response) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(response.toString());
    }

    private ObjectNode listTools(ClaudeCodeToolRuns.Run run) {
        ObjectNode result = jsonMapper.createObjectNode();
        ArrayNode  tools  = result.putArray("tools");
        for (ToolCallback callback : run.tools()) {
            ObjectNode tool = tools.addObject();
            tool.put("name", callback.getToolDefinition().name());
            tool.put("description", callback.getToolDefinition().description());
            tool.set("inputSchema", jsonMapper.readTree(callback.getToolDefinition().inputSchema()));
        }
        return result;
    }

    private ResponseEntity<String> result(JsonNode id, ObjectNode result) {
        ObjectNode response = envelope(id);
        response.set("result", result);
        return json(response);
    }

    /**
     * Reports that this endpoint offers no server-initiated event stream.
     *
     * @return method-not-allowed response
     */
    @GetMapping(PATH)
    public ResponseEntity<Void> stream() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).build();
    }
}
