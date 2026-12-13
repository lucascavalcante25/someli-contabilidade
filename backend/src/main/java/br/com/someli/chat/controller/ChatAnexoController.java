package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatAnexoDTO;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.service.ChatAnexoService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import br.com.someli.chat.dto.EnviarDocumentoRequest;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/** Anexos do chat. Só traduz HTTP: autorização, tipos e limites ficam no ChatAnexoService e no ChatArquivos. */
@RestController
public class ChatAnexoController {

    private final ChatAnexoService anexos;

    public ChatAnexoController(ChatAnexoService anexos) {
        this.anexos = anexos;
    }

    @PostMapping(value = "/chat/conversas/{id}/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ChatMensagemDTO enviar(@PathVariable Long id,
                                  @RequestPart("arquivo") MultipartFile arquivo,
                                  @RequestParam(required = false) String idEnvio,
                                  @RequestParam(required = false) String legenda,
                                  @RequestParam(required = false) Long respostaAId,
                                  @RequestParam(required = false) Integer duracaoSegundos) throws IOException {
        return anexos.enviar(id, arquivo.getBytes(), arquivo.getOriginalFilename(), idEnvio, legenda, respostaAId,
                duracaoSegundos);
    }

    /** Documento da aba Docs do cliente enviado como anexo. Alçada e participação conferidas no service. */
    @PostMapping("/chat/conversas/{id}/documentos")
    public ChatMensagemDTO enviarDocumento(@PathVariable Long id, @Valid @RequestBody EnviarDocumentoRequest req) {
        return anexos.enviarDocumento(id, req.documentoId(), req.idEnvio(), req.legenda());
    }

    @GetMapping("/chat/conversas/{id}/anexos")
    public List<ChatAnexoDTO> galeria(@PathVariable Long id) {
        return anexos.galeria(id);
    }

    @GetMapping("/chat/anexos/{id}")
    public ResponseEntity<Resource> baixar(@PathVariable Long id,
                                           @RequestParam(defaultValue = "false") boolean miniatura) {
        return arquivo(anexos.baixar(id, miniatura), CacheControl.maxAge(Duration.ofDays(7)).cachePrivate());
    }

    /** Resposta de arquivo com cabeçalhos seguros; usada também pelo arquivo do chat do administrador. */
    static ResponseEntity<Resource> arquivo(ChatAnexoService.Download d, CacheControl cache) {
        // Nome já limpo no envio; tira de novo aspas e quebras de linha para não quebrar o cabeçalho.
        String nome = d.nome() == null ? "arquivo" : d.nome().replaceAll("[\\r\\n\"\\\\]", "_");
        ContentDisposition disposicao = (d.inline() ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(nome, StandardCharsets.UTF_8)
                .build();
        String tipo = d.tipo() == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : d.tipo();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(tipo))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .cacheControl(cache)
                .body(new FileSystemResource(d.arquivo()));
    }
}
