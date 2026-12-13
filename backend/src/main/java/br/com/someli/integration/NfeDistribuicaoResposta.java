package br.com.someli.integration;

import java.util.List;

/** retDistDFeInt (NT 2014.002): status, ponteiros de NSU e documentos já descompactados. */
public record NfeDistribuicaoResposta(int cStat, String xMotivo, long ultNsu, long maxNsu, List<Documento> documentos) {

    public record Documento(long nsu, String schema, byte[] xml) {
    }

    public static final int SEM_DOCUMENTOS = 137;
    public static final int DOCUMENTOS = 138;
    public static final int CONSUMO_INDEVIDO = 656;

    public boolean semDocumentos() {
        return cStat == SEM_DOCUMENTOS;
    }

    public boolean comDocumentos() {
        return cStat == DOCUMENTOS;
    }

    public boolean consumoIndevido() {
        return cStat == CONSUMO_INDEVIDO;
    }

    /** ultNSU igual ao maxNSU: não há mais nada agora; a próxima consulta só depois de 1 hora. */
    public boolean emDia() {
        return ultNsu >= maxNsu;
    }
}
