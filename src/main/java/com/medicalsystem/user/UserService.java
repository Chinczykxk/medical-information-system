
package com.medicalsystem.user;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Long createUser(
            String username,
            String password,
            String firstName,
            String lastName
    ) {

        if (username == null ||
                !username.matches("[a-zA-Z0-9_]{3,30}")) {
            throw new IllegalArgumentException(
                    "Login musi mieć 3-30 znaków: litery, cyfry lub _"
            );
        }

        if (password == null || password.length() < 12) {
            throw new IllegalArgumentException(
                    "Hasło musi mieć minimum 12 znaków"
            );
        }

        if (firstName == null || firstName.isBlank()
                || lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException(
                    "Imię i nazwisko są wymagane"
            );
        }

        String passwordHash = passwordEncoder.encode(password);

        try {
            return jdbcTemplate.queryForObject(
                    """
                    INSERT INTO users
                    (username, email, password_hash,
                     first_name, last_name)
                    VALUES (?, NULL, ?, ?, ?)
                    RETURNING id
                    """,
                    Long.class,
                    username,
                    passwordHash,
                    firstName.trim(),
                    lastName.trim()
            );
        } catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException(
                    "Login jest już zajęty", exception
            );
        }
    }
}
