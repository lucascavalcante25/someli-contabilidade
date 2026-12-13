package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.dto.ChatAnexoDTO;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.repository.ChatAnexoRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.domain.ClienteDocumento;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.ClienteDocumentoRepository;
import br.com.someli.service.ClienteDocumentoService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Anexos do chat (imagem, áudio, vídeo, arquivo). Cada anexo é uma mensagem do tipo ANEXO, com legenda opcional.
 * Quem não participa da conversa não envia, não baixa e não vê a galeria; anexo inexistente responde igual,
 * para não revelar ids.
 */
@Service
public class ChatAnexoService {

    static final String NAO_PARTICIPA = "Você não participa desta conversa";
    static final int LIMITE_GALERIA = 300;
    static final int LIMITE_LEGENDA = 4000;
    static final int DURACAO_MAXIMA = 3600;

    /** Arquivo para o controller devolver; tipo e nome já são seguros para os cabeçalhos. */
    public record Download(Path arquivo, String tipo, String nome, boolean inline) {
    }

    private final ChatAcesso acesso;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatAnexoRepository anexoRepository;
    private final ChatArquivos arquivos;
    private final ChatPublicador publicador;
    private final ChatMontador montador;
    private final ChatRateLimiter rateLimiter;
    private final ClienteDocumentoRepository documentoRepository;
    private final ClienteDocumentoService documentoService;
    private final ChatHistoricoRegistro historico;
    private final Clock clock;

    public ChatAnexoService(ChatAcesso acesso,
                            ChatMensagemRepository mensagemRepository,
                            ChatAnexoRepository anexoRepository,
                            ChatArquivos arquivos,
                            ChatPublicador publicador,
                            ChatMontador montador,
                            ChatRateLimiter rateLimiter,
                            ClienteDocumentoRepository documentoRepository,
                            ClienteDocumentoService documentoService,
                            ChatHistoricoRegistro historico,
                            Clock clock) {
        this.acesso = acesso;
        this.mensagemRepository = mensagemRepository;
        this.anexoRepository = anexoRepository;
        this.arquivos = arquivos;
        this.publicador = publicador;
        this.montador = montador;
        this.rateLimiter = rateLimiter;
        this.documentoRepository = documentoRepository;
        this.documentoService = documentoService;
        this.historico = historico;
        this.clock = clock;
    }

    @Transactional
    public ChatMensagemDTO enviar(Long conversaId, byte[] conteudo, String nomeArquivo, String idEnvio,
                                  String legenda, Long respostaAId, Integer duracaoSegundos) {
        Usuario eu = acesso.usuarioAtual();
        acesso.exigirParticipante(conversaId, eu.getId());
        return gravarEPublicar(eu, conversaId, conteudo, nomeArquivo, idEnvio, legenda, respostaAId, duracaoSegundos, null);
    }

    /**
     * Documento da aba Docs do cliente enviado no chat: vira uma cópia própria (apagar no chat não apaga na ficha,
     * e vice-versa), passa pelas mesmas regras de tipo, conteúdo e tamanho e fica ligado ao cliente.
     * Exige participar da conversa e alçada sobre o cliente dono; documento inexistente responde como sem acesso.
     */
    @Transactional
    public ChatMensagemDTO enviarDocumento(Long conversaId, Long documentoId, String idEnvio, String legenda) {
        Usuario eu = acesso.usuarioAtual();
        acesso.exigirParticipante(conversaId, eu.getId());
        ClienteDocumento doc = documentoRepository.findById(documentoId)
                .orElseThrow(() -> new AcessoNegadoException("Sem acesso a este documento"));
        Long clienteId = doc.getCliente().getId();
        acesso.exigirCliente(clienteId);
        Path arquivo = documentoService.arquivoNoDisco(doc)
                .orElseThrow(() -> new RegraNegocioException("O arquivo deste documento não está mais disponível"));
        byte[] conteudo;
        try {
            if (Files.size(arquivo) > arquivos.tamanhoMaximoMb() * 1024L * 1024L) {
                throw new RegraNegocioException("O arquivo tem no máximo " + arquivos.tamanhoMaximoMb() + " MB");
            }
            conteudo = Files.readAllBytes(arquivo);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler o documento", e);
        }
        return gravarEPublicar(eu, conversaId, conteudo, doc.getNomeArquivo(), idEnvio, legenda, null, null, clienteId);
    }

