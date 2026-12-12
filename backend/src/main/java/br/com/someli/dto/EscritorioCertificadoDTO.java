package br.com.someli.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Certificado do escritório para a busca por procuração. Nunca inclui arquivo, senha nem CPF completo. */
public record EscritorioCertificadoDTO(boolean habilitado, Certificado certificado, long clientesPorProcuracao) {

    /** tipo: E_CPF | E_CNPJ. documento: CNPJ formatado ou CPF mascarado (***.982.247-**). */
    public record Certificado(String tipo, String documento, String titular, LocalDate validoAte, boolean vencido,
                              LocalDateTime enviadoEm) {
    }
}
