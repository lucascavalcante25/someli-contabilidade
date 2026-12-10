package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.NotaFiscalImport;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.NotaFiscalImportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Exporta em ZIP os XMLs de NFS-e de uma competência, para importar no sistema contábil.
 * Separa por papel do cliente na nota: prestadas, tomadas, outras (intermediário) e canceladas.
 * Autorização aqui, antes de qualquer leitura: permissão CLIENTES_VISUALIZAR + alçada sobre o cliente.
 */
@Service
public class NfseXmlExportService {

    /** Arquivo a incluir: caminho dentro do ZIP e arquivo no disco (já validado). */
    public record Item(String caminhoNoZip, Path arquivo) {
    }

    public record Exportacao(String nomeArquivo, List<Item> itens) {
    }

    private static final String COMPETENCIA = "\\d{4}-(0[1-9]|1[0-2])";

    private final NotaFiscalImportRepository notaRepository;
    private final ClienteDocumentoService documentoService;
    private final AuthorizationService authorizationService;
    private final AuditLogService auditLogService;

    public NfseXmlExportService(NotaFiscalImportRepository notaRepository,
                                ClienteDocumentoService documentoService,
                                AuthorizationService authorizationService,
                                AuditLogService auditLogService) {
        this.notaRepository = notaRepository;
        this.documentoService = documentoService;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
    }

    // Não é readOnly: grava no audit_log, e o PostgreSQL recusa INSERT em transação só leitura.
    @Transactional
    public Exportacao doCliente(Long clienteId, String competencia) {
        authorizationService.requireCompanyAccess(clienteId);
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        validarCompetencia(competencia);

        List<NotaFiscalImport> notas = notaRepository.findNfseComArquivoPorClienteECompetencia(clienteId, competencia);
        List<Item> itens = montarItens(notas, false);
        String cnpj = notas.isEmpty() ? "" : digitos(notas.get(0).getCliente().getCnpj());
        String nome = "nfse-" + (cnpj.isEmpty() ? "cliente-" + clienteId : cnpj) + "-" + competencia + ".zip";
        if (!itens.isEmpty()) {
            auditLogService.registrar("EXPORTAR_XML_NFSE", "Cliente", clienteId.toString(), null,
                    "Competência " + competencia + ": " + itens.size() + " XML(s)");
        }
        return new Exportacao(nome, itens);
    }

    /** Todos os clientes da alçada do usuário, uma pasta por cliente. */
    @Transactional // grava no audit_log: não pode ser readOnly
    public Exportacao daCompetencia(String competencia) {
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        validarCompetencia(competencia);
        List<Long> alcada = authorizationService.clienteIdsNaAlcadaAtual();
        Set<Long> permitidos = alcada == null ? null : new HashSet<>(alcada);

        List<NotaFiscalImport> notas = notaRepository.findNfseComArquivoPorCompetencia(competencia).stream()
                .filter(n -> permitidos == null || permitidos.contains(n.getCliente().getId()))
                .toList();
        List<Item> itens = montarItens(notas, true);
        if (!itens.isEmpty()) {
            auditLogService.registrar("EXPORTAR_XML_NFSE", "Competencia", competencia, null,
                    itens.size() + " XML(s) de " + notas.stream().map(n -> n.getCliente().getId()).distinct().count()
                            + " cliente(s)");
        }
        return new Exportacao("nfse-" + competencia + "-clientes.zip", itens);
    }

    public byte[] zip(Exportacao exportacao) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (Item item : exportacao.itens()) {
                zos.putNextEntry(new ZipEntry(item.caminhoNoZip()));
                Files.copy(item.arquivo(), zos);
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }

    private List<Item> montarItens(List<NotaFiscalImport> notas, boolean pastaPorCliente) {
        List<Item> itens = new ArrayList<>();
        Set<String> usados = new HashSet<>();
        for (NotaFiscalImport nota : notas) {
            Path arquivo = documentoService.arquivoNoDisco(nota.getDocumento()).orElse(null);
            if (arquivo == null) continue;
            Cliente cliente = nota.getCliente();
            String prefixo = pastaPorCliente ? pastaDoCliente(cliente) + "/" : "";
            String nomeXml = ClienteDocumentoService.nomeSeguro(nota.getDocumento().getNomeArquivo());
            String caminho = unico(prefixo + pasta(nota, digitos(cliente.getCnpj())) + "/" + nomeXml, usados);
            itens.add(new Item(caminho, arquivo));
        }
        return itens;
    }

    /** Papel do cliente na nota. Cancelada vai à parte para não entrar por engano na escrita. */
    static String pasta(NotaFiscalImport nota, String cnpjCliente) {
        if ("CANCELADA".equals(nota.getStatusParse())) return "canceladas";
        if (!cnpjCliente.isEmpty() && Objects.equals(cnpjCliente, nota.getCnpjEmitente())) return "prestadas";
        if (!cnpjCliente.isEmpty() && Objects.equals(cnpjCliente, nota.getCnpjDestinatario())) return "tomadas";
        return "outras";
    }

    private static String pastaDoCliente(Cliente cliente) {
        String nome = cliente.getRazaoSocial() != null ? cliente.getRazaoSocial() : "Cliente " + cliente.getId();
        nome = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        nome = nome.replaceAll("[^A-Za-z0-9 ._-]", "_").replaceAll("\\s+", " ").trim();
        if (nome.length() > 80) nome = nome.substring(0, 80).trim();
        String cnpj = digitos(cliente.getCnpj());
        return nome + " - " + (cnpj.isEmpty() ? cliente.getId().toString() : cnpj);
    }

    private static String unico(String caminho, Set<String> usados) {
        if (usados.add(caminho)) return caminho;
        int ponto = caminho.lastIndexOf('.');
        String base = ponto > caminho.lastIndexOf('/') ? caminho.substring(0, ponto) : caminho;
        String ext = ponto > caminho.lastIndexOf('/') ? caminho.substring(ponto) : "";
        for (int i = 1; ; i++) {
            String candidato = base + "_" + i + ext;
            if (usados.add(candidato)) return candidato;
        }
    }

    private static void validarCompetencia(String competencia) {
        if (competencia == null || !competencia.matches(COMPETENCIA)) {
            throw new RegraNegocioException("Informe a competência no formato AAAA-MM");
        }
    }

    private static String digitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }
}
