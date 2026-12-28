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

package de.bushnaq.abdalla.kassandra.ui.view;

import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Checks the login page when a sign-in does not work, and that nothing signs a user out by mistake. */
@Tag("IntegrationUiTest")
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"server.port=${test.server.port:0}", "spring.security.basic.enabled=false"}
)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class LoginIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;

    private boolean isErrorShown() {
        return seleniumHandler.getDriver().findElements(By.id(LoginView.ERROR_ID)).stream().anyMatch(element -> element.isDisplayed());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void failedSignInIsShown() {
        String server = "http://localhost:" + allocatedPort;
        seleniumHandler.getAndCheck(server + "/ui/" + LoginView.ROUTE);
        String link = seleniumHandler.findElement(By.id(LoginView.OIDC_LOGIN_BUTTON)).getAttribute("href");
        assertFalse(isErrorShown(), "nothing went wrong yet");

        // The provider answers to a sign-in that this browser never started
        String provider = link.substring(link.lastIndexOf('/') + 1);
        seleniumHandler.getDriver().get(server + "/login/oauth2/code/" + provider + "?code=unknown&state=unknown");
        seleniumHandler.waitUntil(driver -> isErrorShown());
        seleniumHandler.waitForElementToBeClickable(LoginView.OIDC_LOGIN_BUTTON);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void lateMessageOfTheLoginPageStartsNoNewSession() throws Exception {
        // The ID of the session changes with the sign-in, so the server does not know the old one anymore
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + allocatedPort
                        + "/ui/VAADIN/push?v-r=push&v-uiId=0&v-pushId=any&X-Atmosphere-Transport=close&X-Atmosphere-tracking-id=any"))
                .header("Cookie", "JSESSIONID=55398244922EB08E4D256AC8A22498FB")
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertEquals(List.of(), response.headers().allValues("Set-Cookie"), "a new session would sign the user out");
        }
    }
}
