package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Mensagem que a pessoa marcou com estrela. Só ela vê. */
@Entity
@Table(name = "chat_favorita")
public class ChatFavorita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "mensagem_id", nullable = false)
    private Long mensagemId;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    public ChatFavorita() {
    }

    public ChatFavorita(Long usuarioId, Long mensagemId, Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.mensagemId = mensagemId;
        this.criadoEm = criadoEm;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUsuarioId() { return usuarioId; }
    public Long getMensagemId() { return mensagemId; }
    public Instant getCriadoEm() { return criadoEm; }
}
