package io.github.enzostefanello.campusreserva.identidade;

import jakarta.validation.Validator;
import java.nio.CharBuffer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProvisionamentoAdminService {

    // Stable application-specific key shared by every run against the same database.
    private static final long LOCK_KEY = 0x43414D505553000DL;

    private final UsuarioRepository usuarios;
    private final JdbcTemplate jdbc;
    private final Validator validator;
    private final PasswordEncoder encoder;

    public ProvisionamentoAdminService(UsuarioRepository usuarios, JdbcTemplate jdbc,
            Validator validator, PasswordEncoder encoder) {
        this.usuarios = usuarios;
        this.jdbc = jdbc;
        this.validator = validator;
        this.encoder = encoder;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void provisionar(String email, char[] password) {
        String normalizedEmail = validar(email, password);
        String hash = encoder.encode(CharBuffer.wrap(password));

        jdbc.execute("SELECT pg_advisory_xact_lock(?)", (PreparedStatementCallback<Void>) statement -> {
            statement.setLong(1, LOCK_KEY);
            statement.execute();
            return null;
        });
        if (usuarios.existsByPerfil(Perfil.ADMINISTRADOR)) {
            throw new Recusa("Já existe um administrador.");
        }
        if (usuarios.findByEmail(normalizedEmail).isPresent()) {
            throw new Recusa("E-mail já cadastrado. A conta existente não foi alterada.");
        }
        usuarios.saveAndFlush(new Usuario(normalizedEmail, hash, Perfil.ADMINISTRADOR));
    }

    private String validar(String email, char[] password) {
        // Reuse the public signup's validation rules, not its persistence flow.
        var entrada = new CadastroEstudanteRequest(email, password == null ? null : new String(password));
        if (!validator.validate(entrada).isEmpty()) {
            throw new Recusa("E-mail ou senha não atende à política de validação.");
        }
        return entrada.email();
    }

    static final class Recusa extends RuntimeException {
        private Recusa(String message) {
            super(message);
        }
    }
}
