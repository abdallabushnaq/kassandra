/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Ignores the message that closes the push connection of a page, if its session does not exist anymore.
 * <p>
 * The login page sends this message when the browser leaves it. The sign-in then changes the ID of the session. If the
 * message arrives after that, Vaadin would create a new session for it, and the browser would replace the session of the
 * user with the empty one: the user would see the login page again.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LatePushCloseFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        boolean closes = "close".equals(request.getParameter("X-Atmosphere-Transport"));
        if (closes && request.getRequestedSessionId() != null && !request.isRequestedSessionIdValid()) {
            return; // there is nothing to close
        }
        chain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().endsWith("/VAADIN/push");
    }
}
