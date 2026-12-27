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

package de.bushnaq.abdalla.kassandra.rest.api;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;


@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class UserApiTest extends AbstractTestUtil {
    private static final UUID                      FAKE_ID           = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final  String                    FIRST_START_DATE  = "2024-03-14";
    public static final  String                    SECOND_START_DATE = "2025-07-01";
    @Autowired
    protected            PersistingEntityGenerator peg;

    @Test
    public void anonymousSecurity() {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            peg.addRandomUsers(1);
            SecurityContextHolder.clearContext();
        }

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            peg.addRandomUser(LocalDate.parse(FIRST_START_DATE));
        });

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            List<User> allUsers = peg.userApi.getAll();
        });

        {
            User      user           = peg.getUsers().getFirst();
            LocalDate lastWorkingDay = user.getLastWorkingDay();
            try {
                user.setLastWorkingDay(LocalDate.parse(SECOND_START_DATE));
                peg.updateUser(user);
                fail("should not be able to update");
            } catch (AuthenticationCredentialsNotFoundException e) {
                //restore fields to match db for later tests in @AfterEach
                user.setLastWorkingDay(lastWorkingDay);
            }
        }

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            peg.removeUser(peg.getUsers().getFirst().getId());
        });

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            User user = peg.userApi.getById(peg.getUsers().getFirst().getId());
        });
    }

    @BeforeEach
    protected void beforeEach(TestInfo testInfo) {
        super.beforeEach(testInfo);
        peg.init();
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void create() throws Exception {
        //create the users
        peg.addRandomUsers(1);

        peg.testUsers();
        printTables();
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void delete() throws Exception {
        //create the users
        peg.addRandomUsers(2);
        peg.removeUser(peg.getUsers().getFirst().getId());

    }

    /** Access to a product is not enough, and old work does not count. */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void getAllOfProduct() throws Exception {
        peg.addRandomUsers(4);
        List<User> users   = List.copyOf(peg.getUsers());
        Product    product = peg.addProduct("Product");
        Feature    feature = peg.addFeature(peg.addVersion(product, "1.0.0"), "Feature");
        Status[]   states  = {Status.CREATED, Status.STARTED, Status.CLOSED};
        for (int i = 0; i < states.length; i++) {
            Sprint sprint = peg.addSprint(feature, "Sprint " + states[i]);
            peg.addTask("Task", "1h", "2h", users.get(i), sprint, null, null);
            sprint.setStatus(states[i]);
            peg.sprintApi.update(sprint);
        }
        UUID withoutTask = users.get(3).getId();
        // The person who creates a product has access already
        if (peg.productAclApi.getAcl(product.getId()).stream().noneMatch(entry -> withoutTask.equals(entry.getUserId()))) {
            peg.productAclApi.grantUserAccess(product.getId(), withoutTask);
        }
        assertEquals(Set.of(users.get(0).getId(), users.get(1).getId()),
                peg.userApi.getAllOfProduct(product.getId()).stream().map(User::getId).collect(Collectors.toSet()));
    }

    @Test
    public void getAllEmpty() throws Exception {
        //get empty list
        PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        List<User> allUsers = peg.userApi.getAll();
        assertEquals(0, allUsers.size());
    }

    @Test
    public void getById() throws Exception {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            //create the users
            peg.addRandomUsers(1);
            PersistingEntityGenerator.setUser("user", "ROLE_USER");
        }

        //get user by id
        {
            User user = peg.userApi.getById(peg.getUsers().first().getId());
            assertUserEquals(peg.getUsers().first(), user);
        }

        peg.testUsers();
        printTables();
    }

    @Test
    public void getByUnknownId() throws Exception {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            //create the users
            peg.addRandomUsers(1);
            PersistingEntityGenerator.setUser("user", "ROLE_USER");
        }

        //get by unknown id
        {
            try {
                User user = peg.userApi.getById(FAKE_ID);
                fail("User should not exist");
            } catch (ResponseStatusException e) {
                //expected
            }
        }
        peg.testUsers();
        printTables();
    }

    @Test
    public void search() throws Exception {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            //create the users
            peg.addRandomUsers(10);
            PersistingEntityGenerator.setUser("user", "ROLE_USER");
        }

        //get user by id
        {
            List<User> users = peg.userApi.searchByName("ri");
            assertEquals(3, users.size());
        }

        peg.testUsers();
        printTables();
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void update() throws Exception {
        UUID id;

        //create the user with australian locale
        {
            User user = peg.addRandomUser(LocalDate.parse(FIRST_START_DATE));
            id = user.getId();
        }

        //test if the location was persisted correctly
        {
            User user = peg.userApi.getById(id);
            assertEquals(LocalDate.parse(FIRST_START_DATE), user.getLocations().getFirst().getStart());
        }

        Thread.sleep(1000);//ensure that update time is different

        //user leaves the company
        {
            User user = peg.userApi.getById(id);
            user.setLastWorkingDay(LocalDate.parse(SECOND_START_DATE));
            peg.updateUser(user);
        }

        peg.testUsers();
        printTables();
    }

    @Test
    public void userSecurity() {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            peg.addRandomUsers(1);
            PersistingEntityGenerator.setUser("user", "ROLE_USER");
        }

        assertThrows(AccessDeniedException.class, () -> {
            peg.addRandomUser(LocalDate.parse(FIRST_START_DATE));
        });

        {
            User      user           = peg.getUsers().getFirst();
            LocalDate lastWorkingDay = user.getLastWorkingDay();
            try {
                user.setLastWorkingDay(LocalDate.parse(SECOND_START_DATE));
                peg.updateUser(user);
                fail("should not be able to update");
            } catch (AccessDeniedException e) {
                //restore fields to match db for later tests in @AfterEach
                user.setLastWorkingDay(lastWorkingDay);
            }
        }

        assertThrows(AccessDeniedException.class, () -> {
            peg.removeUser(peg.getUsers().getFirst().getId());
        });
    }
}