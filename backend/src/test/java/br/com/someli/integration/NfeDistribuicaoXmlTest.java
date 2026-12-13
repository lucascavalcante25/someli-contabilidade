package br.com.someli.integration;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class NfeDistribuicaoXmlTest {

    static String zip(String xml) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
                gz.write(xml.getBytes(StandardCharsets.UTF_8));
            }
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static final String RES_NFE = """
            <resNFe xmlns="http://www.portalfiscal.inf.br/nfe" versao="1.01">
              <chNFe>35261299999999000191550010000012341000012345</chNFe>
              <CNPJ>99999999000191</CNPJ>
              <xNome>FORNECEDOR TESTE LTDA</xNome>
              <IE>123456789</IE>
              <dhEmi>2026-12-10T09:15:00-03:00</dhEmi>
              <tpNF>1</tpNF>
              <vNF>1534.90</vNF>
              <digVal>abc=</digVal>
              <dhRecbto>2026-12-10T09:16:02-03:00</dhRecbto>
              <nProt>135260000000001</nProt>
              <cSitNFe>1</cSitNFe>
            </resNFe>""";

    public static final String RES_EVENTO_CANCEL = """
            <resEvento xmlns="http://www.portalfiscal.inf.br/nfe" versao="1.01">
              <cOrgao>35</cOrgao>
              <CNPJ>99999999000191</CNPJ>
              <chNFe>35261299999999000191550010000012341000012345</chNFe>
              <dhEvento>2026-12-11T10:00:00-03:00</dhEvento>
              <tpEvento>110111</tpEvento>
              <nSeqEvento>1</nSeqEvento>
              <xEvento>Cancelamento</xEvento>
              <dhRecbto>2026-12-11T10:00:05-03:00</dhRecbto>
              <nProt>135260000000002</nProt>
            </resEvento>""";

    static String resposta(String cStat, String motivo, String ult, String max, String lote) {
        return """
                <?xml version="1.0" encoding="utf-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>
                <nfeDistDFeInteresseResponse xmlns="http://www.portalfiscal.inf.br/nfe/wsdl/NFeDistribuicaoDFe">
                <nfeDistDFeInteresseResult>
                <retDistDFeInt xmlns="http://www.portalfiscal.inf.br/nfe" versao="1.01">
                <tpAmb>1</tpAmb><verAplic>1.4.0</verAplic><cStat>%s</cStat><xMotivo>%s</xMotivo>
                <dhResp>2026-12-13T11:54:49-03:00</dhResp><ultNSU>%s</ultNSU><maxNSU>%s</maxNSU>%s
                </retDistDFeInt></nfeDistDFeInteresseResult></nfeDistDFeInteresseResponse></soap:Body></soap:Envelope>
                """.formatted(cStat, motivo, ult, max, lote);
    }

    @Test
    void pedido_distNsu_comNsuDe15Digitos_eSemNenhumEventoDeManifestacao() {
        String xml = NfeDistribuicaoXml.pedido(1, "12345678000195", 42);

        assertThat(xml).contains("<distDFeInt xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"1.01\">")
                .contains("<tpAmb>1</tpAmb>")
                .contains("<CNPJ>12345678000195</CNPJ>")
                .contains("<distNSU><ultNSU>000000000000042</ultNSU></distNSU>")
                .contains("<nfeDistDFeInteresse xmlns=\"http://www.portalfiscal.inf.br/nfe/wsdl/NFeDistribuicaoDFe\">")
                .doesNotContain("evento")
                .doesNotContain("210210");
        assertThat(xml.getBytes(StandardCharsets.UTF_8).length).isLessThan(10 * 1024);
    }

    @Test
    void pedido_recusaCnpjInvalido() {
        assertThatThrownBy(() -> NfeDistribuicaoXml.pedido(1, "123<x>", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resposta137_semDocumentos() {
        NfeDistribuicaoResposta r = NfeDistribuicaoXml.ler(resposta("137", "Nenhum documento localizado",
                "000000000000000", "000000000000000", ""));
        assertThat(r.cStat()).isEqualTo(137);
        assertThat(r.documentos()).isEmpty();
        assertThat(r.semDocumentos()).isTrue();
    }

    @Test
    void resposta138_descompactaCadaDocumento_comNsuESchema() {
        String lote = "<loteDistDFeInt><docZip NSU=\"000000000000201\" schema=\"resNFe_v1.01.xsd\">" + zip(RES_NFE)
                + "</docZip><docZip NSU=\"000000000000202\" schema=\"resEvento_v1.01.xsd\">" + zip(RES_EVENTO_CANCEL)
                + "</docZip></loteDistDFeInt>";
        NfeDistribuicaoResposta r = NfeDistribuicaoXml.ler(resposta("138", "Documento(s) localizado(s)",
                "000000000000202", "000000000000210", lote));

        assertThat(r.cStat()).isEqualTo(138);
        assertThat(r.ultNsu()).isEqualTo(202);
        assertThat(r.maxNsu()).isEqualTo(210);
        assertThat(r.emDia()).isFalse();
        assertThat(r.documentos()).hasSize(2);
        assertThat(r.documentos().get(0).nsu()).isEqualTo(201);
        assertThat(r.documentos().get(0).schema()).isEqualTo("resNFe_v1.01.xsd");
        assertThat(new String(r.documentos().get(0).xml(), StandardCharsets.UTF_8)).contains("FORNECEDOR TESTE");
    }

    @Test
    void resposta656_consumoIndevido() {
        NfeDistribuicaoResposta r = NfeDistribuicaoXml.ler(resposta("656",
                "Rejeicao: Consumo Indevido. Deve ser utilizado o ultNSU nas solicitacoes subsequentes. Tente apos 1 hora",
                "000000000000300", "000000000000300", ""));
        assertThat(r.consumoIndevido()).isTrue();
        assertThat(r.xMotivo()).contains("Consumo Indevido");
    }

    @Test
    void respostaComDoctype_eRecusada() {
        String malicioso = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<retDistDFeInt><cStat>&e;</cStat></retDistDFeInt>";
        assertThatThrownBy(() -> NfeDistribuicaoXml.ler(malicioso)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void docZipGrandeDemais_eRecusado() {
        String enorme = "<x>" + "a".repeat(NfeDistribuicaoXml.TAMANHO_MAXIMO_DOCUMENTO + 10) + "</x>";
        String lote = "<loteDistDFeInt><docZip NSU=\"1\" schema=\"resNFe_v1.01.xsd\">" + zip(enorme)
                + "</docZip></loteDistDFeInt>";
        assertThatThrownBy(() -> NfeDistribuicaoXml.ler(resposta("138", "ok", "1", "1", lote)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resumo_daNfe() {
        NfeResumo r = NfeDistribuicaoXml.resumo(RES_NFE.getBytes(StandardCharsets.UTF_8)).orElseThrow();
        assertThat(r.chave()).isEqualTo("35261299999999000191550010000012341000012345");
        assertThat(r.cnpjEmitente()).isEqualTo("99999999000191");
        assertThat(r.nomeEmitente()).isEqualTo("FORNECEDOR TESTE LTDA");
        assertThat(r.ieEmitente()).isEqualTo("123456789");
        assertThat(r.dataEmissao()).isEqualTo(OffsetDateTime.parse("2026-12-10T09:15:00-03:00"));
        assertThat(r.tipoOperacao()).isEqualTo(1);
        assertThat(r.valorTotal()).isEqualByComparingTo(new BigDecimal("1534.90"));
        assertThat(r.protocolo()).isEqualTo("135260000000001");
        assertThat(r.situacao()).isEqualTo(NfeResumo.AUTORIZADA);
    }

    @Test
    void resumo_situacoes() {
        assertThat(NfeDistribuicaoXml.resumo(RES_NFE.replace("<cSitNFe>1", "<cSitNFe>2")
                .getBytes(StandardCharsets.UTF_8)).orElseThrow().situacao()).isEqualTo(NfeResumo.DENEGADA);
        assertThat(NfeDistribuicaoXml.resumo(RES_NFE.replace("<cSitNFe>1", "<cSitNFe>3")
                .getBytes(StandardCharsets.UTF_8)).orElseThrow().situacao()).isEqualTo(NfeResumo.CANCELADA);
    }

    @Test
    void resumo_daNotaCompleta_procNFe() {
        String proc = """
                <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00"><NFe><infNFe Id="NFe35261299999999000191550010000012341000012345" versao="4.00">
                <ide><tpNF>1</tpNF><dhEmi>2026-12-10T09:15:00-03:00</dhEmi></ide>
                <emit><CNPJ>99999999000191</CNPJ><xNome>FORNECEDOR TESTE LTDA</xNome><IE>123456789</IE></emit>
                <total><ICMSTot><vNF>10.00</vNF></ICMSTot></total></infNFe></NFe>
                <protNFe versao="4.00"><infProt><chNFe>35261299999999000191550010000012341000012345</chNFe>
                <dhRecbto>2026-12-10T09:16:02-03:00</dhRecbto><nProt>135260000000001</nProt><cStat>100</cStat></infProt></protNFe></nfeProc>""";
        NfeResumo r = NfeDistribuicaoXml.resumo(proc.getBytes(StandardCharsets.UTF_8)).orElseThrow();
        assertThat(r.chave()).isEqualTo("35261299999999000191550010000012341000012345");
        assertThat(r.valorTotal()).isEqualByComparingTo("10.00");
        assertThat(r.situacao()).isEqualTo(NfeResumo.AUTORIZADA);
    }

    @Test
    void cancelamento_peloResumoDoEvento() {
        assertThat(NfeDistribuicaoXml.chaveCancelada(RES_EVENTO_CANCEL.getBytes(StandardCharsets.UTF_8)))
                .contains("35261299999999000191550010000012341000012345");
        assertThat(NfeDistribuicaoXml.chaveCancelada(RES_EVENTO_CANCEL.replace("110111", "110110")
                .getBytes(StandardCharsets.UTF_8))).isEmpty();
        assertThat(NfeDistribuicaoXml.resumo(RES_EVENTO_CANCEL.getBytes(StandardCharsets.UTF_8))).isEmpty();
    }
}
