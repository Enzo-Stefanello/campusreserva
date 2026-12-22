
package io.github.enzostefanello.campusreserva.identidade;

import java.util.Locale;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Perfil perfil;

    protected Usuario() {
    }

    public Usuario(String email, String passwordHash, Perfil perfil) {
        String normalizedEmail = Objects.requireNonNull(email, "email obrigatório")
                .trim().toLowerCase(Locale.ROOT);

        if (normalizedEmail.isBlank() || normalizedEmail.length() > 254) {
            throw new IllegalArgumentException(
                    "email deve conter entre 1 e 254 caracteres");
        }

        Objects.requireNonNull(passwordHash, "hash obrigatório");

        if (passwordHash.isBlank() || passwordHash.length() > 255) {
            throw new IllegalArgumentException(
                    "hash deve conter entre 1 e 255 caracteres");
        }

        this.email = normalizedEmail;
        this.passwordHash = passwordHash;
        this.perfil = Objects.requireNonNull(perfil, "perfil obrigatório");
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Perfil getPerfil() {
        return perfil;
    }

    public void alterarPerfil(Perfil novoPerfil) {
        this.perfil = Objects.requireNonNull(novoPerfil, "novo perfil obrigatório");
    }
}
