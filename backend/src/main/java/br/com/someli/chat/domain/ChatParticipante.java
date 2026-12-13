package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "chat_participante")
public class ChatParticipante {

    public static final String DONO = "DONO";
    public static final String MEMBRO = "MEMBRO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversa_id", nullable = false)
    private Long conversaId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 10)
    private String papel = MEMBRO;

    @Column(name = "silenciado_ate")
    private Instant silenciadoAte;

    @Column(name = "ultima_leitura_mensagem_id")
    private Long ultimaLeituraMensagemId;

    @Column(name = "ultima_leitura_em")
    private Instant ultimaLeituraEm;

    @Column(name = "entrou_em", nullable = false)
    private Instant entrouEm;

    @Column(name = "saiu_em")
    private Instant saiuEm;

    /** Conversa fixada no topo da lista desta pessoa. */
    @Column(name = "fixada_em")
    private Instant fixadaEm;

    /** Conversa arquivada por esta pessoa (sai da lista principal). */
    @Column(name = "arquivada_em")
    private Instant arquivadaEm;

    /** Limpar conversa: esta pessoa não vê mais as mensagens com id até este (inclusive). */
    @Column(name = "limpa_ate_id")
    private Long limpaAteId;

    /** Apagar conversa: some da lista desta pessoa até chegar mensagem depois de limpaAteId. */
    @Column(nullable = false)
    private boolean escondida;

    public ChatParticipante() {
    }

    public ChatParticipante(Long conversaId, Long usuarioId, String papel) {
        this.conversaId = conversaId;
        this.usuarioId = usuarioId;
        this.papel = papel;
    }

    @PrePersist
    void prePersist() {
        if (entrouEm == null) {
            entrouEm = Instant.now();
        }
        if (papel == null) {
            papel = MEMBRO;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getConversaId() { return conversaId; }
    public void setConversaId(Long conversaId) { this.conversaId = conversaId; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public String getPapel() { return papel; }
    public void setPapel(String papel) { this.papel = papel; }
    public Instant getSilenciadoAte() { return silenciadoAte; }
    public void setSilenciadoAte(Instant silenciadoAte) { this.silenciadoAte = silenciadoAte; }
    public Long getUltimaLeituraMensagemId() { return ultimaLeituraMensagemId; }
    public void setUltimaLeituraMensagemId(Long ultimaLeituraMensagemId) { this.ultimaLeituraMensagemId = ultimaLeituraMensagemId; }
    public Instant getUltimaLeituraEm() { return ultimaLeituraEm; }
    public void setUltimaLeituraEm(Instant ultimaLeituraEm) { this.ultimaLeituraEm = ultimaLeituraEm; }
    public Instant getEntrouEm() { return entrouEm; }
    public void setEntrouEm(Instant entrouEm) { this.entrouEm = entrouEm; }
    public Instant getSaiuEm() { return saiuEm; }
    public void setSaiuEm(Instant saiuEm) { this.saiuEm = saiuEm; }
    public Instant getFixadaEm() { return fixadaEm; }
    public void setFixadaEm(Instant fixadaEm) { this.fixadaEm = fixadaEm; }
    public Instant getArquivadaEm() { return arquivadaEm; }
    public void setArquivadaEm(Instant arquivadaEm) { this.arquivadaEm = arquivadaEm; }
    public Long getLimpaAteId() { return limpaAteId; }
    public void setLimpaAteId(Long limpaAteId) { this.limpaAteId = limpaAteId; }
    public boolean isEscondida() { return escondida; }
    public void setEscondida(boolean escondida) { this.escondida = escondida; }

    /** Esta pessoa ainda vê a mensagem? (não foi limpa por ela) */
    public boolean ve(Long mensagemId) {
        return limpaAteId == null || mensagemId == null || mensagemId > limpaAteId;
    }
}
