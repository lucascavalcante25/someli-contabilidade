package br.com.someli.controller;

import br.com.someli.dto.EscritorioCertificadoDTO;
import br.com.someli.service.EscritorioCertificadoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** Certificado do escritório para buscar NFS-e por procuração. Autorização no EscritorioCertificadoService. */
@RestController
@RequestMapping("/configuracoes/certificado-escritorio")
public class EscritorioCertificadoController {

    private final EscritorioCertificadoService service;

    public EscritorioCertificadoController(EscritorioCertificadoService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<EscritorioCertificadoDTO> status() {
        return ResponseEntity.ok(service.status());
    }

    @PostMapping
    public ResponseEntity<EscritorioCertificadoDTO> enviar(@RequestPart("arquivo") MultipartFile arquivo,
                                                           @RequestParam("senha") String senha) throws IOException {
        return ResponseEntity.ok(service.salvar(arquivo, senha));
    }

    @DeleteMapping
    public ResponseEntity<EscritorioCertificadoDTO> remover() {
        return ResponseEntity.ok(service.remover());
    }
}
