package io.github.enzostefanello.campusreserva.identidade;

import jakarta.validation.constraints.NotNull;

public record AlteracaoPerfilRequest(
        @NotNull Perfil perfil
) {
}
