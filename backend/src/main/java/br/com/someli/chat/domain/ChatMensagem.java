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
@Table(name = "chat_mensagem")
public class ChatMensagem {

    public static final String TEXTO = "TEXTO";
    public static final String SISTEMA = "SISTEMA";
    public static final String ANEXO = "ANEXO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversa_id", nullable = false)
    private Long conversaId;

    @Column(name = "remetente_id", nullable = false)
    private Long remetenteId;

    @Column(nullable = false, length = 20)
    private String tipo = TEXTO;

    @Column(columnDefinition = "TEXT")
    private String texto;

    @Column(name = "resposta_a_id")
    private Long respostaAId;

    @Column(nullable = false)
    private Boolean encaminhada = Boolean.FALSE;

    /** Cliente citado com # ou dono do documento enviado da aba Docs. */
    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "documento_id")
    private Long documentoId;

    /** Ids dos mencionados com @, separados por vírgula. */
    @Column(name = "mencoes", length = 500)
    private String mencoes;

    @Column(name = "id_envio", length = 40)
    private String idEnvio;

    @Column(name = "enviada_em", nullable = false)
    private Instant enviadaEm;

    @Column(name = "editada_em")
    private Instant editadaEm;

    @Column(name = "apagada_em")
    private Instant apagadaEm;

    @PrePersist
    void prePersist() {
        if (enviadaEm == null) {
            enviadaEm = Instant.now();
        }
        if (tipo == null) {
            tipo = TEXTO;
        }
        if (encaminhada == null) {
            encaminhada = Boolean.FALSE;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getConversaId() { return conversaId; }
    public void setConversaId(Long conversaId) { this.conversaId = conversaId; }
    public Long getRemetenteId() { return remetenteId; }
    public void setRemetenteId(Long remetenteId) { this.remetenteId = remetenteId; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }
    public Long getRespostaAId() { return respostaAId; }
    public void setRespostaAId(Long respostaAId) { this.respostaAId = respostaAId; }
    public Boolean getEncaminhada() { return encaminhada; }
    public void setEncaminhada(Boolean encaminhada) { this.encaminhada = encaminhada; }
    public Long getClienteId() { return clienteId; }
    public void setClienteId(Long clienteId) { this.clienteId = clienteId; }
    public Long getDocumentoId() { return documentoId; }
    public void setDocumentoId(Long documentoId) { this.documentoId = documentoId; }
    public String getMencoes() { return mencoes; }
    public void setMencoes(String mencoes) { this.mencoes = mencoes; }

    public java.util.List<Long> getMencaoIds() {
        if (mencoes == null || mencoes.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(mencoes.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(Long::valueOf).toList();
    }

    public void setMencaoIds(java.util.Collection<Long> ids) {
        this.mencoes = ids == null || ids.isEmpty() ? null
                : ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }
    public String getIdEnvio() { return idEnvio; }
    public void setIdEnvio(String idEnvio) { this.idEnvio = idEnvio; }
    public Instant getEnviadaEm() { return enviadaEm; }
    public void setEnviadaEm(Instant enviadaEm) { this.enviadaEm = enviadaEm; }
    public Instant getEditadaEm() { return editadaEm; }
    public void setEditadaEm(Instant editadaEm) { this.editadaEm = editadaEm; }
    public Instant getApagadaEm() { return apagadaEm; }
    public void setApagadaEm(Instant apagadaEm) { this.apagadaEm = apagadaEm; }
}
