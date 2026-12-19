package io.github.enzostefanello.campusreserva.identidade;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Preserves BCrypt's UTF-8 byte limit without silently truncating passwords. */
final class Utf8BCryptPasswordEncoder implements PasswordEncoder {

    private final PasswordEncoder delegate = new DelegatingPasswordEncoder(
            "bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));

    @Override
    public String encode(CharSequence rawPassword) {
        if (!withinByteLimit(rawPassword)) {
            throw new IllegalArgumentException("Password must contain at most 72 UTF-8 bytes");
        }
        return delegate.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (!withinByteLimit(rawPassword)) {
            return false;
        }
        try {
            return delegate.matches(rawPassword, encodedPassword);
        }
        catch (IllegalArgumentException exception) {
            // Unsupported or malformed stored hashes must not authenticate or leak details.
            return false;
        }
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return delegate.upgradeEncoding(encodedPassword);
    }

    private boolean withinByteLimit(CharSequence password) {
        return password != null && password.toString().getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
