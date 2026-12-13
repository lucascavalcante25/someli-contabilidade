package br.com.someli.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Arquivo do chat: o que some da tela de alguém fica guardado aqui para o administrador.
 * Nunca é mostrado na conversa; só a tela do arquivo (permissão CHAT_ARQUIVO_VER) lê.
 */
@Entity
@Table(name = "chat_historico")
public class ChatHistorico {

    public static final String EDITADA = "EDITADA";
    public static final String APAGADA = "APAGADA";
    public static final String ANEXO_APAGADO = "ANEXO_APAGADO";
    public static final String CONVERSA_LIMPA = "CONVERSA_LIMPA";
    public static final String CONVERSA_APAGADA = "CONVERSA_APAGADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversa_id", nullable = false)
    private Long conversaId;

    @Column(name = "mensagem_id")
    private Long mensagemId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 20)
    private String acao;

    @Column(columnDefinition = "TEXT")
    private String texto;

    @Column(name = "anexo_nome_original")
    private String anexoNomeOriginal;

    @Column(name = "anexo_nome_gerado")
    private String anexoNomeGerado;

    @Column(name = "anexo_tipo")
    private String anexoTipo;

    @Column(name = "anexo_tamanho")
    private Long anexoTamanho;

    @Column(name = "registrado_em", nullable = false)
    private Instant registradoEm;

    public ChatHistorico() {
    }

    public ChatHistorico(Long conversaId, Long mensagemId, Long usuarioId, String acao, String texto, Instant em) {
        this.conversaId = conversaId;
        this.mensagemId = mensagemId;
        this.usuarioId = usuarioId;
        this.acao = acao;
        this.texto = texto;
        this.registradoEm = em;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getConversaId() { return conversaId; }
    public Long getMensagemId() { return mensagemId; }
    public Long getUsuarioId() { return usuarioId; }
    public String getAcao() { return acao; }
    public String getTexto() { return texto; }
    public String getAnexoNomeOriginal() { return anexoNomeOriginal; }
    public void setAnexoNomeOriginal(String v) { this.anexoNomeOriginal = v; }
    public String getAnexoNomeGerado() { return anexoNomeGerado; }
    public void setAnexoNomeGerado(String v) { this.anexoNomeGerado = v; }
    public String getAnexoTipo() { return anexoTipo; }
    public void setAnexoTipo(String v) { this.anexoTipo = v; }
    public Long getAnexoTamanho() { return anexoTamanho; }
    public void setAnexoTamanho(Long v) { this.anexoTamanho = v; }
    public Instant getRegistradoEm() { return registradoEm; }
}
