package com.medicalsystem.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Szyfrowanie dokumentów przechowywanych na prywatnym dysku serwera.
 */
@Service
public class DocumentEncryptionService {

    private static final byte[] MAGIC = {'M', 'D', 'F', '1'};
    private static final int NONCE_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int MIN_ENCRYPTED_LENGTH =
            4 + NONCE_LENGTH + 16;

    private final SecretKeySpec key;
    private final SecureRandom secureRandom = new SecureRandom();

    // Pobranie klucza ze zmiennej środowiskowej
    public DocumentEncryptionService(
            @Value("${MEDIFLOW_DOCUMENTS_KEY:}") String base64Key
    ) {

        byte[] keyBytes;

        try {
            keyBytes = Base64.getDecoder().decode(base64Key);

        } catch (IllegalArgumentException error) {
            throw new IllegalStateException(
                    "Nieprawidłowy klucz szyfrowania dokumentów",
                    error
            );
        }

        // AES-256 wymaga klucza o długości 32 bajtów
        if (keyBytes.length != 32) {
            throw new IllegalStateException(
                    "MEDIFLOW_DOCUMENTS_KEY musi zawierać 32 losowe bajty zakodowane w Base64"
            );
        }

        this.key = new SecretKeySpec(keyBytes, "AES");

        // Wyczyszczenie pomocniczej tablicy z kluczem
        Arrays.fill(keyBytes, (byte) 0);
    }

    /**
     * Szyfrowanie dokumentu algorytmem AES-256-GCM.
     *
     * Format:
     * MDF1 (4 bajty) + nonce (12 bajtów) + szyfrogram z tagiem GCM.
     */
    public byte[] encrypt(byte[] plaintext, String storageKey) {

        if (plaintext == null
                || storageKey == null
                || storageKey.isBlank()) {

            throw new IllegalArgumentException(
                    "Brak danych lub klucza magazynowego"
            );
        }

        // Losowy nonce dla każdego szyfrowania
        byte[] nonce = new byte[NONCE_LENGTH];
        secureRandom.nextBytes(nonce);

        try {

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    key,
                    new GCMParameterSpec(TAG_BITS, nonce)
            );

            // Powiązanie szyfrogramu z nazwą pliku
            cipher.updateAAD(
                    storageKey.getBytes(StandardCharsets.UTF_8)
            );

            byte[] ciphertext = cipher.doFinal(plaintext);

            // Połączenie nagłówka, nonce i zaszyfrowanej zawartości
            return ByteBuffer.allocate(
                            MAGIC.length + nonce.length + ciphertext.length
                    )
                    .put(MAGIC)
                    .put(nonce)
                    .put(ciphertext)
                    .array();

        } catch (GeneralSecurityException error) {

            throw new IllegalStateException(
                    "Nie udało się zaszyfrować dokumentu",
                    error
            );
        }
    }

    /**
     * Odszyfrowanie dokumentu i weryfikacja integralności.
     */
    public byte[] decrypt(byte[] encrypted, String storageKey) {

        // Sprawdzenie formatu zaszyfrowanego dokumentu
        if (encrypted == null
                || encrypted.length < MIN_ENCRYPTED_LENGTH
                || !Arrays.equals(
                Arrays.copyOfRange(encrypted, 0, MAGIC.length),
                MAGIC
        )
                || storageKey == null
                || storageKey.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Nieprawidłowy format zaszyfrowanego dokumentu"
            );
        }

        // Odczyt nonce
        byte[] nonce = Arrays.copyOfRange(
                encrypted,
                MAGIC.length,
                MAGIC.length + NONCE_LENGTH
        );

        // Odczyt szyfrogramu razem z tagiem
        byte[] ciphertext = Arrays.copyOfRange(
                encrypted,
                MAGIC.length + NONCE_LENGTH,
                encrypted.length
        );

        try {

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

            cipher.init(
                    Cipher.DECRYPT_MODE,
                    key,
                    new GCMParameterSpec(TAG_BITS, nonce)
            );

            // Weryfikacja powiązania z nazwą pliku
            cipher.updateAAD(
                    storageKey.getBytes(StandardCharsets.UTF_8)
            );

            // Odszyfrowanie oraz sprawdzenie tagu GCM
            return cipher.doFinal(ciphertext);

        } catch (GeneralSecurityException error) {

            // Nie ujawniamy szczegółów dotyczących klucza
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Weryfikacja integralności dokumentu nie powiodła się",
                    error
            );
        }
    }
}