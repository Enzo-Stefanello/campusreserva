package io.github.enzostefanello.campusreserva.identidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class Utf8BCryptPasswordEncoderTests {

    private final Utf8BCryptPasswordEncoder encoder = new Utf8BCryptPasswordEncoder();

    @Test
    void usesBcryptIdentifierCost12AndRandomSalt() {
        String password = UUID.randomUUID().toString();
        String first = encoder.encode(password);
        String second = encoder.encode(password);
        assertThat(first).startsWith("{bcrypt}$2a$12$");
        assertThat(second).isNotEqualTo(first);
        assertThat(encoder.matches(password, first)).isTrue();
        assertThat(encoder.matches(UUID.randomUUID().toString(), first)).isFalse();
    }

    @Test
    void enforcesUtf8ByteLimitWithoutTruncation() {
        String boundary = "é".repeat(18) + UUID.randomUUID();
        String hash = encoder.encode(boundary);
        assertThat(encoder.matches(boundary, hash)).isTrue();
        assertThat(encoder.matches(boundary + "a", hash)).isFalse();
        assertThatIllegalArgumentException().isThrownBy(() -> encoder.encode(boundary + "a"));
        assertThatIllegalArgumentException().isThrownBy(() -> encoder.encode(UUID.randomUUID().toString().repeat(3)));
    }

    @Test
    void unsupportedAndMalformedHashesDoNotAuthenticate() {
        String password = UUID.randomUUID().toString();
        assertThat(encoder.matches(password, password)).isFalse();
        assertThat(encoder.matches(password, "{noop}" + password)).isFalse();
        assertThat(encoder.matches(password, "{bcrypt}" + password)).isFalse();
        assertThat(encoder.matches(password, null)).isFalse();
    }
}
