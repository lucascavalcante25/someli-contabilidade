package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "chat_conversa")
public class ChatConversa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoConversa tipo;

    @Column(length = 120)
    private String nome;

    @Column(name = "foto_url", length = 500)
    private String fotoUrl;

    @Column(length = 30)
    private String setor;

    @Column(name = "chave_direta", length = 50)
    private String chaveDireta;

    @Column(name = "criado_por_id")
    private Long criadoPorId;

    /** Mensagem fixada no topo da conversa (vale para todos os participantes). */
    @Column(name = "mensagem_fixada_id")
    private Long mensagemFixadaId;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "ultima_mensagem_em")
    private Instant ultimaMensagemEm;

    @PrePersist
    void prePersist() {
        if (criadoEm == null) {
            criadoEm = Instant.now();
        }
    }

    /** Chave única da conversa 1 a 1 entre dois usuários, independente da ordem. */
    public static String chaveDireta(Long a, Long b) {
        return Math.min(a, b) + ":" + Math.max(a, b);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public TipoConversa getTipo() { return tipo; }
    public void setTipo(TipoConversa tipo) { this.tipo = tipo; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getFotoUrl() { return fotoUrl; }
    public void setFotoUrl(String fotoUrl) { this.fotoUrl = fotoUrl; }
    public String getSetor() { return setor; }
    public void setSetor(String setor) { this.setor = setor; }
    public String getChaveDireta() { return chaveDireta; }
    public void setChaveDireta(String chaveDireta) { this.chaveDireta = chaveDireta; }
    public Long getCriadoPorId() { return criadoPorId; }
    public Long getMensagemFixadaId() { return mensagemFixadaId; }
    public void setMensagemFixadaId(Long mensagemFixadaId) { this.mensagemFixadaId = mensagemFixadaId; }
    public void setCriadoPorId(Long criadoPorId) { this.criadoPorId = criadoPorId; }
    public Instant getCriadoEm() { return criadoEm; }
    public void setCriadoEm(Instant criadoEm) { this.criadoEm = criadoEm; }
    public Instant getUltimaMensagemEm() { return ultimaMensagemEm; }
    public void setUltimaMensagemEm(Instant ultimaMensagemEm) { this.ultimaMensagemEm = ultimaMensagemEm; }
}
