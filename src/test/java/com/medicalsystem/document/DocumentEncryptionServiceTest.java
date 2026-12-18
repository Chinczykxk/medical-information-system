package com.medicalsystem.document;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class DocumentEncryptionServiceTest {

    private static final String FILE_KEY = "550e8400-e29b-41d4-a716-446655440000.enc";

    private String newKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void szyfrowanieIOdszyfrowanieZwracaOryginalnyPlik() {
        DocumentEncryptionService service = new DocumentEncryptionService(newKey());
        byte[] original = "%PDF-1.7\nTestowy dokument".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = service.encrypt(original, FILE_KEY);

        assertFalse(Arrays.equals(original, encrypted));
        assertArrayEquals(original, service.decrypt(encrypted, FILE_KEY));
    }

    @Test
    void dwaSzyfrowaniaTychSamychDanychDajaInnyWynik() {
        DocumentEncryptionService service = new DocumentEncryptionService(newKey());
        byte[] original = "ten sam dokument".getBytes(StandardCharsets.UTF_8);

        assertFalse(Arrays.equals(
                service.encrypt(original, FILE_KEY),
                service.encrypt(original, FILE_KEY)
        ));
    }
    @Test
    void zmianaSzyfrogramuJestWykrywana() {
        DocumentEncryptionService service = new DocumentEncryptionService(newKey());
        byte[] encrypted = service.encrypt("dane".getBytes(StandardCharsets.UTF_8), FILE_KEY);
        encrypted[encrypted.length - 1] ^= 1;

        assertThrows(ResponseStatusException.class,
                () -> service.decrypt(encrypted, FILE_KEY));
    }

    @Test
    void niepoprawnyKluczLubNazwaNieOdszyfrujaDokumentu() {
        DocumentEncryptionService service = new DocumentEncryptionService(newKey());
        DocumentEncryptionService other = new DocumentEncryptionService(newKey());
        byte[] encrypted = service.encrypt("dane".getBytes(StandardCharsets.UTF_8), FILE_KEY);

        assertThrows(ResponseStatusException.class,
                () -> other.decrypt(encrypted, FILE_KEY));
        assertThrows(ResponseStatusException.class,
                () -> service.decrypt(encrypted, "inny-plik.enc"));
    }

    @Test
    void brakKluczaUniemozliwiaUruchomienieSzyfrowania() {
        assertThrows(IllegalStateException.class, () -> new DocumentEncryptionService(""));
    }
}
