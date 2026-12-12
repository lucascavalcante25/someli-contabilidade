package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Entrega e leitura de uma mensagem por um destinatário. */
@Entity
@Table(name = "chat_recibo")
public class ChatRecibo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "mensagem_id", nullable = false)
    private Long mensagemId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "entregue_em")
    private Instant entregueEm;

    @Column(name = "lida_em")
    private Instant lidaEm;

    public ChatRecibo() {
    }

    public ChatRecibo(Long mensagemId, Long usuarioId) {
        this.mensagemId = mensagemId;
        this.usuarioId = usuarioId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMensagemId() { return mensagemId; }
    public void setMensagemId(Long mensagemId) { this.mensagemId = mensagemId; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public Instant getEntregueEm() { return entregueEm; }
    public void setEntregueEm(Instant entregueEm) { this.entregueEm = entregueEm; }
    public Instant getLidaEm() { return lidaEm; }
    public void setLidaEm(Instant lidaEm) { this.lidaEm = lidaEm; }
}
