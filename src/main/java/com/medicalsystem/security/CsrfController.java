
package com.medicalsystem.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class CsrfController {

    /**
     * Udostępnia token CSRF zalogowanemu użytkownikowi.
     * Token jest wymagany przy operacjach zmieniających
     * stan aplikacji, np. POST, PUT, PATCH i DELETE.
     * Pozwala chronić sesję użytkownika przed atakami CSRF,
     * w których obca strona próbuje wykonać operację
     * z wykorzystaniem jego zalogowanej przeglądarki.
     */
    @GetMapping("/csrf")
    public Map<String, String> getCsrfToken(
            HttpServletRequest request
    ) {
        // Spring Security udostępnia token jako atrybut żądania.
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(
                CsrfToken.class.getName()
        );

        // Odczyt tokenu umożliwia klientowi wysłanie go
        // w nagłówku kolejnego żądania zmieniającego dane.
        return Map.of(
                "token", csrfToken.getToken()
        );
    }
}
