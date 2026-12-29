package io.github.enzostefanello.campusreserva.recursos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "resources")
public class Recurso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50, updatable = false)
    private String codigo;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 1000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TipoRecurso tipo;

    @Column(nullable = false)
    private boolean ativo = true;

    protected Recurso() {
    }

    public Recurso(String codigo, String nome, String descricao, TipoRecurso tipo) {
        String codigoSemBordas = Objects.requireNonNull(codigo, "Código obrigatório").trim();
        // Reject non-ASCII input before uppercase can convert it to ASCII (e.g. ß -> SS).
        String codigoNormalizado = codigoSemBordas.toUpperCase(Locale.ROOT);
        if (!codigoSemBordas.matches("[A-Za-z0-9-]+") || !codigoNormalizado.matches("[A-Z0-9-]{1,50}")) {
            throw new IllegalArgumentException("Código deve conter de 1 a 50 letras ASCII, dígitos ou hífens");
        }
        this.codigo = codigoNormalizado;
        this.nome = validarNome(nome);
        if (descricao != null && descricao.codePointCount(0, descricao.length()) > 1000) {
            throw new IllegalArgumentException("Descrição deve conter no máximo 1000 caracteres");
        }
        this.descricao = descricao;
        this.tipo = Objects.requireNonNull(tipo, "Tipo obrigatório");
    }

    private static String validarNome(String nome) {
        Objects.requireNonNull(nome, "Nome obrigatório");
        // Java's default \s and PostgreSQL's [:space:] under C both use ASCII whitespace.
        if (nome.matches("\\s*") || nome.codePointCount(0, nome.length()) > 150) {
            throw new IllegalArgumentException("Nome deve conter texto e no máximo 150 caracteres");
        }
        return nome;
    }

    public Long getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public TipoRecurso getTipo() {
        return tipo;
    }

    public boolean isAtivo() {
        return ativo;
    }
}
