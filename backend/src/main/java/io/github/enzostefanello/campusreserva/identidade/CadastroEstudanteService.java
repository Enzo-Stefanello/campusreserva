package io.github.enzostefanello.campusreserva.identidade;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CadastroEstudanteService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;

    public CadastroEstudanteService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void cadastrar(CadastroEstudanteRequest request) {
        var usuario = new Usuario(request.email(), passwordEncoder.encode(request.password()), Perfil.ESTUDANTE);
        try {
            // Flush inside the transaction so concurrent UNIQUE violations are translated here.
            usuarios.saveAndFlush(usuario);
        }
        catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uk_users_email".equals(violation.getConstraintName())) {
                    throw new EmailJaCadastradoException();
                }
            }
            throw exception;
        }
    }
}
