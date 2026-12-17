package io.github.enzostefanello.campusreserva.identidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Import(UsuarioRepositoryTests.DatabaseConfiguration.class)
@Transactional
class UsuarioRepositoryTests {
    @Autowired private UsuarioRepository repository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    @ParameterizedTest
    @EnumSource(Perfil.class)
    void persistsAndReadsNormalizedUserWithUnchangedHash(Perfil perfil) {
        // Opaque test value: persistence does not generate or validate cryptographic hashes.
        String hash = "h".repeat(255);
        Usuario usuario = repository.saveAndFlush(new Usuario("  ALUNO@EXAMPLE.COM  ", hash, perfil));
        Long id = usuario.getId();
        assertThat(id).isPositive();
        entityManager.clear();
        Usuario loaded = repository.findByEmail("aluno@example.com").orElseThrow();
        assertThat(loaded.getId()).isEqualTo(id);
        assertThat(loaded.getEmail()).isEqualTo("aluno@example.com");
        assertThat(loaded.getPasswordHash()).isEqualTo(hash);
        assertThat(loaded.getPerfil()).isEqualTo(perfil);
        assertThat(repository.findByEmail("missing@example.com")).isEmpty();
    }

    @Test
    void rejectsDuplicateNormalizedEmail() {
        repository.saveAndFlush(new Usuario(" ALUNO@example.com ", "opaque-test-hash", Perfil.ESTUDANTE));
        assertThatThrownBy(() -> repository.saveAndFlush(
                new Usuario("aluno@EXAMPLE.COM", "another-test-hash", Perfil.PROFESSOR)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @CsvSource(value = {
        "NULL,hash,ESTUDANTE", "user@example.com,NULL,ESTUDANTE",
        "user@example.com,hash,NULL", "'',hash,ESTUDANTE",
        "'   ',hash,ESTUDANTE", "USER@example.com,hash,ESTUDANTE",
        "' user@example.com ',hash,ESTUDANTE", "user@example.com,'',ESTUDANTE",
        "user@example.com,'   ',ESTUDANTE", "user@example.com,hash,INVALIDO"
    }, nullValues = "NULL")
    void databaseRejectsInvalidFields(String email, String hash, String perfil) {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users (email, password_hash, perfil) VALUES (?, ?, ?)", email, hash, perfil))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsHashLongerThan255Characters() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users (email, password_hash, perfil) VALUES (?, ?, ?)",
                "user@example.com", "h".repeat(256), "ESTUDANTE"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() { return new PostgreSQLContainer("postgres:18.6"); }
    }
}
