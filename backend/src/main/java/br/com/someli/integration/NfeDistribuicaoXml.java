package br.com.someli.integration;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

/**
 * Mensagens do web service NFeDistribuicaoDFe (NT 2014.002 v1.40). Só monta o pedido distNSU: o Someli
 * nunca envia evento de manifestação (ciência), para não interferir no que o Fortes faz com a nota.
 */
public final class NfeDistribuicaoXml {

    static final String NS_NFE = "http://www.portalfiscal.inf.br/nfe";
    static final String NS_WSDL = "http://www.portalfiscal.inf.br/nfe/wsdl/NFeDistribuicaoDFe";
    public static final String SOAP_ACTION = NS_WSDL + "/nfeDistDFeInteresse";
    /** Um resumo tem menos de 1 KB e uma NF-e média ~10 KB; o teto protege contra arquivo compactado malicioso. */
    static final int TAMANHO_MAXIMO_DOCUMENTO = 2 * 1024 * 1024;
    private static final String CANCELAMENTO = "110111";

    private NfeDistribuicaoXml() {
    }

    public static String pedido(int tpAmb, String cnpj, long ultimoNsu) {
        if (cnpj == null || !cnpj.matches("[0-9A-Z]{14}")) {
            throw new IllegalArgumentException("CNPJ inválido para a consulta");
        }
        if (tpAmb != 1 && tpAmb != 2) {
            throw new IllegalArgumentException("Ambiente inválido");
        }
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
                + "<nfeDistDFeInteresse xmlns=\"" + NS_WSDL + "\"><nfeDadosMsg>"
                + "<distDFeInt xmlns=\"" + NS_NFE + "\" versao=\"1.01\">"
                + "<tpAmb>" + tpAmb + "</tpAmb>"
                + "<CNPJ>" + cnpj + "</CNPJ>"
                + "<distNSU><ultNSU>" + String.format("%015d", Math.max(0, ultimoNsu)) + "</ultNSU></distNSU>"
                + "</distDFeInt></nfeDadosMsg></nfeDistDFeInteresse></soap:Body></soap:Envelope>";
    }

    public static NfeDistribuicaoResposta ler(String soap) {
        Document doc = documento(soap == null ? new byte[0] : soap.getBytes(StandardCharsets.UTF_8));
        Element ret = primeiro(doc, "retDistDFeInt");
        if (ret == null) {
            throw new IllegalArgumentException("Resposta da SEFAZ sem retDistDFeInt");
        }
        int cStat = Integer.parseInt(texto(ret, "cStat"));
        List<NfeDistribuicaoResposta.Documento> docs = new ArrayList<>();
        NodeList zips = ret.getElementsByTagNameNS("*", "docZip");
        for (int i = 0; i < zips.getLength(); i++) {
            Element z = (Element) zips.item(i);
            String nsu = z.getAttribute("NSU");
            docs.add(new NfeDistribuicaoResposta.Documento(nsu.isBlank() ? 0 : Long.parseLong(nsu.trim()),
                    z.getAttribute("schema"), descompactar(z.getTextContent())));
        }
        return new NfeDistribuicaoResposta(cStat, texto(ret, "xMotivo"), numero(texto(ret, "ultNSU")),
                numero(texto(ret, "maxNSU")), docs);
    }

    /** resNFe ou nota completa (nfeProc); vazio para evento ou documento desconhecido. */
    public static Optional<NfeResumo> resumo(byte[] xml) {
        Document doc = documento(xml);
        Element res = primeiro(doc, "resNFe");
        if (res != null) {
            return Optional.of(new NfeResumo(texto(res, "chNFe"), emitente(res), texto(res, "xNome"), texto(res, "IE"),
                    data(texto(res, "dhEmi")), inteiro(texto(res, "tpNF")), valor(texto(res, "vNF")),
                    texto(res, "nProt"), data(texto(res, "dhRecbto")), situacao(texto(res, "cSitNFe"))));
        }
        Element inf = primeiro(doc, "infNFe");
        Element prot = primeiro(doc, "infProt");
        if (inf == null || prot == null) {
            return Optional.empty();
        }
        Element emit = filho(inf, "emit");
        Element ide = filho(inf, "ide");
        return Optional.of(new NfeResumo(texto(prot, "chNFe"), emit == null ? null : emitente(emit),
                emit == null ? null : texto(emit, "xNome"), emit == null ? null : texto(emit, "IE"),
                ide == null ? null : data(texto(ide, "dhEmi")), ide == null ? null : inteiro(texto(ide, "tpNF")),
                valor(texto(inf, "vNF")), texto(prot, "nProt"), data(texto(prot, "dhRecbto")), NfeResumo.AUTORIZADA));
    }

    /** Chave da nota quando o documento é o cancelamento (110111), em resumo ou completo. */
    public static Optional<String> chaveCancelada(byte[] xml) {
        Document doc = documento(xml);
        for (String raiz : new String[]{"resEvento", "infEvento"}) {
            Element ev = primeiro(doc, raiz);
            if (ev != null && CANCELAMENTO.equals(texto(ev, "tpEvento"))) {
                return Optional.ofNullable(texto(ev, "chNFe"));
            }
        }
        return Optional.empty();
    }

    private static String emitente(Element e) {
        String cnpj = texto(e, "CNPJ");
        return cnpj != null ? cnpj : texto(e, "CPF");
    }

    private static String situacao(String cSit) {
        return switch (cSit == null ? "" : cSit) {
            case "2" -> NfeResumo.DENEGADA;
            case "3" -> NfeResumo.CANCELADA;
            default -> NfeResumo.AUTORIZADA;
        };
    }

    private static byte[] descompactar(String base64) {
        byte[] zip;
        try {
            zip = Base64.getMimeDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("docZip com Base64 inválido");
        }
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(zip))) {
            byte[] xml = in.readNBytes(TAMANHO_MAXIMO_DOCUMENTO + 1);
            if (xml.length > TAMANHO_MAXIMO_DOCUMENTO) {
                throw new IllegalArgumentException("Documento da SEFAZ acima do limite");
            }
            return xml;
        } catch (IOException e) {
            throw new IllegalArgumentException("docZip não pôde ser descompactado");
        }
    }

    /** Parser seguro: sem DOCTYPE nem entidade externa (XXE). */
    private static Document documento(byte[] xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setExpandEntityReferences(false);
            return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IllegalArgumentException("XML da SEFAZ inválido");
        }
    }

    private static Element primeiro(Document doc, String nome) {
        NodeList l = doc.getElementsByTagNameNS("*", nome);
        return l.getLength() == 0 ? null : (Element) l.item(0);
    }

    private static Element filho(Element pai, String nome) {
        NodeList l = pai.getElementsByTagNameNS("*", nome);
        return l.getLength() == 0 ? null : (Element) l.item(0);
    }

    private static String texto(Element pai, String nome) {
        NodeList l = pai.getElementsByTagNameNS("*", nome);
        if (l.getLength() == 0) return null;
        Node n = l.item(0);
        String t = n.getTextContent();
        return t == null || t.isBlank() ? null : t.trim();
    }

    private static long numero(String s) {
        return s == null ? 0 : Long.parseLong(s.replaceAll("\\D", "").isEmpty() ? "0" : s.replaceAll("\\D", ""));
    }

    private static Integer inteiro(String s) {
        return s == null || !s.matches("\\d+") ? null : Integer.valueOf(s);
    }

    private static BigDecimal valor(String s) {
        try {
            return s == null ? null : new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static OffsetDateTime data(String s) {
        try {
            return s == null ? null : OffsetDateTime.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
