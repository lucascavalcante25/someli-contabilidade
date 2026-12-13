package br.com.someli.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

/** NF-e em que o cliente é destinatário, vinda da SEFAZ só como resumo (sem ciência). */
@Entity
@Table(name = "nfe_entrada")
public class NfeEntrada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Column(nullable = false, length = 44)
    private String chave;

    private Long nsu;

    @Column(name = "cnpj_emitente", length = 14)
    private String cnpjEmitente;

    @Column(name = "nome_emitente", length = 120)
    private String nomeEmitente;

    @Column(name = "ie_emitente", length = 20)
    private String ieEmitente;

    @Column(name = "data_emissao")
    private OffsetDateTime dataEmissao;

    @Column(name = "tipo_operacao")
    private Integer tipoOperacao;

    @Column(name = "valor_total", precision = 15, scale = 2)
    private BigDecimal valorTotal;

    @Column(length = 20)
    private String protocolo;

    @Column(name = "data_autorizacao")
    private OffsetDateTime dataAutorizacao;

    @Column(nullable = false, length = 15)
    private String situacao;

    @Column(length = 7)
    private String competencia;

    @Column(name = "recebida_em", nullable = false)
    private LocalDateTime recebidaEm;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Cliente getCliente() { return cliente; }
    public void setCliente(Cliente cliente) { this.cliente = cliente; }
    public String getChave() { return chave; }
    public void setChave(String chave) { this.chave = chave; }
    public Long getNsu() { return nsu; }
    public void setNsu(Long nsu) { this.nsu = nsu; }
    public String getCnpjEmitente() { return cnpjEmitente; }
    public void setCnpjEmitente(String v) { this.cnpjEmitente = v; }
    public String getNomeEmitente() { return nomeEmitente; }
    public void setNomeEmitente(String v) { this.nomeEmitente = v; }
    public String getIeEmitente() { return ieEmitente; }
    public void setIeEmitente(String v) { this.ieEmitente = v; }
    public OffsetDateTime getDataEmissao() { return dataEmissao; }
    public void setDataEmissao(OffsetDateTime v) { this.dataEmissao = v; }
    public Integer getTipoOperacao() { return tipoOperacao; }
    public void setTipoOperacao(Integer v) { this.tipoOperacao = v; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public void setValorTotal(BigDecimal v) { this.valorTotal = v; }
    public String getProtocolo() { return protocolo; }
    public void setProtocolo(String v) { this.protocolo = v; }
    public OffsetDateTime getDataAutorizacao() { return dataAutorizacao; }
    public void setDataAutorizacao(OffsetDateTime v) { this.dataAutorizacao = v; }
    public String getSituacao() { return situacao; }
    public void setSituacao(String v) { this.situacao = v; }
    public String getCompetencia() { return competencia; }
    public void setCompetencia(String v) { this.competencia = v; }
    public LocalDateTime getRecebidaEm() { return recebidaEm; }
    public void setRecebidaEm(LocalDateTime v) { this.recebidaEm = v; }
}
