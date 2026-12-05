package io.vantiq.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class PasswordPolicy {
    public static final int MIN_BYTES = 12;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {}

    public static void validate(String password, String field) {
        if (password == null) {
            throw passwordException(field);
        }
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < MIN_BYTES || bytes > MAX_BYTES) {
            throw passwordException(field);
        }
    }

    public static void validateLoginPassword(String password) {
        if (password == null) throw passwordException("password");
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < 1 || bytes > MAX_BYTES) throw passwordException("password");
    }

    private static ResponseStatusException passwordException(String field) {
        return new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Use a password between 12 and 72 bytes."
        );
    }
}
