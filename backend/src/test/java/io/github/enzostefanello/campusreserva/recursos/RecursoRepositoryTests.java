package io.github.enzostefanello.campusreserva.recursos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Import(RecursoRepositoryTests.DatabaseConfiguration.class)
@Transactional
class RecursoRepositoryTests {

    @Autowired private RecursoRepository repository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PostgreSQLContainer postgres;

    @ParameterizedTest
    @EnumSource(TipoRecurso.class)
    void persistsAndReloadsEachResourceType(TipoRecurso tipo) {
        String descricao = tipo == TipoRecurso.LABORATORIO ? "💻".repeat(1000) : null;
        String nome = "â".repeat(149) + "室";
        String codigo = "CAM-" + "1".repeat(46);
        var recurso = repository.saveAndFlush(new Recurso("\t cam-" + "1".repeat(46) + "  ", nome, descricao, tipo));
        assertThat(recurso.getId()).isPositive();
        entityManager.clear();

        var stored = repository.findById(recurso.getId()).orElseThrow();
        assertThat(stored.getCodigo()).isEqualTo(codigo);
        assertThat(stored.getNome()).isEqualTo(nome);
        assertThat(stored.getDescricao()).isEqualTo(descricao);
        assertThat(stored.getTipo()).isEqualTo(tipo);
        assertThat(stored.isAtivo()).isTrue();
        assertThat(jdbc.queryForObject("SELECT tipo FROM resources WHERE id = ?", String.class, stored.getId()))
                .isEqualTo(tipo.name());
    }

    @Test
    void identicalEquipmentModelsHaveIndependentIdentities() {
        var first = repository.saveAndFlush(new Recurso("CAM-01", "Câmera X", "Mesmo modelo", TipoRecurso.EQUIPAMENTO));
        var second = repository.saveAndFlush(new Recurso("CAM-02", "Câmera X", "Mesmo modelo", TipoRecurso.EQUIPAMENTO));
        entityManager.clear();

        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(repository.findAllById(java.util.List.of(first.getId(), second.getId())))
                .extracting(Recurso::getCodigo).containsExactlyInAnyOrder("CAM-01", "CAM-02");
    }

    @Test
    void rejectsDuplicateNormalizedCodeEvenAcrossTypes() {
        repository.saveAndFlush(new Recurso(" LAB-01 ", "Laboratório", null, TipoRecurso.LABORATORIO));
        assertThatThrownBy(() -> repository.saveAndFlush(
                new Recurso("lab-01", "Equipamento", null, TipoRecurso.EQUIPAMENTO)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_resources_codigo");
    }

    @ParameterizedTest
    @MethodSource("invalidDomainFields")
    void constructorRejectsInvalidFields(String codigo, String nome, String descricao, TipoRecurso tipo,
            Class<? extends RuntimeException> failure) {
        assertThatThrownBy(() -> new Recurso(codigo, nome, descricao, tipo)).isInstanceOf(failure);
    }

    static Stream<Arguments> invalidDomainFields() {
        var tipo = TipoRecurso.LABORATORIO;
        return Stream.of(
                Arguments.of(null, "Nome", null, tipo, NullPointerException.class),
                Arguments.of(" \t ", "Nome", null, tipo, IllegalArgumentException.class),
                Arguments.of("A".repeat(51), "Nome", null, tipo, IllegalArgumentException.class),
                Arguments.of("CÂM-01", "Nome", null, tipo, IllegalArgumentException.class),
                Arguments.of("ß-01", "Nome", null, tipo, IllegalArgumentException.class),
                Arguments.of("LAB 01", "Nome", null, tipo, IllegalArgumentException.class),
                Arguments.of("LAB_01", "Nome", null, tipo, IllegalArgumentException.class),
                Arguments.of("LAB-01", null, null, tipo, NullPointerException.class),
                Arguments.of("LAB-01", "\t ", null, tipo, IllegalArgumentException.class),
                Arguments.of("LAB-01", "", null, tipo, IllegalArgumentException.class),
                Arguments.of("LAB-01", "N".repeat(151), null, tipo, IllegalArgumentException.class),
                Arguments.of("LAB-01", "Nome", "D".repeat(1001), tipo, IllegalArgumentException.class),
                Arguments.of("LAB-01", "Nome", null, null, NullPointerException.class));
    }

    @ParameterizedTest
    @MethodSource("invalidDatabaseFields")
    void postgresRejectsInvalidFields(String codigo, String nome, String descricao, String tipo, Boolean ativo,
            String sqlState) {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO resources (codigo, nome, descricao, tipo, ativo) VALUES (?, ?, ?, ?, ?)",
                codigo, nome, descricao, tipo, ativo))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasRootCauseInstanceOf(java.sql.SQLException.class)
                .rootCause().isInstanceOfSatisfying(java.sql.SQLException.class,
                        exception -> assertThat(exception.getSQLState()).isEqualTo(sqlState));
    }

