package br.com.someli.controller;

import br.com.someli.service.NfseXmlExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/** ZIP dos XMLs de NFS-e por competência. Autorização no NfseXmlExportService. */
@RestController
public class NfseXmlExportController {

    private final NfseXmlExportService service;

    public NfseXmlExportController(NfseXmlExportService service) {
        this.service = service;
    }

    @GetMapping("/clientes/{clienteId}/nfse-xml/zip")
    public ResponseEntity<byte[]> doCliente(@PathVariable Long clienteId,
                                            @RequestParam("competencia") String competencia) throws IOException {
        return resposta(service.doCliente(clienteId, competencia));
    }

    @GetMapping("/nfse-xml/zip")
    public ResponseEntity<byte[]> daCompetencia(@RequestParam("competencia") String competencia) throws IOException {
        return resposta(service.daCompetencia(competencia));
    }

    private ResponseEntity<byte[]> resposta(NfseXmlExportService.Exportacao exportacao) throws IOException {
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
