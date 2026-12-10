package br.com.someli.controller;

import br.com.someli.dto.NfseCompetenciaDTO;
import br.com.someli.dto.NfseNotaDTO;
import br.com.someli.service.NfseDanfseService;
import br.com.someli.service.NfseXmlExportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** NFS-e do cliente: competências, notas, XML de uma nota e ZIP. Autorização no NfseXmlExportService. */
@RestController
public class NfseXmlExportController {

    private final NfseXmlExportService service;
    private final NfseDanfseService danfseService;

    public NfseXmlExportController(NfseXmlExportService service, NfseDanfseService danfseService) {
        this.service = service;
        this.danfseService = danfseService;
    }

    /** PDF oficial (DANFSe). download=false abre no navegador; true baixa e registra no audit_log. */
    @GetMapping("/clientes/{clienteId}/nfse/notas/{notaId}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long clienteId, @PathVariable Long notaId,
                                      @RequestParam(value = "download", defaultValue = "false") boolean download)
            throws IOException {
        NfseDanfseService.Pdf pdf = danfseService.pdf(clienteId, notaId, download);
        ContentDisposition disposicao = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(pdf.nome(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Danfse-Origem", pdf.origem())
                .body(pdf.conteudo());
    }

    @GetMapping("/clientes/{clienteId}/nfse/competencias")
    public List<NfseCompetenciaDTO> competencias(@PathVariable Long clienteId) {
        return service.competencias(clienteId);
    }

    @GetMapping("/clientes/{clienteId}/nfse/notas")
    public List<NfseNotaDTO> notas(@PathVariable Long clienteId, @RequestParam("competencia") String competencia) {
        return service.notas(clienteId, competencia);
    }

    /** download=false abre no navegador (visualização); true baixa o arquivo e registra no audit_log. */
    @GetMapping("/clientes/{clienteId}/nfse/notas/{notaId}/xml")
    public ResponseEntity<byte[]> xml(@PathVariable Long clienteId, @PathVariable Long notaId,
                                      @RequestParam(value = "download", defaultValue = "false") boolean download)
            throws IOException {
        NfseXmlExportService.Item item = service.arquivoXml(clienteId, notaId, download);
        ContentDisposition disposicao = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(item.caminhoNoZip(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(Files.readAllBytes(item.arquivo()));
    }

    /** ids ausente: todas as notas da competência; com ids: só as selecionadas. */
    @GetMapping("/clientes/{clienteId}/nfse-xml/zip")
    public ResponseEntity<byte[]> doCliente(@PathVariable Long clienteId,
                                            @RequestParam("competencia") String competencia,
                                            @RequestParam(value = "ids", required = false) List<Long> ids)
            throws IOException {
        NfseXmlExportService.Exportacao exportacao = service.doCliente(clienteId, competencia, ids);
        if (exportacao.itens().isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        // Nome montado no servidor só com dígitos, letras e hífen: seguro no cabeçalho.
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + exportacao.nomeArquivo() + "\"")
                .body(service.zip(exportacao));
    }
}
