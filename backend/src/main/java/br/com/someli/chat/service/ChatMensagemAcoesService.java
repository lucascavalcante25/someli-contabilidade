package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatReacao;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatReacaoRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reagir, editar, apagar e encaminhar. Toda ação carrega a mensagem e confere que o usuário participa
 * da conversa dela; mensagem inexistente responde igual a conversa alheia, para não revelar ids.
 */
@Service
public class ChatMensagemAcoesService {

    /** Emoji: sem letras, números, espaços, controles ou caracteres de HTML. */
    private static final Pattern EMOJI = Pattern.compile("^[^\\p{L}\\p{N}\\s\\p{Cc}<>&\"'`]{1,16}$");
    private static final String NAO_PARTICIPA = "Você não participa desta conversa";

    private final ChatAcesso acesso;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatReacaoRepository reacaoRepository;
    private final ChatPublicador publicador;
    private final ChatMontador montador;
    private final ChatRateLimiter rateLimiter;
    private final ChatAnexoService anexoService;
    private final ChatHistoricoRegistro historico;
    private final Clock clock;
    private final int editarAteMinutos;

    public ChatMensagemAcoesService(ChatAcesso acesso,
                                    ChatMensagemRepository mensagemRepository,
                                    ChatReacaoRepository reacaoRepository,
                                    ChatPublicador publicador,
                                    ChatMontador montador,
                                    ChatRateLimiter rateLimiter,
                                    ChatAnexoService anexoService,
                                    ChatHistoricoRegistro historico,
                                    Clock clock,
                                    @Value("${app.chat.editar-ate-minutos:15}") int editarAteMinutos) {
        this.acesso = acesso;
        this.mensagemRepository = mensagemRepository;
        this.reacaoRepository = reacaoRepository;
        this.publicador = publicador;
        this.montador = montador;
        this.rateLimiter = rateLimiter;
        this.anexoService = anexoService;
        this.historico = historico;
        this.clock = clock;
        this.editarAteMinutos = editarAteMinutos;
    }

    @Transactional
    public ChatMensagemDTO reagir(Long mensagemId, String emoji) {
        Usuario eu = acesso.usuarioAtual();
        ChatMensagem m = carregarVisivel(mensagemId, eu);
        String valor = emoji == null ? "" : emoji.strip();
        if (!EMOJI.matcher(valor).matches()) {
            throw new RegraNegocioException("Escolha um emoji");
        }
        exigirAtiva(m);

        List<ChatReacao> minhas = reacaoRepository.findByMensagemIdAndUsuarioId(m.getId(), eu.getId());
        boolean mesma = minhas.stream().anyMatch(r -> r.getEmoji().equals(valor));
        if (!minhas.isEmpty()) {
            reacaoRepository.deleteAll(minhas);
            reacaoRepository.flush();
        }
        if (!mesma) {
            reacaoRepository.save(new ChatReacao(m.getId(), eu.getId(), valor));
        }
        return publicador.atualizada(m, eu.getId());
    }

    @Transactional
    public ChatMensagemDTO editar(Long mensagemId, String texto) {
        Usuario eu = acesso.usuarioAtual();
        ChatMensagem m = carregarVisivel(mensagemId, eu);
        exigirMinha(m, eu, "Só quem enviou pode editar a mensagem");
        exigirAtiva(m);
        Instant agora = Instant.now(clock);
        if (m.getEnviadaEm().plus(Duration.ofMinutes(editarAteMinutos)).isBefore(agora)) {
            throw new RegraNegocioException("A mensagem só pode ser editada até " + editarAteMinutos
                    + " minutos depois de enviada");
        }
        String novo = texto == null ? "" : texto.strip();
        if (novo.isEmpty()) {
            throw new RegraNegocioException("Escreva a mensagem");
        }
        if (novo.equals(m.getTexto())) {
            return montador.mensagem(eu.getId(), m);
        }
        historico.editada(m, m.getTexto(), eu.getId());
        m.setTexto(novo);
        m.setEditadaEm(agora);
        mensagemRepository.save(m);
        return publicador.atualizada(m, eu.getId());
    }

    /**
     * Apaga para todos: a conversa passa a mostrar só "Mensagem apagada". O texto e o arquivo
     * ficam guardados no arquivo do chat, que só o administrador consulta.
     */
    @Transactional
    public ChatMensagemDTO apagar(Long mensagemId) {
        Usuario eu = acesso.usuarioAtual();
        ChatMensagem m = carregarVisivel(mensagemId, eu);
        exigirMinha(m, eu, "Só quem enviou pode apagar a mensagem");
        if (m.getApagadaEm() != null) {
            return montador.mensagem(eu.getId(), m);
        }
        historico.apagada(m, m.getTexto(), eu.getId());
        m.setApagadaEm(Instant.now(clock));
        m.setTexto(null);
        mensagemRepository.save(m);
        reacaoRepository.deleteByMensagemId(m.getId());
        if (ChatMensagem.ANEXO.equals(m.getTipo())) {
            anexoService.aoApagar(m);
        }
        return publicador.atualizada(m, eu.getId());
    }

    @Transactional
    public List<ChatMensagemDTO> encaminhar(Long mensagemId, List<Long> conversaIds) {
        Usuario eu = acesso.usuarioAtual();
        ChatMensagem original = carregarVisivel(mensagemId, eu);
        exigirAtiva(original);
        List<Long> destinos = new ArrayList<>(new LinkedHashSet<>(conversaIds));
        // Confere tudo antes de gravar: ou encaminha para todas, ou para nenhuma.
        destinos.forEach(id -> acesso.exigirParticipante(id, eu.getId()));
        destinos.forEach(id -> rateLimiter.consumir(eu.getId()));

        List<ChatMensagemDTO> saida = new ArrayList<>();
        for (Long destino : destinos) {
            ChatMensagem nova = new ChatMensagem();
            nova.setConversaId(destino);
            nova.setRemetenteId(eu.getId());
            boolean anexo = ChatMensagem.ANEXO.equals(original.getTipo());
            nova.setTipo(anexo ? ChatMensagem.ANEXO : ChatMensagem.TEXTO);
            nova.setTexto(original.getTexto());
            nova.setEncaminhada(true);
            nova.setClienteId(original.getClienteId());
            saida.add(anexo
                    ? publicador.publicar(nova, salva -> anexoService.copiar(original, salva))
                    : publicador.publicar(nova));
        }
        return saida;
    }

    private ChatMensagem carregarVisivel(Long mensagemId, Usuario eu) {
        ChatMensagem m = mensagemRepository.findById(mensagemId)
                .orElseThrow(() -> new AcessoNegadoException(NAO_PARTICIPA));
        acesso.exigirParticipante(m.getConversaId(), eu.getId());
        return m;
    }

    private static void exigirMinha(ChatMensagem m, Usuario eu, String erro) {
        if (!m.getRemetenteId().equals(eu.getId()) || ChatMensagem.SISTEMA.equals(m.getTipo())) {
            throw new AcessoNegadoException(erro);
        }
    }

    private static void exigirAtiva(ChatMensagem m) {
        if (m.getApagadaEm() != null) {
            throw new RegraNegocioException("Esta mensagem foi apagada");
        }
        if (ChatMensagem.SISTEMA.equals(m.getTipo())) {
            throw new RegraNegocioException("Não é possível fazer isso com um aviso do sistema");
        }
    }
}