    private ChatMensagemDTO gravarEPublicar(Usuario eu, Long conversaId, byte[] conteudo, String nomeArquivo,
                                            String idEnvio, String legenda, Long respostaAId,
                                            Integer duracaoSegundos, Long clienteId) {

        String id = idEnvio == null || idEnvio.isBlank() ? null : idEnvio;
        if (id != null && !id.matches("^[A-Za-z0-9-]{1,40}$")) {
            throw new RegraNegocioException("Identificador de envio inválido");
        }
        if (id != null) {
            var jaGravada = mensagemRepository.findByRemetenteIdAndIdEnvio(eu.getId(), id);
            if (jaGravada.isPresent()) {
                return montador.mensagem(eu.getId(), jaGravada.get());
            }
        }
        String texto = legenda == null ? "" : legenda.strip();
        if (texto.length() > LIMITE_LEGENDA) {
            throw new RegraNegocioException("A legenda tem no máximo " + LIMITE_LEGENDA + " caracteres");
        }
        if (respostaAId != null) {
            boolean mesmaConversa = mensagemRepository.findById(respostaAId)
                    .map(r -> r.getConversaId().equals(conversaId))
                    .orElse(false);
            if (!mesmaConversa) {
                throw new RegraNegocioException("A mensagem respondida não é desta conversa");
            }
        }
        rateLimiter.consumir(eu.getId());

        ChatArquivos.Gravado g = arquivos.gravar(conversaId, conteudo, nomeArquivo);
        apagarSeDesfeito(conversaId, g);

        ChatMensagem m = new ChatMensagem();
        m.setConversaId(conversaId);
        m.setRemetenteId(eu.getId());
        m.setTipo(ChatMensagem.ANEXO);
        m.setTexto(texto.isEmpty() ? null : texto);
        m.setIdEnvio(id);
        m.setRespostaAId(respostaAId);
        m.setClienteId(clienteId);
        m.setEnviadaEm(Instant.now(clock));
        boolean temDuracao = ChatArquivos.AUDIO.equals(g.categoria()) || ChatArquivos.VIDEO.equals(g.categoria());
        Integer duracao = temDuracao && duracaoSegundos != null
                ? Math.max(0, Math.min(DURACAO_MAXIMA, duracaoSegundos)) : null;

        ChatMensagemDTO enviada = publicador.publicar(m, salva -> anexoRepository.save(
                novoAnexo(conversaId, salva.getId(), eu.getId(), g, duracao)));
        if (respostaAId == null) {
            return enviada;
        }
        return montador.mensagem(eu.getId(), m).comStatus(enviada.status());
    }

    @Transactional(readOnly = true)
    public Download baixar(Long anexoId, boolean miniatura) {
        Usuario eu = acesso.usuarioAtual();
        ChatAnexo a = anexoRepository.findById(anexoId).orElseThrow(() -> new AcessoNegadoException(NAO_PARTICIPA));
        acesso.exigirParticipante(a.getConversaId(), eu.getId());
        boolean ativa = a.getMensagemId() != null && mensagemRepository.findById(a.getMensagemId())
                .map(m -> m.getApagadaEm() == null)
                .orElse(false);
        if (!ativa) {
            throw new RegraNegocioException("Este arquivo foi apagado");
        }
        boolean usarMiniatura = miniatura && a.getMiniatura() != null;
        Path arquivo = arquivos.caminho(a.getConversaId(), usarMiniatura ? a.getMiniatura() : a.getNomeGerado())
                .orElseThrow(() -> new RegraNegocioException("O arquivo não está mais disponível"));
        String categoria = ChatArquivos.categoria(a.getTipo());
        boolean inline = !ChatArquivos.ARQUIVO.equals(categoria) || "application/pdf".equals(a.getTipo());
        return new Download(arquivo, usarMiniatura ? "image/jpeg" : a.getTipo(), a.getNomeOriginal(), inline);
    }

