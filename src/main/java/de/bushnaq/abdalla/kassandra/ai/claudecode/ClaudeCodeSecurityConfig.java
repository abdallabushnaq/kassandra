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

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * Restricts the Claude Code MCP endpoint to processes on this computer.
 * {@link ClaudeCodeMcpController} additionally requires the token of an active run.
 */
@Configuration
public class ClaudeCodeSecurityConfig {

    /**
     * Creates the MCP endpoint's filter chain.
     *
     * @param http Spring Security HTTP configuration
     * @return configured filter chain
     * @throws Exception when Spring Security cannot build the chain
     */
    @Bean
    @Order(2)
    public SecurityFilterChain claudeCodeMcpSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(ClaudeCodeMcpController.PATH)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().access((authentication, context) ->
                        new AuthorizationDecision(isLoopback(context.getRequest().getRemoteAddr()))))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) -> response.setStatus(HttpServletResponse.SC_FORBIDDEN))
                        .accessDeniedHandler((request, response, exception) -> response.setStatus(HttpServletResponse.SC_FORBIDDEN)))
                .build();
    }

    private static boolean isLoopback(String address) {
        try {
            return InetAddress.getByName(address).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
