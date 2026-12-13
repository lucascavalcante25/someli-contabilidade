package br.com.someli.integration;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Resumo de uma NF-e recebida (resNFe da SEFAZ, ou os mesmos campos lidos de uma nota completa). */
public record NfeResumo(String chave, String cnpjEmitente, String nomeEmitente, String ieEmitente,
                        OffsetDateTime dataEmissao, Integer tipoOperacao, BigDecimal valorTotal, String protocolo,
                        OffsetDateTime dataAutorizacao, String situacao) {

    public static final String AUTORIZADA = "AUTORIZADA";
    public static final String DENEGADA = "DENEGADA";
    public static final String CANCELADA = "CANCELADA";
}
