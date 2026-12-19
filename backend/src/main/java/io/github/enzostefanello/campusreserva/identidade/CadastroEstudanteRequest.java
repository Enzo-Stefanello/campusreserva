package io.github.enzostefanello.campusreserva.identidade;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

public record CadastroEstudanteRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @SenhaCadastroValida @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {

    public CadastroEstudanteRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @JsonAnySetter
    public void rejectUnknownProperty(String name, Object value) {
        // Do not include the property name or value: either could contain credentials.
        throw new IllegalArgumentException("Atributo não permitido no cadastro.");
    }

    @Override
    public String toString() {
        return "CadastroEstudanteRequest[REDACTED]";
    }
}
