package br.com.someli.integration;

import java.io.IOException;
import java.security.KeyStore;

/** NFeDistribuicaoDFe do Ambiente Nacional, autenticado pelo A1 do cliente (mTLS). Só consulta distNSU. */
public interface NfeDistribuicaoClient {

    NfeDistribuicaoResposta consultar(KeyStore certificado, char[] senha, String cnpj, long ultimoNsu)
            throws IOException, InterruptedException;
}
