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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Stands in for the Claude Code CLI in a separate process. The first argument selects the behaviour.
 */
public final class FakeClaude {
    private FakeClaude() {
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    /**
     * Runs the selected behaviour.
     *
     * @param args behaviour followed by the CLI arguments
     * @throws Exception if the behaviour fails unexpectedly
     */
    public static void main(String[] args) throws Exception {
        List<String> arguments = List.of(args);
        String       input     = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        String       system    = Files.readString(Path.of(arguments.get(arguments.indexOf("--system-prompt-file") + 1)));
        String       config    = Files.readString(Path.of(arguments.get(arguments.indexOf("--mcp-config") + 1)));
        String       token     = System.getenv("KASSANDRA_MCP_TOKEN");
        switch (args[0]) {
            case "inspect" -> result("args=" + String.join(" ", args) + "|system=" + system + "|input=" + input
                    + "|key=" + System.getenv("ANTHROPIC_API_KEY") + "|token=" + token + "|config=" + config, false);
            case "stream" -> {
                delta("Grüße ");
                delta("🌍");
                result("Grüße 🌍", false);
            }
            case "tool" -> {
                init("connected");
                delta("Let me check.");
                String url = config.replaceAll(".*\"url\":\"([^\"]+)\".*", "$1");
                HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + token)
                        .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\","
                                + "\"params\":{\"name\":\"rename\",\"arguments\":{\"name\":\"Orion\"}}}")).build(), HttpResponse.BodyHandlers.ofString());
                result(response.statusCode() + " " + response.body(), false);
            }
            case "disconnected" -> {
                init("failed");
                result("I have no tools.", false);
            }
            case "limit" -> result("You've hit your session limit", true);
            case "crash" -> {
                System.err.println("boom");
                System.exit(3);
            }
            case "hang" -> {
                Files.writeString(Path.of(args[1]), Long.toString(ProcessHandle.current().pid()));
                Thread.sleep(60_000);
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }

    private static void delta(String text) {
        print("{\"type\":\"stream_event\",\"event\":{\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"" + escape(text) + "\"}}}");
    }

    private static void init(String status) {
        print("{\"type\":\"system\",\"subtype\":\"init\",\"mcp_servers\":[{\"name\":\"kassandra\",\"status\":\"" + status + "\"}]}");
    }

    private static void print(String line) {
        byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
        System.out.write(bytes, 0, bytes.length);
        System.out.flush();
    }

    private static void result(String text, boolean error) {
        print("{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":" + error + ",\"result\":\"" + escape(text) + "\"}");
    }
}
