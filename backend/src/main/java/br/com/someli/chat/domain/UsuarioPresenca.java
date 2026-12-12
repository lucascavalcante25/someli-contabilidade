package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "usuario_presenca")
public class UsuarioPresenca {

    @Id
    @Column(name = "usuario_id")
    private Long usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatusPresenca status = StatusPresenca.DISPONIVEL;

    @Column(length = 140)
    private String frase;

    @Column(name = "visto_por_ultimo")
    private Instant vistoPorUltimo;

    @Column(name = "ocultar_visto_por_ultimo", nullable = false)
    private Boolean ocultarVistoPorUltimo = Boolean.FALSE;

    @Column(name = "som_ativo", nullable = false)
    private Boolean somAtivo = Boolean.TRUE;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public UsuarioPresenca() {
    }

    public UsuarioPresenca(Long usuarioId) {
        this.usuarioId = usuarioId;
    }

    @PrePersist
    @PreUpdate
    void carimbar() {
        atualizadoEm = Instant.now();
        if (status == null) status = StatusPresenca.DISPONIVEL;
        if (ocultarVistoPorUltimo == null) ocultarVistoPorUltimo = Boolean.FALSE;
        if (somAtivo == null) somAtivo = Boolean.TRUE;
    }

    public boolean ocultaVisto() {
        return Boolean.TRUE.equals(ocultarVistoPorUltimo);
    }

    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public StatusPresenca getStatus() { return status; }
    public void setStatus(StatusPresenca status) { this.status = status; }
    public String getFrase() { return frase; }
    public void setFrase(String frase) { this.frase = frase; }
    public Instant getVistoPorUltimo() { return vistoPorUltimo; }
    public void setVistoPorUltimo(Instant vistoPorUltimo) { this.vistoPorUltimo = vistoPorUltimo; }
    public Boolean getOcultarVistoPorUltimo() { return ocultarVistoPorUltimo; }
    public void setOcultarVistoPorUltimo(Boolean ocultarVistoPorUltimo) { this.ocultarVistoPorUltimo = ocultarVistoPorUltimo; }
    public Boolean getSomAtivo() { return somAtivo; }
    public void setSomAtivo(Boolean somAtivo) { this.somAtivo = somAtivo; }
    public Instant getAtualizadoEm() { return atualizadoEm; }
    public void setAtualizadoEm(Instant atualizadoEm) { this.atualizadoEm = atualizadoEm; }
}
