package br.com.someli.integration;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * DANFSe (documento auxiliar da NFS-e nacional) montado a partir do XML assinado, no layout do Portal Nacional:
 * identificação com QR Code de consulta, emitente, tomador, intermediário, serviço, tributação municipal e federal,
 * valor total, tributos aproximados e informações complementares. Usado quando o Portal não entrega o PDF.
 */
public final class DanfseGerador {

    private DanfseGerador() {
    }

    static final String URL_CONSULTA = "https://www.nfse.gov.br/ConsultaPublica/?tpc=1&chave=";

    private static final PDType1Font NORMAL = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font NEGRITO = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final float MARGEM = 24;
    private static final float LARGURA = PDRectangle.A4.getWidth() - 2 * MARGEM;
    private static final float ALTURA_ROTULO = 7.5f;
    private static final float TAM_ROTULO = 6.2f;
    private static final float TAM_VALOR = 8f;
    private static final Color CINZA_LINHA = new Color(150, 150, 150);
    private static final Color CINZA_FUNDO = new Color(232, 232, 232);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private static final Map<String, String> TRIB_ISSQN = Map.of(
            "1", "Operação tributável", "2", "Imunidade", "3", "Exportação de serviço", "4", "Não incidência");
    private static final Map<String, String> RET_ISSQN = Map.of(
            "1", "Não retido", "2", "Retido pelo tomador", "3", "Retido pelo intermediário");
    private static final Map<String, String> SIMPLES = Map.of(
            "1", "Não optante", "2", "Optante - MEI", "3", "Optante - ME/EPP");
    private static final Map<String, String> REG_AP_SN = Map.of(
            "1", "Tributos federais e municipal pelo SN",
            "2", "Federais pelo SN e ISSQN por fora do SN",
            "3", "Federais e municipal por fora do SN");
    private static final Map<String, String> REG_ESP = Map.of(
            "0", "Nenhum", "1", "Ato cooperado", "2", "Estimativa", "3", "Microempresa municipal",
            "4", "Notário ou registrador", "5", "Profissional autônomo", "6", "Sociedade de profissionais");

    /** Campo do quadro: rótulo, valor e fração da largura da linha. */
    record Campo(String rotulo, String valor, float fracao) {
    }

