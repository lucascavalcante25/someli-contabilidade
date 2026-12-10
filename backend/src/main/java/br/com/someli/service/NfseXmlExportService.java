package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.NotaFiscalImport;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.dto.NfseCompetenciaDTO;
import br.com.someli.dto.NfseNotaDTO;
import br.com.someli.exception.ClienteDocumentoNaoEncontradoException;
import br.com.someli.exception.ClienteNaoEncontradoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.NotaFiscalImportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * NFS-e do cliente: lista por competência, XML de uma nota (ver ou baixar) e ZIP da competência
 * (todas ou só as selecionadas) para importar no sistema contábil.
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
    private final ClienteRepository clienteRepository;
    private final ClienteDocumentoService documentoService;
    private final AuthorizationService authorizationService;
    private final AuditLogService auditLogService;

    public NfseXmlExportService(NotaFiscalImportRepository notaRepository,
                                ClienteRepository clienteRepository,
                                ClienteDocumentoService documentoService,
                                AuthorizationService authorizationService,
                                AuditLogService auditLogService) {
        this.notaRepository = notaRepository;
        this.clienteRepository = clienteRepository;
        this.documentoService = documentoService;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<NfseCompetenciaDTO> competencias(Long clienteId) {
        autorizar(clienteId);
        String cnpj = cnpjDoCliente(clienteId);
        Map<String, Acumulado> porMes = new TreeMap<>(Comparator.reverseOrder());
        for (NotaFiscalImport n : notaRepository.findByClienteIdAndTipo(clienteId, "NFSE")) {
            if (n.getCompetencia() == null || !n.getCompetencia().matches(COMPETENCIA)) continue;
            porMes.computeIfAbsent(n.getCompetencia(), k -> new Acumulado()).somar(papel(n, cnpj), n.getValorTotal());
        }
        return porMes.entrySet().stream().map(e -> e.getValue().dto(e.getKey())).toList();
    }

    @Transactional(readOnly = true)
    public List<NfseNotaDTO> notas(Long clienteId, String competencia) {
        autorizar(clienteId);
        validarCompetencia(competencia);
        String cnpj = cnpjDoCliente(clienteId);
        return notaRepository.findNfsePorClienteECompetencia(clienteId, competencia).stream()
                .map(n -> new NfseNotaDTO(n.getId(), n.getNumero(), n.getDataEmissao(), n.getValorTotal(),
                        papel(n, cnpj), contraparte(n, cnpj), n.getChaveAcesso(), n.getDocumento() != null))
                .toList();
    }

    /**
     * XML de uma nota do cliente. Só a visualização não vai ao audit_log; o download vai.
     * Não é readOnly: o download grava no audit_log, e o PostgreSQL recusa INSERT em transação só leitura.
     */
    @Transactional
    public Item arquivoXml(Long clienteId, Long notaId, boolean download) {
        autorizar(clienteId);
        NotaFiscalImport nota = notaRepository.findComDocumentoById(notaId)
                .filter(n -> n.getCliente() != null && Objects.equals(n.getCliente().getId(), clienteId))
                .filter(n -> "NFSE".equals(n.getTipo()))
                .orElseThrow(() -> new ClienteDocumentoNaoEncontradoException("Nota não encontrada"));
        Path arquivo = documentoService.arquivoNoDisco(nota.getDocumento())
                .orElseThrow(() -> new ClienteDocumentoNaoEncontradoException("O XML desta nota não está guardado"));
        if (download) {
            auditLogService.registrar("BAIXAR_XML_NFSE", "Cliente", clienteId.toString(), null,
                    "Nota " + Objects.toString(nota.getNumero(), "?") + " (id " + notaId + ")");
        }
        return new Item(ClienteDocumentoService.nomeSeguro(nota.getDocumento().getNomeArquivo()), arquivo);
    }

    /**
     * ZIP da competência. ids vazio ou nulo: todas as notas com XML; senão, só as selecionadas.
     * Não é readOnly: grava no audit_log, e o PostgreSQL recusa INSERT em transação só leitura.
     */
    @Transactional
    public Exportacao doCliente(Long clienteId, String competencia, List<Long> ids) {
        autorizar(clienteId);
        validarCompetencia(competencia);
        Set<Long> selecionadas = ids == null || ids.isEmpty() ? null : new HashSet<>(ids);

        List<NotaFiscalImport> notas = notaRepository.findNfseComArquivoPorClienteECompetencia(clienteId, competencia)
                .stream()
                .filter(n -> selecionadas == null || selecionadas.contains(n.getId()))
                .toList();
        List<Item> itens = montarItens(notas);
        String cnpj = notas.isEmpty() ? "" : digitos(notas.get(0).getCliente().getCnpj());
        String nome = "nfse-" + (cnpj.isEmpty() ? "cliente-" + clienteId : cnpj) + "-" + competencia + ".zip";
        if (!itens.isEmpty()) {
            auditLogService.registrar("EXPORTAR_XML_NFSE", "Cliente", clienteId.toString(), null,
                    "Competência " + competencia + ": " + itens.size() + " XML(s)"
                            + (selecionadas == null ? "" : " selecionado(s)"));
        }
        return new Exportacao(nome, itens);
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

    private void autorizar(Long clienteId) {
        authorizationService.requireCompanyAccess(clienteId);
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
    }

    private String cnpjDoCliente(Long clienteId) {
        Cliente cliente = clienteRepository.findById(clienteId)
                .orElseThrow(() -> new ClienteNaoEncontradoException("Cliente não encontrado"));
        return digitos(cliente.getCnpj());
    }

    private List<Item> montarItens(List<NotaFiscalImport> notas) {
        List<Item> itens = new ArrayList<>();
        Set<String> usados = new HashSet<>();
        for (NotaFiscalImport nota : notas) {
            Path arquivo = documentoService.arquivoNoDisco(nota.getDocumento()).orElse(null);
            if (arquivo == null) continue;
            String nomeXml = ClienteDocumentoService.nomeSeguro(nota.getDocumento().getNomeArquivo());
            String caminho = unico(pasta(nota, digitos(nota.getCliente().getCnpj())) + "/" + nomeXml, usados);
            itens.add(new Item(caminho, arquivo));
        }
        return itens;
    }

    /** Papel do cliente na nota. Cancelada vai à parte para não entrar por engano na escrita. */
    static String pasta(NotaFiscalImport nota, String cnpjCliente) {
        return switch (papel(nota, cnpjCliente)) {
            case "CANCELADA" -> "canceladas";
            case "PRESTADA" -> "prestadas";
            case "TOMADA" -> "tomadas";
            default -> "outras";
        };
    }

    static String papel(NotaFiscalImport nota, String cnpjCliente) {
        if ("CANCELADA".equals(nota.getStatusParse())) return "CANCELADA";
        if (!cnpjCliente.isEmpty() && Objects.equals(cnpjCliente, nota.getCnpjEmitente())) return "PRESTADA";
        if (!cnpjCliente.isEmpty() && Objects.equals(cnpjCliente, nota.getCnpjDestinatario())) return "TOMADA";
        return "OUTRA";
    }

    /** O outro lado da nota: tomador quando o cliente emitiu, emitente nos demais casos. */
    private static String contraparte(NotaFiscalImport nota, String cnpjCliente) {
        return !cnpjCliente.isEmpty() && Objects.equals(cnpjCliente, nota.getCnpjEmitente())
                ? nota.getCnpjDestinatario() : nota.getCnpjEmitente();
    }

    private static final class Acumulado {
        int prestadas, tomadas, canceladas, outras;
        BigDecimal valorPrestadas = BigDecimal.ZERO, valorTomadas = BigDecimal.ZERO;

        void somar(String papel, BigDecimal valor) {
            BigDecimal v = valor == null ? BigDecimal.ZERO : valor;
            switch (papel) {
                case "PRESTADA" -> { prestadas++; valorPrestadas = valorPrestadas.add(v); }
                case "TOMADA" -> { tomadas++; valorTomadas = valorTomadas.add(v); }
                case "CANCELADA" -> canceladas++;
                default -> outras++;
            }
        }

        NfseCompetenciaDTO dto(String competencia) {
            return new NfseCompetenciaDTO(competencia, prestadas, tomadas, canceladas, outras, valorPrestadas, valorTomadas);
        }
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