    /** "Mídia e arquivos" da conversa, do mais novo para o mais antigo. */
    @Transactional(readOnly = true)
    public List<ChatAnexoDTO> galeria(Long conversaId) {
        Usuario eu = acesso.usuarioAtual();
        var minha = acesso.exigirParticipante(conversaId, eu.getId());
        return anexoRepository.galeria(conversaId, PageRequest.of(0, LIMITE_GALERIA)).stream()
                .filter(a -> minha == null || minha.ve(a.getMensagemId()))
                .map(ChatMontador::anexoDTO)
                .toList();
    }

    /** Mensagem apagada para todos: o arquivo sai do disco (depois do commit) e o registro do banco. */
    /**
     * Mensagem apagada para todos: o anexo sai da conversa e da galeria, mas o arquivo continua no
     * disco, registrado no arquivo do chat. Só a miniatura, que é derivada, é apagada.
     */
    public void aoApagar(ChatMensagem m) {
        List<ChatAnexo> anexos = anexoRepository.findByMensagemId(m.getId());
        if (anexos.isEmpty()) {
            return;
        }
        anexos.forEach(a -> historico.anexoApagado(a, m.getRemetenteId()));
        anexoRepository.deleteAll(anexos);
        depoisDoCommit(() -> anexos.forEach(a -> arquivos.apagar(a.getConversaId(), null, a.getMiniatura())));
    }

    /** Encaminhar: a mensagem nova ganha uma cópia própria do arquivo, na pasta da conversa de destino. */
    public void copiar(ChatMensagem original, ChatMensagem nova) {
        for (ChatAnexo a : anexoRepository.findByMensagemId(original.getId())) {
            ChatArquivos.Gravado g = arquivos.copiar(a.getConversaId(), gravado(a), nova.getConversaId());
            apagarSeDesfeito(nova.getConversaId(), g);
            anexoRepository.save(novoAnexo(nova.getConversaId(), nova.getId(), nova.getRemetenteId(), g,
                    a.getDuracaoSegundos()));
        }
    }

    private ChatAnexo novoAnexo(Long conversaId, Long mensagemId, Long usuarioId, ChatArquivos.Gravado g,
                                Integer duracao) {
        ChatAnexo a = new ChatAnexo();
        a.setConversaId(conversaId);
        a.setMensagemId(mensagemId);
        a.setEnviadoPorId(usuarioId);
        a.setNomeOriginal(g.nomeOriginal());
        a.setNomeGerado(g.nomeGerado());
        a.setTipo(g.tipo());
        a.setTamanho(g.tamanho());
        a.setMiniatura(g.miniatura());
        a.setLargura(g.largura());
        a.setAltura(g.altura());
        a.setDuracaoSegundos(duracao);
        a.setEnviadoEm(Instant.now(clock));
        return a;
    }

    private static ChatArquivos.Gravado gravado(ChatAnexo a) {
        return new ChatArquivos.Gravado(a.getNomeOriginal(), a.getNomeGerado(), a.getTipo(),
                ChatArquivos.categoria(a.getTipo()), a.getTamanho(), a.getMiniatura(), a.getLargura(), a.getAltura());
    }

    /** Se a transação for desfeita, o arquivo já gravado não fica sobrando no disco. */
    private void apagarSeDesfeito(Long conversaId, ChatArquivos.Gravado g) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    arquivos.apagar(conversaId, g.nomeGerado(), g.miniatura());
                }
            }
        });
    }

    private static void depoisDoCommit(Runnable acao) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            acao.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                acao.run();
            }
        });
    }
}
