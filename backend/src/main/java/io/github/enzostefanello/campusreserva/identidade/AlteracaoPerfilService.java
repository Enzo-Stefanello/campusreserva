
package io.github.enzostefanello.campusreserva.identidade;

import java.util.NoSuchElementException;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlteracaoPerfilService {

    private final UsuarioRepository usuarios;
    private final JdbcTemplate jdbc;

    public AlteracaoPerfilService(
            UsuarioRepository usuarios,
            JdbcTemplate jdbc) {

        this.usuarios = usuarios;
        this.jdbc = jdbc;
    }

    @Transactional
    public void alterarPerfil(
            Long usuarioId,
            Perfil novoPerfil,
            String emailAdministrador) {

        Objects.requireNonNull(usuarioId, "ID obrigatório");
        Objects.requireNonNull(novoPerfil, "Perfil obrigatório");

        // Coordena alterações de perfil e provisionamento.
        jdbc.execute(
                "SELECT pg_advisory_xact_lock(?)",
                (PreparedStatementCallback<Void>) statement -> {
                    statement.setLong(
                            1,
                            ProvisionamentoAdminService.LOCK_KEY);
                    statement.execute();
                    return null;
                });

        // Confirma a autorização no banco, não apenas na sessão.
        Usuario administrador = usuarios
                .findByEmail(emailAdministrador)
                .orElseThrow(() ->
                        new AccessDeniedException(
                                "Operação não autorizada"));

        if (administrador.getPerfil() != Perfil.ADMINISTRADOR) {
            throw new AccessDeniedException(
                    "Operação não autorizada");
        }

        // Busca o usuário com bloqueio de escrita.
        Usuario usuario = usuarios
                .findByIdForUpdate(usuarioId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Usuário não encontrado"));

        // Impede que o administrador remova o próprio acesso.
        if (administrador.getId().equals(usuario.getId())
                && novoPerfil != Perfil.ADMINISTRADOR) {

            throw new AccessDeniedException(
                    "Não é permitido remover o próprio perfil administrativo");
        }

        usuario.alterarPerfil(novoPerfil);
    }
}
