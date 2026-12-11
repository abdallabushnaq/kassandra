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

package de.bushnaq.abdalla.kassandra.security;

import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@Profile("test")
@Slf4j
class TestSecurityConfiguration {
    @Bean
    InMemoryUserDetailsManager testUsers(PasswordEncoder passwordEncoder) {
        return new InMemoryUserDetailsManager(
                user("admin-user", "ADMIN", passwordEncoder),
                user("user", "USER", passwordEncoder),
                user("christopher.paul@kassandra.org", "ADMIN", passwordEncoder),
                user("kristen.hubbell@kassandra.org", "USER", passwordEncoder),
                user("claudine.fick@kassandra.org", "USER", passwordEncoder),
                user("randy.asmus@kassandra.org", "USER", passwordEncoder),
                user("jennifer.holleman@kassandra.org", "USER", passwordEncoder),
                user("mark.moen@kassandra.org", "USER", passwordEncoder),
                user("bessie.richardson@kassandra.org", "USER", passwordEncoder),
                user("grace.martin@kassandra.org", "USER", passwordEncoder));
    }

    @Bean
    DaoAuthenticationProvider testDaoAuthenticationProvider(UserDetailsService testUsers, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(testUsers);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    AuthenticationManager testAuthenticationManager(DaoAuthenticationProvider testDaoAuthenticationProvider) {
        return new ProviderManager(testDaoAuthenticationProvider);
    }

    @Bean
    @Order(0)
    SecurityFilterChain testApiSecurityFilterChain(
            HttpSecurity http,
            AuthenticationManager testAuthenticationManager,
            OidcAuthenticationManagerResolver oidcAuthenticationManagerResolver) throws Exception {
        log.info("Configuring test-only Basic and OIDC Bearer authentication for REST API endpoints");
        return http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(Customizer.withDefaults())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationManagerResolver(oidcAuthenticationManagerResolver))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.getWriter().write("Authentication required");
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.getWriter().write("Access denied");
                        }))
                .authenticationManager(testAuthenticationManager)
                .build();
    }

    private UserDetails user(String username, String role, PasswordEncoder passwordEncoder) {
        return User.withUsername(username)
                .password(passwordEncoder.encode(SecurityConfig.TEST_PASSWORD))
                .roles(role)
                .build();
    }
}
