package br.com.someli.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Certificado do escritório (e-CPF da contadora ou e-CNPJ do escritório) usado para buscar NFS-e
 * dos clientes que deram procuração eletrônica. Linha única (id = 1); arquivo e senha cifrados.
 */
@Entity
@Table(name = "escritorio_certificado")
public class EscritorioCertificado {

    public static final long ID_UNICO = 1L;
    public static final String E_CPF = "E_CPF";
    public static final String E_CNPJ = "E_CNPJ";

    @Id
    private Long id = ID_UNICO;

    @Column(name = "pfx_cifrado", nullable = false)
    private byte[] pfxCifrado;

    @Column(name = "senha_cifrada", nullable = false)
    private byte[] senhaCifrada;

    /** E_CPF | E_CNPJ */
    @Column(nullable = false, length = 10)
    private String tipo;

    /** CPF (11) ou CNPJ (14) do titular, sem máscara. */
    @Column(nullable = false, length = 14)
    private String documento;

    @Column(length = 200)
    private String titular;

    @Column(name = "valido_ate")
    private LocalDate validoAte;

    @Column(name = "enviado_por_id")
    private Long enviadoPorId;

    @Column(name = "enviado_em", nullable = false)
    private LocalDateTime enviadoEm;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public byte[] getPfxCifrado() { return pfxCifrado; }
    public void setPfxCifrado(byte[] pfxCifrado) { this.pfxCifrado = pfxCifrado; }
    public byte[] getSenhaCifrada() { return senhaCifrada; }
    public void setSenhaCifrada(byte[] senhaCifrada) { this.senhaCifrada = senhaCifrada; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getDocumento() { return documento; }
    public void setDocumento(String documento) { this.documento = documento; }
    public String getTitular() { return titular; }
    public void setTitular(String titular) { this.titular = titular; }
    public LocalDate getValidoAte() { return validoAte; }
    public void setValidoAte(LocalDate validoAte) { this.validoAte = validoAte; }
    public Long getEnviadoPorId() { return enviadoPorId; }
    public void setEnviadoPorId(Long enviadoPorId) { this.enviadoPorId = enviadoPorId; }
    public LocalDateTime getEnviadoEm() { return enviadoEm; }
    public void setEnviadoEm(LocalDateTime enviadoEm) { this.enviadoEm = enviadoEm; }
}
