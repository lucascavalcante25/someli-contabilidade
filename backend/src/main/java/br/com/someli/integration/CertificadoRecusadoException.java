package br.com.someli.integration;

import java.io.IOException;

/** A SEFAZ respondeu 401/403 sem retDistDFeInt: o servidor não aceitou o certificado do cliente (ex.: não ICP-Brasil). */
public class CertificadoRecusadoException extends IOException {

    public CertificadoRecusadoException(int httpStatus) {
        super("SEFAZ recusou o certificado (HTTP " + httpStatus + ")");
    }
}
