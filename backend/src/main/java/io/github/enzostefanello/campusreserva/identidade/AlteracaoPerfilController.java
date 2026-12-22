
package io.github.enzostefanello.campusreserva.identidade;

import java.security.Principal;
import java.util.NoSuchElementException;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AlteracaoPerfilController {

    private final AlteracaoPerfilService alteracaoPerfilService;

    public AlteracaoPerfilController(
            AlteracaoPerfilService alteracaoPerfilService) {
        this.alteracaoPerfilService = alteracaoPerfilService;
    }

    @PatchMapping("/{id}/role")
    public ResponseEntity<Void> alterarPerfil(
            @PathVariable Long id,
            @Valid @RequestBody AlteracaoPerfilRequest request,
            Principal principal) {

        alteracaoPerfilService.alterarPerfil(
                id,
                request.perfil(),
                principal.getName()
        );

        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ProblemDetail usuarioNaoEncontrado() {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                "Usuário não encontrado."
        );
    }
}
