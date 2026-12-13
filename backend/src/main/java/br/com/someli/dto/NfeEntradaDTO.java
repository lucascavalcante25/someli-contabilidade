package br.com.someli.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** NF-e recebida pelo cliente (resumo da SEFAZ). Número e série saem da chave de acesso. */
public record NfeEntradaDTO(Long id, String chave, String numero, String serie, String cnpjEmitente, String nomeEmitente,
                            OffsetDateTime dataEmissao, BigDecimal valorTotal, String situacao) {
}
