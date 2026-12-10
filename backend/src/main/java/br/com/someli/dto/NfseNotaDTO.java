package br.com.someli.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * NFS-e do cliente na lista do modal de notas.
 * papel: PRESTADA, TOMADA, CANCELADA ou OUTRA (cliente só intermediário).
 */
public record NfseNotaDTO(
        Long id,
        String numero,
        LocalDate dataEmissao,
        BigDecimal valorTotal,
        String papel,
        String cnpjContraparte,
        String chaveAcesso,
        boolean temXml) {
}
