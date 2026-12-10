package br.com.someli.integration;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

public class DanfseGeradorTest {

    static final String CHAVE = "23044002211222333000181000000000006926127000084";

    /** NFS-e fictícia no layout nacional, com os campos que o DANFSe mostra. */
    public static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <NFSe xmlns="http://www.sped.fazenda.gov.br/nfse" versao="1.00">
              <infNFSe Id="NFS%s">
                <xLocEmi>Fortaleza</xLocEmi>
                <xLocPrestacao>Fortaleza</xLocPrestacao>
                <nNFSe>69</nNFSe>
                <xLocIncid>Fortaleza</xLocIncid>
                <xTribNac>Odontologia.</xTribNac>
                <ambGer>2</ambGer>
                <cStat>100</cStat>
                <dhProc>2026-12-09T10:15:00-03:00</dhProc>
                <emit>
                  <CNPJ>11222333000181</CNPJ><IM>123456</IM><xNome>CLINICA ODONTO TESTE LTDA</xNome>
                  <enderNac><xLgr>Rua das Flores</xLgr><nro>100</nro><xBairro>Centro</xBairro><cMun>2304400</cMun><UF>CE</UF><CEP>60000000</CEP></enderNac>
                  <fone>85999990000</fone><email>contato@clinica.test</email>
                </emit>
                <valores><vBC>2864.01</vBC><pAliqAplic>2.00</pAliqAplic><vISSQN>57.28</vISSQN><vTotalRet>0.00</vTotalRet><vLiq>2864.01</vLiq></valores>
                <DPS versao="1.00">
                  <infDPS Id="DPS230440021122233300018100900000000000069">
                    <tpAmb>1</tpAmb>
                    <dhEmi>2026-12-09T10:10:00-03:00</dhEmi>
                    <serie>900</serie><nDPS>69</nDPS><dCompet>2026-12-09</dCompet>
                    <prest><CNPJ>11222333000181</CNPJ><regTrib><opSimpNac>3</opSimpNac><regApTribSN>1</regApTribSN><regEspTrib>0</regEspTrib></regTrib></prest>
                    <toma><CNPJ>23443518000103</CNPJ><xNome>TOMADOR EXEMPLO SA</xNome>
                      <end><endNac><cMun>2304400</cMun><CEP>60100000</CEP></endNac><xLgr>Av. Central</xLgr><nro>50</nro><xBairro>Aldeota</xBairro></end>
                      <email>financeiro@tomador.test</email></toma>
                    <serv>
                      <locPrest><cLocPrestacao>2304400</cLocPrestacao></locPrest>
                      <cServ><cTribNac>040601</cTribNac><xDescServ>Tratamento odontológico — ortodontia → manutenção mensal</xDescServ></cServ>
                    </serv>
                    <valores>
                      <vServPrest><vServ>2864.01</vServ></vServPrest>
                      <trib>
                        <tribMun><tribISSQN>1</tribISSQN><tpRetISSQN>1</tpRetISSQN></tribMun>
                        <totTrib><pTotTribSN>6.00</pTotTribSN></totTrib>
                      </trib>
                    </valores>
                  </infDPS>
                </DPS>
              </infNFSe>
            </NFSe>
            """.formatted(CHAVE);

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void geraPdfComOsDadosDaNota() throws Exception {
        byte[] pdf = DanfseGerador.gerar(XML.getBytes(StandardCharsets.UTF_8), false);

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        String t = texto(pdf);
        assertThat(t).contains("DANFSe")
                .contains(CHAVE)
                .contains("CLINICA ODONTO TESTE LTDA")
                .contains("11.222.333/0001-81")
                .contains("TOMADOR EXEMPLO SA")
                .contains("23.443.518/0001-03")
                .contains("Tratamento odontológico")
                .contains("2.864,01")
                .contains("57,28")
                .contains("12/2026")
                .contains("Operação tributável")
                .contains("ME/EPP")
                .contains("gerada pelo sistema");
    }

    @Test
    void notaCancelada_levaATarja() throws Exception {
        assertThat(texto(DanfseGerador.gerar(XML.getBytes(StandardCharsets.UTF_8), true))).contains("CANCELADA");
    }

    @Test
    void xmlMinimo_naoQuebra() throws Exception {
        String xml = "<NFSe><infNFSe Id=\"NFS" + CHAVE + "\"><nNFSe>1</nNFSe></infNFSe></NFSe>";
        assertThat(texto(DanfseGerador.gerar(xml.getBytes(StandardCharsets.UTF_8), false))).contains(CHAVE);
    }

    @Test
    void xmlComEntidadeExterna_naoEhLido() {
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><NFSe>&e;</NFSe>";
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> DanfseGerador.gerar(xml.getBytes(StandardCharsets.UTF_8), false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
