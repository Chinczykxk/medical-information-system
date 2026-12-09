
package com.medicalsystem.security;

import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginHttpIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    // TEST 1 - poprawne logowanie i sesja
    @Test
    void shouldLoginAndRememberUserInSession() throws Exception {

        // ARRANGE
        String username = "test_" +
                UUID.randomUUID().toString().substring(0, 8);

        String password = "BezpieczneHaslo123!";

        userService.createUser(
                username,
                password,
                "Jan",
                "Kowalski"
        );

        // ACT - logowanie przez HTTP
        MvcResult result = mockMvc.perform(
                        formLogin()
                                .user(username)
                                .password(password)
                )
                .andExpect(authenticated().withUsername(username))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest().getSession(false);

        assertNotNull(session);

        // ASSERT - kolejne zadanie z tą samą sesją
        mockMvc.perform(
                        get("/api/auth/me").session(session)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username));
    }

    // TEST 2 - błędne hasło
    @Test
    void shouldRejectIncorrectPassword() throws Exception {

        // ARRANGE
        String username = "test_" +
                UUID.randomUUID().toString().substring(0, 8);

        userService.createUser(
                username,
                "PoprawneHaslo123!",
                "Anna",
                "Nowak"
        );

        // ACT + ASSERT
        mockMvc.perform(
                        formLogin()
                                .user(username)
                                .password("BledneHaslo123!")
                )
                .andExpect(unauthenticated());
    }

    // TEST 3 - wylogowanie unieważnia sesję
    @Test
    void shouldInvalidateSessionAfterLogout() throws Exception {

        // ARRANGE
        String username = "test_" +
                UUID.randomUUID().toString().substring(0, 8);

        String password = "BezpieczneHaslo123!";

        userService.createUser(
                username,
                password,
                "Jan",
                "Kowalski"
        );

        MvcResult loginResult = mockMvc.perform(
                        formLogin()
                                .user(username)
                                .password(password)
                )
                .andExpect(authenticated().withUsername(username))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest().getSession(false);

        assertNotNull(session);

        // ACT - żądanie wylogowania z sesją i tokenem CSRF
        mockMvc.perform(
                        post("/logout")
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().is3xxRedirection());

        // ASSERT - sesja została unieważniona
        assertTrue(session.isInvalid());
    }

    // TEST 4 - wylogowanie bez CSRF jest blokowane
    @Test
    void shouldRejectLogoutWithoutCsrfToken() throws Exception {

        mockMvc.perform(
                        post("/logout")
                )
                .andExpect(status().isForbidden());
    }
}
