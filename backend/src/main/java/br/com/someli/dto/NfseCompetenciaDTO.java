package br.com.someli.dto;

import java.math.BigDecimal;

/** Resumo de NFS-e do cliente numa competência (AAAA-MM). Canceladas ficam fora dos valores. */
public record NfseCompetenciaDTO(
        String competencia,
        int prestadas,
        int tomadas,
        int canceladas,
        int outras,
        BigDecimal valorPrestadas,
        BigDecimal valorTomadas) {
}