    static Stream<Arguments> invalidDatabaseFields() {
        return Stream.of(
                Arguments.of(null, "Nome", null, "LABORATORIO", true, "23502"),
                Arguments.of("LAB-01", null, null, "LABORATORIO", true, "23502"),
                Arguments.of("LAB-01", "Nome", null, null, true, "23502"),
                Arguments.of("LAB-01", "Nome", null, "LABORATORIO", null, "23502"),
                Arguments.of("", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of("lab-01", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of("CÂM-01", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of("LAB 01", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of("LAB_01", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of(" LAB-01 ", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of("LAB-01\t", "Nome", null, "LABORATORIO", true, "23514"),
                Arguments.of("LAB-01", "\t ", null, "LABORATORIO", true, "23514"),
                Arguments.of("LAB-01", "", null, "LABORATORIO", true, "23514"),
                Arguments.of("LAB-01", "Nome", null, "INVALIDO", true, "23514"),
                Arguments.of("A".repeat(51), "Nome", null, "LABORATORIO", true, "22001"),
                Arguments.of("LAB-01", "N".repeat(151), null, "LABORATORIO", true, "22001"),
                Arguments.of("LAB-01", "Nome", "D".repeat(1001), "LABORATORIO", true, "22001"));
    }

    @Test
    void databaseDefaultsToActiveAndJpaReadsInactiveRows() {
        Long id = jdbc.queryForObject(
                "INSERT INTO resources (codigo, nome, tipo) VALUES (?, ?, ?) RETURNING id",
                Long.class, "LAB-01", "Laboratório", "LABORATORIO");
        assertThat(jdbc.queryForObject("SELECT ativo FROM resources WHERE id = ?", Boolean.class, id)).isTrue();

        jdbc.update("UPDATE resources SET ativo = false WHERE id = ?", id);
        assertThat(repository.findById(id).orElseThrow().isAtivo()).isFalse();
    }

    @Test
    void jpaUpdatesDoNotOverwriteResourceIdentity() {
        var recurso = repository.saveAndFlush(new Recurso("LAB-01", "Laboratório", null, TipoRecurso.LABORATORIO));
        // Simulate an attempted update without adding domain setters.
        ReflectionTestUtils.setField(recurso, "codigo", "LAB-02");
        ReflectionTestUtils.setField(recurso, "tipo", TipoRecurso.EQUIPAMENTO);
        ReflectionTestUtils.setField(recurso, "ativo", false);
        repository.flush();
        entityManager.clear();

        var stored = repository.findById(recurso.getId()).orElseThrow();
        assertThat(stored.getCodigo()).isEqualTo("LAB-01");
        assertThat(stored.getTipo()).isEqualTo(TipoRecurso.LABORATORIO);
        assertThat(stored.isAtivo()).isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void upgradesPopulatedV1SchemaWithoutChangingExistingUser() {
        // Separate schema in the temporary container; the application's schema stays untouched.
        var config = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("resource_upgrade");
        var v1 = config.target("1").load();
        v1.migrate();
        assertThat(v1.info().applied()).filteredOn(migration -> migration.getVersion() != null)
                .extracting(migration -> migration.getVersion().toString()).containsExactly("1");
        Long id = jdbc.queryForObject("""
                INSERT INTO resource_upgrade.users (email, password_hash, perfil)
                VALUES (?, ?, ?) RETURNING id
                """, Long.class, "upgrade@example.test", "opaque-test-value", "ESTUDANTE");
        var original = jdbc.queryForMap("SELECT * FROM resource_upgrade.users WHERE id = ?", id);

        var latest = config.target("2").load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);
        assertThat(latest.info().applied()).filteredOn(migration -> migration.getVersion() != null)
                .extracting(migration -> migration.getVersion().toString())
                .containsExactly("1", "2");
        assertThat(latest.info().pending()).isEmpty();
        assertThat(latest.validateWithResult().validationSuccessful).isTrue();
        assertThat(jdbc.queryForMap("SELECT * FROM resource_upgrade.users WHERE id = ?", id)).isEqualTo(original);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM resource_upgrade.resources", Long.class)).isZero();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18.6");
        }
    }
}
