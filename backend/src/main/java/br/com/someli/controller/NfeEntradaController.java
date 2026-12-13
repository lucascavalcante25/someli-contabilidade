package br.com.someli.controller;

import br.com.someli.dto.NfeEntradaDTO;
import br.com.someli.dto.NfeEntradaStatusDTO;
import br.com.someli.service.NfeEntradaService;
import br.com.someli.service.NfeEntradaSyncService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** NF-e de entrada buscadas na SEFAZ (só resumo, sem ciência). Autorização no NfeEntradaService. */
@RestController
public class NfeEntradaController {

    public record AlterarAtivoRequest(@NotNull Boolean ativo) {
    }

    private final NfeEntradaService service;

    public NfeEntradaController(NfeEntradaService service) {
        this.service = service;
    }

    @GetMapping("/clientes/{clienteId}/nfe-entrada")
    public ResponseEntity<NfeEntradaStatusDTO> status(@PathVariable Long clienteId) {
        return ResponseEntity.ok(service.status(clienteId));
    }

    @GetMapping("/clientes/{clienteId}/nfe-entrada/notas")
    public ResponseEntity<List<NfeEntradaDTO>> notas(@PathVariable Long clienteId, @RequestParam String competencia) {
        return ResponseEntity.ok(service.notas(clienteId, competencia));
    }

    @PutMapping("/clientes/{clienteId}/nfe-entrada/ativo")
    public ResponseEntity<NfeEntradaStatusDTO> alterarAtivo(@PathVariable Long clienteId,
                                                            @Valid @RequestBody AlterarAtivoRequest request) {
        return ResponseEntity.ok(service.alterarAtivo(clienteId, request.ativo()));
    }

    @PostMapping("/clientes/{clienteId}/nfe-entrada/sincronizar")
    public ResponseEntity<NfeEntradaSyncService.Resultado> sincronizar(@PathVariable Long clienteId) {
        return ResponseEntity.ok(service.sincronizarAgora(clienteId));
    }
}
