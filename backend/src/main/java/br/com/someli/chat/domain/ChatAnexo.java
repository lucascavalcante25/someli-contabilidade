package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** Arquivo de uma mensagem. nome_gerado é o nome no disco; nome_original (já limpo) só aparece na tela. */
@Entity
@Table(name = "chat_anexo")
public class ChatAnexo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversa_id", nullable = false)
    private Long conversaId;

    @Column(name = "mensagem_id")
    private Long mensagemId;

    @Column(name = "enviado_por_id", nullable = false)
    private Long enviadoPorId;

    @Column(name = "nome_original", nullable = false, length = 255)
    private String nomeOriginal;

    @Column(name = "nome_gerado", nullable = false, length = 100)
    private String nomeGerado;

    @Column(nullable = false, length = 120)
    private String tipo;

    @Column(nullable = false)
    private Long tamanho;

    @Column(length = 100)
    private String miniatura;

    private Integer largura;

    private Integer altura;

    @Column(name = "duracao_segundos")
    private Integer duracaoSegundos;

    @Column(name = "enviado_em", nullable = false)
    private Instant enviadoEm;

    @PrePersist
    void prePersist() {
        if (enviadoEm == null) {
            enviadoEm = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getConversaId() { return conversaId; }
    public void setConversaId(Long conversaId) { this.conversaId = conversaId; }
    public Long getMensagemId() { return mensagemId; }
    public void setMensagemId(Long mensagemId) { this.mensagemId = mensagemId; }
    public Long getEnviadoPorId() { return enviadoPorId; }
    public void setEnviadoPorId(Long enviadoPorId) { this.enviadoPorId = enviadoPorId; }
    public String getNomeOriginal() { return nomeOriginal; }
    public void setNomeOriginal(String nomeOriginal) { this.nomeOriginal = nomeOriginal; }
    public String getNomeGerado() { return nomeGerado; }
    public void setNomeGerado(String nomeGerado) { this.nomeGerado = nomeGerado; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public Long getTamanho() { return tamanho; }
    public void setTamanho(Long tamanho) { this.tamanho = tamanho; }
    public String getMiniatura() { return miniatura; }
    public void setMiniatura(String miniatura) { this.miniatura = miniatura; }
    public Integer getLargura() { return largura; }
    public void setLargura(Integer largura) { this.largura = largura; }
    public Integer getAltura() { return altura; }
    public void setAltura(Integer altura) { this.altura = altura; }
    public Integer getDuracaoSegundos() { return duracaoSegundos; }
    public void setDuracaoSegundos(Integer duracaoSegundos) { this.duracaoSegundos = duracaoSegundos; }
    public Instant getEnviadoEm() { return enviadoEm; }
    public void setEnviadoEm(Instant enviadoEm) { this.enviadoEm = enviadoEm; }
}
