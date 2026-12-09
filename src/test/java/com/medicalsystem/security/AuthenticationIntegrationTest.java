
package com.medicalsystem.security;

import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AuthenticationIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private AuthenticationConfiguration authenticationConfiguration;

    @Test
    void shouldLoginWithCorrectPassword() throws Exception {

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

        // ACT
        Authentication authentication = authenticationConfiguration
                .getAuthenticationManager()
                .authenticate(
                        UsernamePasswordAuthenticationToken.unauthenticated(
                                username,
                                password
                        )
                );

        // ASSERT
        assertTrue(authentication.isAuthenticated());
        assertEquals(username, authentication.getName());
    }

    @Test
    void shouldRejectWrongPassword() throws Exception {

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
        assertThrows(
                AuthenticationException.class,
                () -> authenticationConfiguration
                        .getAuthenticationManager()
                        .authenticate(
                                UsernamePasswordAuthenticationToken.unauthenticated(
                                        username,
                                        "NiepoprawneHaslo123!"
                                )
                        )
        );
    }

    @Test
    void shouldRejectUnknownUsername() throws Exception {

        // ACT + ASSERT
        assertThrows(
                AuthenticationException.class,
                () -> authenticationConfiguration
                        .getAuthenticationManager()
                        .authenticate(
                                UsernamePasswordAuthenticationToken.unauthenticated(
                                        "nieistniejacy_uzytkownik",
                                        "JakiesHaslo123!"
                                )
                        )
        );
    }
}
