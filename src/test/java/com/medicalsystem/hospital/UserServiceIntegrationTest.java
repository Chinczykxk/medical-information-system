
package com.medicalsystem.hospital;

import com.medicalsystem.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserServiceIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void shouldCreateUserWithHashedPassword() {

        // ARRANGE
        String username = "test_" +
                UUID.randomUUID().toString().substring(0, 8);

        String password = "TestoweHaslo123!";

        // ACT
        Long userId = userService.createUser(
                username,
                password,
                "Jan",
                "Kowalski"
        );

        // ASSERT
        String savedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?",
                String.class,
                userId
        );

        assertNotNull(userId);
        assertNotNull(savedHash);

        // W bazie nie może być zwykłego hasła
        assertNotEquals(password, savedHash);

        // BCrypt musi rozpoznawać poprawne hasło
        assertTrue(passwordEncoder.matches(password, savedHash));

        // Niepoprawne hasło musi zostać odrzucone
        assertFalse(passwordEncoder.matches("ZleHaslo123!", savedHash));
    }
}
