/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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

import de.bushnaq.abdalla.kassandra.ui.view.LoginView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import static com.vaadin.flow.spring.security.VaadinSecurityConfigurer.vaadin;

@EnableWebSecurity
@EnableMethodSecurity(securedEnabled = true, prePostEnabled = true)
@Configuration
public class SecurityConfig {
    public static final String OIDC_PASSWORD = "password";
    public static final String TEST_PASSWORD = "test-password";
    Logger logger = LoggerFactory.getLogger(this.getClass());

    /**
     * Separate security configuration for H2 Console
     * This must have higher precedence to avoid conflicts with Vaadin security
     */
    @Bean
    @Order(1) // Highest precedence for H2 console
    public SecurityFilterChain h2ConsoleSecurityFilterChain(HttpSecurity http) throws Exception {
        logger.info(">>> Configuring security chain (1/4) H2 console");
        return http
                .securityMatcher("/h2-console/**") // Apply only to H2 console
                .authorizeHttpRequests(authorize -> authorize
                        .anyRequest().permitAll()
                )
                .csrf(AbstractHttpConfigurer::disable) // Disable CSRF for H2 console
                .formLogin(AbstractHttpConfigurer::disable) // Disable form login
                .httpBasic(AbstractHttpConfigurer::disable) // Disable HTTP basic auth
                .logout(AbstractHttpConfigurer::disable) // Disable logout
                .headers(headers -> headers
                        .frameOptions(frameOptions -> frameOptions.disable())
                )
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Vaadin security filter chain for basic authentication.
     * This is only active when OIDC is NOT configured (i.e., when OidcSecurityConfig is not loaded).
     * When OIDC is configured, OidcSecurityConfig will provide the Vaadin security instead.
     */
    @Bean
    @Order(4) // Lowest precedence - catch-all for Vaadin UI
    @ConditionalOnMissingBean(name = "oidcSecurityFilterChain")
    public SecurityFilterChain vaadinSecurityFilterChain(HttpSecurity http, AuthenticationManager authenticationManager) throws Exception {
        logger.info(">>> Configuring security chain (4/4) basic authentication for Vaadin");

        // Set up Vaadin specific security configuration.
        // Use /ui/login as the default redirect — "/" has no Vaadin view mapped under /ui/*.
        http.with(vaadin(), vaadin -> vaadin.loginView("/login", "/ui/login"));

        // Allow access to the login page and static resources without authentication
        http.authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/").permitAll()
                .requestMatchers("/" + LoginView.ROUTE).permitAll()
                .requestMatchers("/VAADIN/**").permitAll()
                .requestMatchers("/css/**").permitAll()
                .requestMatchers("/styles.css").permitAll()
                .requestMatchers("/js/**").permitAll()
                .requestMatchers("/ui/icons/**").permitAll()
                .requestMatchers("/ui/images/**").permitAll()
                .requestMatchers("/ui/report/**").permitAll()
                .requestMatchers("/frontend/**").permitAll()
                .requestMatchers("/frontend-es5/**").permitAll()
                .requestMatchers("/frontend-es6/**").permitAll()
        );

        // Configure form login for test users
        http.formLogin(form -> form
                .loginPage("/" + LoginView.ROUTE)
                .defaultSuccessUrl("/ui/", true)
                .permitAll()
        );

        // Configure logout
        http.logout(logout -> logout
                .logoutSuccessUrl("/" + LoginView.ROUTE)
                .permitAll()
        );

        // Use the authentication manager with test users
        http.authenticationManager(authenticationManager);

        return http.build();
    }
}