    public static byte[] gerar(byte[] xml, boolean cancelada) throws IOException {
        Element raiz = ler(xml).getDocumentElement();
        Element inf = primeiro(raiz, "infNFSe");
        if (inf == null) inf = raiz;
        Element dps = primeiro(inf, "infDPS");
        Element emit = primeiro(inf, "emit");
        Element prest = dps == null ? null : primeiro(dps, "prest");
        Element toma = dps == null ? null : primeiro(dps, "toma");
        Element interm = dps == null ? null : primeiro(dps, "interm");
        Element serv = dps == null ? null : primeiro(dps, "serv");
        Element valDps = dps == null ? null : primeiro(dps, "valores");
        Element valNfse = filhoDireto(inf, "valores");
        Element tribMun = valDps == null ? null : primeiro(valDps, "tribMun");
        Element tribFed = valDps == null ? null : primeiro(valDps, "tribFed");
        Element totTrib = valDps == null ? null : primeiro(valDps, "totTrib");

        String chave = chaveDe(inf);

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Pagina p = new Pagina(doc);

            // ---- Cabeçalho ----
            p.cabecalho(texto(inf, "xLocEmi"), "2".equals(texto(dps, "tpAmb")), cancelada);

            // ---- Identificação + QR Code ----
            float qr = 78;
            float topoIdent = p.y;
            p.larguraUtil = LARGURA - qr - 8;
            p.linha(List.of(new Campo("Chave de Acesso da NFS-e", chave, 1f)));
            p.linha(List.of(
                    new Campo("Número da NFS-e", texto(inf, "nNFSe"), .25f),
                    new Campo("Competência da NFS-e", data(texto(dps, "dCompet")), .25f),
                    new Campo("Data e Hora da emissão da NFS-e", dataHora(texto(inf, "dhProc")), .5f)));
            p.linha(List.of(
                    new Campo("Número da DPS", texto(dps, "nDPS"), .25f),
                    new Campo("Série da DPS", texto(dps, "serie"), .25f),
                    new Campo("Data e Hora da emissão da DPS", dataHora(texto(dps, "dhEmi")), .5f)));
            p.larguraUtil = LARGURA;
            if (!chave.isBlank()) {
                p.qrCode(URL_CONSULTA + chave, MARGEM + LARGURA - qr, topoIdent - 2, qr);
                float base = topoIdent - qr - 4;
                if (p.y > base) p.y = base;
            }
            p.textoPequeno("A autenticidade desta NFS-e pode ser verificada pela leitura deste código QR ou pela consulta da chave de acesso no portal nacional da NFS-e.");

            // ---- Emitente ----
            p.secao("EMITENTE DA NFS-e");
            Element emitOuPrest = emit != null ? emit : prest;
            p.linha(List.of(
                    new Campo("Prestador do Serviço - CNPJ / CPF / NIF", documento(emitOuPrest), .34f),
                    new Campo("Inscrição Municipal", texto(emitOuPrest, "IM"), .33f),
                    new Campo("Telefone", telefone(texto(emitOuPrest, "fone")), .33f)));
            p.linha(List.of(
                    new Campo("Nome / Nome Empresarial", texto(emitOuPrest, "xNome"), .67f),
                    new Campo("E-mail", texto(emitOuPrest, "email"), .33f)));
            p.linha(List.of(
                    new Campo("Endereço", endereco(emitOuPrest), .67f),
                    new Campo("Município / CEP", municipioCep(emitOuPrest, texto(inf, "xLocEmi")), .33f)));
            p.linha(List.of(
                    new Campo("Simples Nacional na Data de Competência", rotulo(SIMPLES, texto(prest, "opSimpNac")), .34f),
                    new Campo("Regime de Apuração Tributária pelo SN", rotulo(REG_AP_SN, texto(prest, "regApTribSN")), .66f)));

            // ---- Tomador ----
            p.secao("TOMADOR DO SERVIÇO");
            if (toma == null) {
                p.textoCentral("TOMADOR NÃO IDENTIFICADO NA NFS-e");
            } else {
                p.linha(List.of(
                        new Campo("CNPJ / CPF / NIF", documento(toma), .34f),
                        new Campo("Inscrição Municipal", texto(toma, "IM"), .33f),
                        new Campo("Telefone", telefone(texto(toma, "fone")), .33f)));
                p.linha(List.of(
                        new Campo("Nome / Nome Empresarial", texto(toma, "xNome"), .67f),
                        new Campo("E-mail", texto(toma, "email"), .33f)));
                p.linha(List.of(
                        new Campo("Endereço", endereco(toma), .67f),
                        new Campo("Município / CEP", municipioCep(toma, null), .33f)));
            }

            // ---- Intermediário ----
            p.secao("INTERMEDIÁRIO DO SERVIÇO");
            if (interm == null) {
                p.textoCentral("INTERMEDIÁRIO DO SERVIÇO NÃO IDENTIFICADO NA NFS-e");
            } else {
                p.linha(List.of(
                        new Campo("CNPJ / CPF / NIF", documento(interm), .34f),
                        new Campo("Nome / Nome Empresarial", texto(interm, "xNome"), .66f)));
            }

            // ---- Serviço ----
            p.secao("SERVIÇO PRESTADO");
            p.linha(List.of(
                    new Campo("Código de Tributação Nacional", codigoNacional(texto(serv, "cTribNac"), texto(inf, "xTribNac")), .5f),
                    new Campo("Código de Tributação Municipal", texto(serv, "cTribMun"), .2f),
                    new Campo("Local da Prestação", nvl(texto(inf, "xLocPrestacao"), texto(serv, "cLocPrestacao")), .3f)));
            p.linha(List.of(new Campo("Descrição do Serviço", texto(serv, "xDescServ"), 1f)));

            // ---- Tributação municipal ----
            p.secao("TRIBUTAÇÃO MUNICIPAL");
            p.linha(List.of(
                    new Campo("Tributação do ISSQN", rotulo(TRIB_ISSQN, texto(tribMun, "tribISSQN")), .34f),
                    new Campo("Município de Incidência do ISSQN", texto(inf, "xLocIncid"), .33f),
                    new Campo("Regime Especial de Tributação", rotulo(REG_ESP, texto(prest, "regEspTrib")), .33f)));
            p.linha(List.of(
                    new Campo("Valor do Serviço", moeda(texto(valDps, "vServ")), .25f),
                    new Campo("Desconto Incondicionado", moeda(texto(valDps, "vDescIncond")), .25f),
                    new Campo("Total Deduções/Reduções", moeda(texto(valDps, "vDR")), .25f),
                    new Campo("BC ISSQN", moeda(texto(valNfse, "vBC")), .25f)));
            p.linha(List.of(
                    new Campo("Alíquota Aplicada", percentual(nvl(texto(valNfse, "pAliqAplic"), texto(tribMun, "pAliq"))), .25f),
                    new Campo("Retenção do ISSQN", rotulo(RET_ISSQN, texto(tribMun, "tpRetISSQN")), .25f),
                    new Campo("ISSQN Apurado", moeda(texto(valNfse, "vISSQN")), .5f)));

            // ---- Tributação federal ----
            p.secao("TRIBUTAÇÃO FEDERAL");
            p.linha(List.of(
                    new Campo("IRRF", moeda(texto(tribFed, "vRetIRRF")), .2f),
                    new Campo("Contribuição Previdenciária - Retida", moeda(texto(tribFed, "vRetCP")), .2f),
                    new Campo("CSLL - Retida", moeda(texto(tribFed, "vRetCSLL")), .2f),
                    new Campo("PIS", moeda(texto(tribFed, "vPis")), .2f),
                    new Campo("COFINS", moeda(texto(tribFed, "vCofins")), .2f)));

            // ---- Valor total ----
            p.secao("VALOR TOTAL DA NFS-E");
            p.linha(List.of(
                    new Campo("Valor do Serviço", moeda(texto(valDps, "vServ")), .25f),
                    new Campo("Desconto Condicionado", moeda(texto(valDps, "vDescCond")), .25f),
                    new Campo("Desconto Incondicionado", moeda(texto(valDps, "vDescIncond")), .25f),
                    new Campo("ISSQN Retido", "2".equals(texto(tribMun, "tpRetISSQN")) || "3".equals(texto(tribMun, "tpRetISSQN"))
                            ? moeda(texto(valNfse, "vISSQN")) : "-", .25f)));
            p.linha(List.of(
                    new Campo("Total das Retenções", moeda(texto(valNfse, "vTotalRet")), .5f),
                    new Campo("Valor Líquido da NFS-e", moeda(texto(valNfse, "vLiq")), .5f)), true);

            // ---- Tributos aproximados ----
            p.secao("TOTAIS APROXIMADOS DOS TRIBUTOS");
            String sn = texto(totTrib, "pTotTribSN");
            if (!sn.isBlank()) {
                p.linha(List.of(new Campo("Percentual aproximado dos tributos (Simples Nacional)", percentual(sn), 1f)));
            } else {
                p.linha(List.of(
                        new Campo("Federais", nvl(moeda(texto(totTrib, "vTotTribFed")), percentual(texto(totTrib, "pTotTribFed"))), .34f),
                        new Campo("Estaduais", nvl(moeda(texto(totTrib, "vTotTribEst")), percentual(texto(totTrib, "pTotTribEst"))), .33f),
                        new Campo("Municipais", nvl(moeda(texto(totTrib, "vTotTribMun")), percentual(texto(totTrib, "pTotTribMun"))), .33f)));
            }

            // ---- Informações complementares ----
            p.secao("INFORMAÇÕES COMPLEMENTARES");
            p.linha(List.of(new Campo("", nvl(texto(serv, "xInfComp"), texto(dps, "xInfComp")), 1f)));

            p.rodape();
            if (cancelada) p.tarjaCancelada();
            p.fechar();
            doc.save(out);
            return out.toByteArray();
        }
    }

    // ------------------------------------------------------------------ leitura do XML

    private static Document ler(byte[] xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            b.setErrorHandler(null);
            return b.parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IllegalArgumentException("XML da NFS-e inválido", e);
        }
    }

    private static Element primeiro(Element base, String nome) {
        if (base == null) return null;
        NodeList l = base.getElementsByTagNameNS("*", nome);
        if (l.getLength() == 0) l = base.getElementsByTagName(nome);
        return l.getLength() == 0 ? null : (Element) l.item(0);
    }

    private static Element filhoDireto(Element base, String nome) {
        if (base == null) return null;
        for (Node n = base.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && nome.equals(e.getLocalName() != null ? e.getLocalName() : e.getNodeName())) return e;
        }
        return null;
    }

    private static String texto(Element base, String nome) {
        Element e = primeiro(base, nome);
        return e == null ? "" : e.getTextContent().trim();
    }

    private static String chaveDe(Element inf) {
        String id = inf.getAttribute("Id");
        String d = id == null ? "" : id.replaceAll("\\D", "");
        return d.length() >= 44 ? d : "";
    }

    // ------------------------------------------------------------------ formatação

    private static String nvl(String a, String b) {
        return a == null || a.isBlank() || "-".equals(a) ? (b == null || b.isBlank() ? "-" : b) : a;
    }

    private static String rotulo(Map<String, String> tabela, String codigo) {
        if (codigo == null || codigo.isBlank()) return "-";
        return tabela.getOrDefault(codigo, codigo);
    }

    static String documento(Element e) {
        String cnpj = texto(e, "CNPJ").replaceAll("\\D", "");
        if (cnpj.length() == 14) {
            return cnpj.replaceFirst("(\\d{2})(\\d{3})(\\d{3})(\\d{4})(\\d{2})", "$1.$2.$3/$4-$5");
        }
        String cpf = texto(e, "CPF").replaceAll("\\D", "");
        if (cpf.length() == 11) return cpf.replaceFirst("(\\d{3})(\\d{3})(\\d{3})(\\d{2})", "$1.$2.$3-$4");
        return nvl(texto(e, "NIF"), "-");
    }

    private static String telefone(String f) {
        String d = f == null ? "" : f.replaceAll("\\D", "");
        if (d.length() == 11) return d.replaceFirst("(\\d{2})(\\d{5})(\\d{4})", "($1) $2-$3");
        if (d.length() == 10) return d.replaceFirst("(\\d{2})(\\d{4})(\\d{4})", "($1) $2-$3");
        return nvl(f, "-");
    }

    private static String endereco(Element e) {
        if (e == null) return "-";
        List<String> partes = new ArrayList<>();
        String lgr = texto(e, "xLgr");
        String nro = texto(e, "nro");
        if (!lgr.isBlank()) partes.add(nro.isBlank() ? lgr : lgr + ", " + nro);
        for (String c : List.of("xCpl", "xBairro")) {
            String v = texto(e, c);
            if (!v.isBlank()) partes.add(v);
        }
        return partes.isEmpty() ? "-" : String.join(" - ", partes);
    }

    private static String municipioCep(Element e, String nomeMunicipio) {
        if (e == null) return "-";
        String uf = texto(e, "UF");
        String mun = nomeMunicipio != null && !nomeMunicipio.isBlank() ? nomeMunicipio : texto(e, "cMun");
        String cep = texto(e, "CEP").replaceAll("\\D", "");
        if (cep.length() == 8) cep = cep.substring(0, 5) + "-" + cep.substring(5);
        String m = uf.isBlank() ? mun : mun + " - " + uf;
        return nvl(String.join(" / ", List.of(m, cep).stream().filter(s -> !s.isBlank()).toList()), "-");
    }

    private static String codigoNacional(String codigo, String descricao) {
        String c = codigo == null ? "" : codigo.replaceAll("\\D", "");
        if (c.length() == 6) c = c.substring(0, 2) + "." + c.substring(2, 4) + "." + c.substring(4);
        if (c.isBlank()) return nvl(descricao, "-");
        return descricao == null || descricao.isBlank() ? c : c + " - " + descricao;
    }

    static String moeda(String v) {
        if (v == null || v.isBlank()) return "-";
        try {
            DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pt-BR")));
            return "R$ " + f.format(new BigDecimal(v));
        } catch (NumberFormatException e) {
            return v;
        }
    }

    private static String percentual(String v) {
        if (v == null || v.isBlank()) return "-";
        try {
            DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pt-BR")));
            return f.format(new BigDecimal(v)) + "%";
        } catch (NumberFormatException e) {
            return v;
        }
    }

    private static String data(String v) {
        if (v == null || v.isBlank()) return "-";
        try {
            return LocalDate.parse(v.substring(0, 10)).format(DATA);
        } catch (RuntimeException e) {
            return v;
        }
    }

    private static String dataHora(String v) {
        if (v == null || v.isBlank()) return "-";
        try {
            return OffsetDateTime.parse(v).format(DATA_HORA);
        } catch (RuntimeException e) {
            return data(v);
        }
    }

    /** Helvetica padrão só tem WinAnsi: o que não couber vira o equivalente simples ou '?'. */
    static String seguro(PDType1Font fonte, String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        s.codePoints().forEach(cp -> {
            String c = new String(Character.toChars(cp));
            if (cp == '\n' || cp == '\r' || cp == '\t') {
                out.append(' ');
                return;
            }
            try {
                fonte.encode(c);
                out.append(c);
            } catch (IllegalArgumentException | IOException e) {
                out.append(cp == 0x2192 ? "->" : "?");
            }
        });
        return out.toString();
    }

    // ------------------------------------------------------------------ desenho

    /** Cursor de desenho sobre uma ou mais páginas A4. */
    private static final class Pagina {
        private final PDDocument doc;
        private PDPageContentStream cs;
        private final List<PDPage> paginas = new ArrayList<>();
        float y;
        float larguraUtil = LARGURA;

        Pagina(PDDocument doc) throws IOException {
            this.doc = doc;
            novaPagina();
        }

        private void novaPagina() throws IOException {
            if (cs != null) cs.close();
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            paginas.add(page);
            cs = new PDPageContentStream(doc, page);
            cs.setLineWidth(0.5f);
            y = PDRectangle.A4.getHeight() - MARGEM;
        }

        private void garantir(float altura) throws IOException {
            if (y - altura < MARGEM + 20) novaPagina();
        }

        void cabecalho(String municipio, boolean homologacao, boolean cancelada) throws IOException {
            float h = 34;
            cs.setStrokingColor(CINZA_LINHA);
            cs.addRect(MARGEM, y - h, LARGURA, h);
            cs.stroke();
            escrever(NEGRITO, 13, MARGEM + 6, y - 15, "DANFSe v1.0");
            escrever(NORMAL, 7.5f, MARGEM + 6, y - 26, "Documento Auxiliar da NFS-e");
            String centro = municipio == null || municipio.isBlank() ? "NFS-e Nacional" : "Município de " + municipio;
            escreverCentro(NEGRITO, 9, MARGEM + LARGURA / 2, y - 15, centro);
            escreverCentro(NORMAL, 7, MARGEM + LARGURA / 2, y - 26, "Nota Fiscal de Serviço Eletrônica - padrão nacional");
            if (cancelada) {
                cs.setNonStrokingColor(new Color(200, 30, 30));
                escreverDireita(NEGRITO, 10, MARGEM + LARGURA - 6, y - 15, "NFS-e CANCELADA");
                cs.setNonStrokingColor(Color.BLACK);
            } else if (homologacao) {
                escreverDireita(NEGRITO, 8, MARGEM + LARGURA - 6, y - 15, "AMBIENTE DE HOMOLOGAÇÃO");
                escreverDireita(NORMAL, 7, MARGEM + LARGURA - 6, y - 26, "SEM VALOR FISCAL");
            }
            y -= h + 4;
        }

        void secao(String titulo) throws IOException {
            garantir(30);
            float h = 11;
            cs.setNonStrokingColor(CINZA_FUNDO);
            cs.addRect(MARGEM, y - h, LARGURA, h);
            cs.fill();
            cs.setNonStrokingColor(Color.BLACK);
            escrever(NEGRITO, 7.5f, MARGEM + 4, y - 8, titulo);
            y -= h;
        }

        void linha(List<Campo> campos) throws IOException {
            linha(campos, false);
        }

        void linha(List<Campo> campos, boolean destaque) throws IOException {
            float tam = destaque ? 10 : TAM_VALOR;
            PDType1Font fonte = destaque ? NEGRITO : NORMAL;
            List<List<String>> linhas = new ArrayList<>();
            int maxLinhas = 1;
            for (Campo c : campos) {
                List<String> l = quebrar(fonte, tam, nvl(c.valor(), "-"), larguraUtil * c.fracao() - 8);
                linhas.add(l);
                maxLinhas = Math.max(maxLinhas, l.size());
            }
            boolean temRotulo = campos.stream().anyMatch(c -> !c.rotulo().isBlank());
            float h = (temRotulo ? ALTURA_ROTULO + 2 : 2) + maxLinhas * (tam + 2) + 3;
            garantir(h);
            float x = MARGEM;
            cs.setStrokingColor(CINZA_LINHA);
            for (int i = 0; i < campos.size(); i++) {
                Campo c = campos.get(i);
                float w = larguraUtil * c.fracao();
                cs.addRect(x, y - h, w, h);
                cs.stroke();
                float ty = y - 2;
                if (temRotulo) {
                    escrever(NORMAL, TAM_ROTULO, x + 3, ty - TAM_ROTULO, c.rotulo());
                    ty -= ALTURA_ROTULO + 1;
                }
                for (String t : linhas.get(i)) {
                    ty -= tam;
                    escrever(fonte, tam, x + 3, ty, t);
                    ty -= 2;
                }
                x += w;
            }
            y -= h;
        }

        void textoCentral(String t) throws IOException {
            garantir(16);
            float h = 14;
            cs.setStrokingColor(CINZA_LINHA);
            cs.addRect(MARGEM, y - h, LARGURA, h);
            cs.stroke();
            escreverCentro(NORMAL, 7.5f, MARGEM + LARGURA / 2, y - 9.5f, t);
            y -= h;
        }

        void textoPequeno(String t) throws IOException {
            for (String l : quebrar(NORMAL, 6.5f, t, LARGURA)) {
                garantir(9);
                y -= 8;
                escrever(NORMAL, 6.5f, MARGEM, y, l);
            }
            y -= 4;
        }

        void qrCode(String conteudo, float x, float topo, float tamanho) throws IOException {
            try {
                BitMatrix m = new QRCodeWriter().encode(conteudo, BarcodeFormat.QR_CODE, 0, 0,
                        Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
                float modulo = tamanho / m.getWidth();
                cs.setNonStrokingColor(Color.BLACK);
                for (int i = 0; i < m.getWidth(); i++) {
                    for (int j = 0; j < m.getHeight(); j++) {
                        if (m.get(i, j)) cs.addRect(x + i * modulo, topo - (j + 1) * modulo, modulo, modulo);
                    }
                }
                cs.fill();
            } catch (WriterException e) {
                throw new IOException("QR Code da NFS-e", e);
            }
        }

        void rodape() throws IOException {
            for (int i = 0; i < paginas.size(); i++) {
                PDPageContentStream c = i == paginas.size() - 1 ? cs
                        : new PDPageContentStream(doc, paginas.get(i), PDPageContentStream.AppendMode.APPEND, true);
                c.beginText();
                c.setFont(NORMAL, 6.5f);
                c.setNonStrokingColor(new Color(90, 90, 90));
                c.newLineAtOffset(MARGEM, MARGEM - 6);
                c.showText(seguro(NORMAL, "Representação gerada pelo sistema do escritório a partir do XML oficial da NFS-e (o Portal Nacional não entregou o PDF). "
                        + "Página " + (i + 1) + " de " + paginas.size() + "."));
                c.endText();
                c.setNonStrokingColor(Color.BLACK);
                if (c != cs) c.close();
            }
        }

        void tarjaCancelada() throws IOException {
            for (PDPage page : paginas) {
                PDPageContentStream c = page == paginas.get(paginas.size() - 1) ? cs
                        : new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true);
                c.saveGraphicsState();
                c.setNonStrokingColor(new Color(200, 30, 30));
                c.beginText();
                c.setFont(NEGRITO, 54);
                c.setTextMatrix(org.apache.pdfbox.util.Matrix.getRotateInstance(Math.toRadians(35), 120, 260));
                c.showText("NFS-e CANCELADA");
                c.endText();
                c.restoreGraphicsState();
                if (c != cs) c.close();
            }
        }

        void fechar() throws IOException {
            cs.close();
        }

        private List<String> quebrar(PDType1Font fonte, float tam, String texto, float largura) throws IOException {
            List<String> out = new ArrayList<>();
            StringBuilder atual = new StringBuilder();
            for (String palavra : seguro(fonte, texto).split(" ")) {
                String tentativa = atual.isEmpty() ? palavra : atual + " " + palavra;
                if (fonte.getStringWidth(tentativa) / 1000 * tam <= largura || atual.isEmpty()) {
                    // Palavra maior que a linha (ex.: chave de acesso): corta em pedaços.
                    if (atual.isEmpty() && fonte.getStringWidth(palavra) / 1000 * tam > largura) {
                        String resto = palavra;
                        while (!resto.isEmpty()) {
                            int n = resto.length();
                            while (n > 1 && fonte.getStringWidth(resto.substring(0, n)) / 1000 * tam > largura) n--;
                            out.add(resto.substring(0, n));
                            resto = resto.substring(n);
                        }
                        continue;
                    }
                    atual.setLength(0);
                    atual.append(tentativa);
                } else {
                    out.add(atual.toString());
                    atual.setLength(0);
                    atual.append(palavra);
                }
            }
            if (!atual.isEmpty() || out.isEmpty()) out.add(atual.toString());
            return out;
        }

        private void escrever(PDType1Font f, float tam, float x, float yy, String t) throws IOException {
            cs.beginText();
            cs.setFont(f, tam);
            cs.newLineAtOffset(x, yy);
            cs.showText(seguro(f, t));
            cs.endText();
        }

        private void escreverCentro(PDType1Font f, float tam, float cx, float yy, String t) throws IOException {
            String s = seguro(f, t);
            escrever(f, tam, cx - f.getStringWidth(s) / 1000 * tam / 2, yy, s);
        }

        private void escreverDireita(PDType1Font f, float tam, float dx, float yy, String t) throws IOException {
            String s = seguro(f, t);
            escrever(f, tam, dx - f.getStringWidth(s) / 1000 * tam, yy, s);
        }
    }
}
