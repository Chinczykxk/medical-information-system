package com.medicalsystem.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class DocumentStorageService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    // Nowe dokumenty mają rozszerzenie .enc.
    // Starsze dokumenty zachowują dotychczasowe rozszerzenia.
    private static final Pattern STORAGE_KEY = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(enc|pdf|jpg|png)"
    );

    private final Path storageDirectory;
    private final DocumentEncryptionService encryptionService;

    // Pobranie lokalizacji prywatnego katalogu dokumentów
    // oraz usługi odpowiedzialnej za szyfrowanie.
    public DocumentStorageService(
            @Value("${mediflow.documents.storage-path}") String storagePath,
            DocumentEncryptionService encryptionService
    ) {

        this.storageDirectory = Path.of(storagePath)
                .toAbsolutePath()
                .normalize();

        this.encryptionService = encryptionService;
    }

    // Metadane pliku potrzebne do zapisu w PostgreSQL
    public record StoredFile(
            String storageKey,
            String originalFilename,
            String contentType,
            long fileSizeBytes
    ) {}

    // Zapisanie zweryfikowanego i zaszyfrowanego dokumentu
    public StoredFile save(MultipartFile file) {

        if (file == null
                || file.isEmpty()
                || file.getSize() > MAX_FILE_SIZE) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Plik musi mieć rozmiar od 1 bajta do 10 MB"
            );
        }

        String originalFilename = sanitizeFilename(
                file.getOriginalFilename()
        );

        String extension = extensionOf(originalFilename);
        String contentType = contentTypeOf(extension);

        // Losowa nazwa pliku z rozszerzeniem .enc
        String storageKey = UUID.randomUUID() + ".enc";

        Path target = resolveStorageKey(storageKey);

        try {

            Files.createDirectories(storageDirectory);

            // Sprawdzenie dowiązania symbolicznego katalogu
            if (Files.isSymbolicLink(storageDirectory)) {
                throw new IOException(
                        "Katalog dokumentów jest dowiązaniem symbolicznym"
                );
            }

            byte[] plaintext;

            try (InputStream input = file.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {

                byte[] buffer = new byte[8192];

                long total = 0;
                int count;

                // Odczyt pliku z kontrolą rozmiaru
                while ((count = input.read(buffer)) != -1) {

                    total += count;

                    if (total > MAX_FILE_SIZE) {
                        throw new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Plik przekracza limit 10 MB"
                        );
                    }

                    output.write(buffer, 0, count);
                }

                plaintext = output.toByteArray();
            }

            // Sprawdzenie rzeczywistej sygnatury dokumentu
            byte[] header = Arrays.copyOfRange(
                    plaintext,
                    0,
                    Math.min(8, plaintext.length)
            );

            if (!hasValidSignature(extension, header)) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Zawartość pliku nie odpowiada jego formatowi"
                );
            }

            // Szyfrowanie AES-256-GCM przed zapisem na dysku
            byte[] encrypted;

            try {
                encrypted = encryptionService.encrypt(
                        plaintext,
                        storageKey
                );
            } finally {

                // Czyszczenie pomocniczej tablicy z dokumentem
                Arrays.fill(plaintext, (byte) 0);
            }

            try {

                // Na dysk zapisujemy WYŁĄCZNIE zaszyfrowane dane
                Files.write(
                        target,
                        encrypted,
                        StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE
                );

            } catch (IOException | RuntimeException error) {

                Files.deleteIfExists(target);
                throw error;

            } finally {

                // Czyszczenie pomocniczej tablicy szyfrogramu
                Arrays.fill(encrypted, (byte) 0);
            }

            return new StoredFile(
                    storageKey,
                    originalFilename,
                    contentType,
                    Files.size(target)
            );

        } catch (ResponseStatusException error) {

            throw error;

        } catch (IOException error) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Nie udało się zapisać dokumentu",
                    error
            );
        }
    }

    // Odczyt dokumentu po sprawdzeniu uprawnień użytkownika
    public byte[] read(String storageKey) {

        Path path = resolveStorageKey(storageKey);

        try {

            if (!Files.isRegularFile(path)
                    || Files.isSymbolicLink(path)) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Nie znaleziono pliku dokumentu"
                );
            }

            byte[] content = Files.readAllBytes(path);

            // Nowe dokumenty odszyfrowujemy przed zwróceniem
            if (storageKey.endsWith(".enc")) {

                try {
                    return encryptionService.decrypt(
                            content,
                            storageKey
                    );

                } finally {
                    Arrays.fill(content, (byte) 0);
                }
            }

            // Zgodność ze starszymi dokumentami.
            // Starsze pliki nie zostały jeszcze zaszyfrowane.
            return content;

        } catch (ResponseStatusException error) {

            throw error;

        } catch (IOException error) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Nie udało się odczytać dokumentu",
                    error
            );
        }
    }

    // Usunięcie pliku osieroconego po nieudanym zapisie metadanych
    public void deleteOrphan(String storageKey) {

        try {

            Files.deleteIfExists(
                    resolveStorageKey(storageKey)
            );

        } catch (IOException error) {

            throw new IllegalStateException(
                    "Nie udało się posprzątać pliku",
                    error
            );
        }
    }

    // Ochrona przed przekazaniem ścieżki zamiast klucza pliku
    private Path resolveStorageKey(String storageKey) {

        if (storageKey == null
                || !STORAGE_KEY.matcher(storageKey).matches()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy klucz pliku"
            );
        }

        Path path = storageDirectory
                .resolve(storageKey)
                .normalize();

        if (!path.getParent().equals(storageDirectory)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowa ścieżka pliku"
            );
        }

        return path;
    }

    // Usunięcie ścieżki i znaków sterujących z nazwy pliku
    private String sanitizeFilename(String name) {

        if (name == null || name.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Brak nazwy pliku"
            );
        }

        String filename = name.replace('\\', '/');

        filename = filename.substring(
                filename.lastIndexOf('/') + 1
        ).replaceAll("[\\p{Cntrl}]", "_").trim();

        if (filename.isEmpty() || filename.length() > 255) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowa nazwa pliku"
            );
        }

        return filename;
    }

    // Ustalenie dozwolonego rozszerzenia
    private String extensionOf(String filename) {

        int dot = filename.lastIndexOf('.');

        String extension = dot >= 0
                ? filename.substring(dot + 1).toLowerCase(Locale.ROOT)
                : "";

        if (extension.equals("jpeg")) {
            return "jpg";
        }

        if (!extension.equals("pdf")
                && !extension.equals("jpg")
                && !extension.equals("png")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Dozwolone są PDF, JPG i PNG"
            );
        }

        return extension;
    }

    // Ustalenie typu MIME pliku
    private String contentTypeOf(String extension) {

        return switch (extension) {

            case "pdf" -> "application/pdf";

            case "jpg" -> "image/jpeg";

            case "png" -> "image/png";

            default -> throw new IllegalArgumentException(
                    "Nieznany format"
            );
        };
    }

    // Sprawdzenie podpisu pliku
    private boolean hasValidSignature(String extension, byte[] header) {

        return switch (extension) {

            case "pdf" -> header.length >= 5
                    && header[0] == '%'
                    && header[1] == 'P'
                    && header[2] == 'D'
                    && header[3] == 'F'
                    && header[4] == '-';

            case "jpg" -> header.length >= 3
                    && (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8
                    && (header[2] & 0xFF) == 0xFF;

            case "png" -> header.length >= 8
                    && (header[0] & 0xFF) == 0x89
                    && header[1] == 'P'
                    && header[2] == 'N'
                    && header[3] == 'G'
                    && (header[4] & 0xFF) == 0x0D
                    && (header[5] & 0xFF) == 0x0A
                    && (header[6] & 0xFF) == 0x1A
                    && (header[7] & 0xFF) == 0x0A;

            default -> false;
        };
    }
}