package br.com.someli.chat.service;

import br.com.someli.chat.domain.StatusPresenca;
import br.com.someli.chat.domain.UsuarioPresenca;
import br.com.someli.chat.dto.AtualizarPresencaRequest;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatPresencaDTO;
import br.com.someli.chat.dto.MinhaPresencaDTO;
import br.com.someli.chat.repository.UsuarioPresencaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Presença em tempo real. Quem está conectado fica em memória (uma única instância da API, ver
 * docs/CHAT_INTERNO.md); status escolhido, frase, visto por último e privacidade ficam no banco.
 */
@Service
public class ChatPresencaService {

    public static final String OFFLINE = "OFFLINE";

    private final UsuarioPresencaRepository repository;
    private final ChatNotificador notificador;
    private final Clock clock;
    private final int ausenteAposMinutos;

    /** usuárioId → sessões WebSocket abertas (várias abas ou aparelhos). */
    private final Map<Long, Set<String>> sessoes = new ConcurrentHashMap<>();
    /** Usuários sem interação há X minutos (ausente automático). */
    private final Set<Long> inativos = ConcurrentHashMap.newKeySet();

    @Autowired
    public ChatPresencaService(UsuarioPresencaRepository repository,
                               ChatNotificador notificador,
                               Clock clock,
                               @Value("${app.chat.ausente-apos-minutos:5}") int ausenteAposMinutos) {
        this.repository = repository;
        this.notificador = notificador;
        this.clock = clock;
        this.ausenteAposMinutos = ausenteAposMinutos;
    }

    public void conectou(Long usuarioId, String sessaoId) {
        boolean primeira;
        Set<String> abertas = sessoes.computeIfAbsent(usuarioId, id -> ConcurrentHashMap.newKeySet());
        synchronized (abertas) {
            primeira = abertas.isEmpty();
            abertas.add(sessaoId);
        }
        if (primeira) {
            inativos.remove(usuarioId);
            carimbarVisto(usuarioId);
            avisarTodos(usuarioId);
        }
    }

    public void desconectou(Long usuarioId, String sessaoId) {
        Set<String> abertas = sessoes.get(usuarioId);
        if (abertas == null) {
            return;
        }
        boolean ultima;
        synchronized (abertas) {
            abertas.remove(sessaoId);
            ultima = abertas.isEmpty();
            if (ultima) {
                sessoes.remove(usuarioId, abertas);
            }
        }
        if (ultima) {
            inativos.remove(usuarioId);
            carimbarVisto(usuarioId);
            avisarTodos(usuarioId);
        }
    }

    public void atividade(Long usuarioId, boolean ativo) {
        boolean mudou = ativo ? inativos.remove(usuarioId) : inativos.add(usuarioId);
        if (mudou) {
            avisarTodos(usuarioId);
        }
    }

    public boolean online(Long usuarioId) {
        Set<String> abertas = sessoes.get(usuarioId);
        return abertas != null && !abertas.isEmpty();
    }

    /** Ocupado silencia os avisos sonoros; som desligado nas preferências também. */
    public boolean silenciaSons(Long usuarioId) {
        UsuarioPresenca p = carregar(usuarioId);
        return p.getStatus() == StatusPresenca.OCUPADO || !Boolean.TRUE.equals(p.getSomAtivo());
    }

    public MinhaPresencaDTO minha(Long usuarioId) {
        UsuarioPresenca p = carregar(usuarioId);
        return new MinhaPresencaDTO(p.getStatus().name(), p.getFrase(), p.ocultaVisto(),
                Boolean.TRUE.equals(p.getSomAtivo()), ausenteAposMinutos);
    }

    public MinhaPresencaDTO atualizar(Long usuarioId, AtualizarPresencaRequest req) {
        UsuarioPresenca p = carregar(usuarioId);
        StatusPresenca anterior = p.getStatus();
        if (anterior != StatusPresenca.INVISIVEL && req.status() == StatusPresenca.INVISIVEL && online(usuarioId)) {
            // Ao ficar invisível, o "visto por último" para no momento em que sumiu.
            p.setVistoPorUltimo(Instant.now(clock));
        }
        p.setStatus(req.status());
        String frase = req.frase() == null ? null : req.frase().strip();
        p.setFrase(frase == null || frase.isEmpty() ? null : frase);
        if (req.ocultarVistoPorUltimo() != null) {
            p.setOcultarVistoPorUltimo(req.ocultarVistoPorUltimo());
        }
        if (req.somAtivo() != null) {
            p.setSomAtivo(req.somAtivo());
        }
        repository.save(p);
        avisarTodos(usuarioId);
        return minha(usuarioId);
    }

    /** Presença de {@code alvoId} como {@code observadorId} a enxerga (privacidade aplicada). */
    public ChatPresencaDTO verComo(Long observadorId, Long alvoId) {
        UsuarioPresenca observador = carregar(observadorId);
        return verComo(observador, alvoId);
    }

    public ChatPresencaDTO verComo(UsuarioPresenca observador, Long alvoId) {
        UsuarioPresenca alvo = carregar(alvoId);
        boolean invisivel = alvo.getStatus() == StatusPresenca.INVISIVEL;
        boolean online = online(alvoId) && !invisivel;
        String status;
        if (!online) {
            status = OFFLINE;
        } else if (alvo.getStatus() == StatusPresenca.OCUPADO || alvo.getStatus() == StatusPresenca.AUSENTE) {
            status = alvo.getStatus().name();
        } else {
            status = inativos.contains(alvoId) ? StatusPresenca.AUSENTE.name() : StatusPresenca.DISPONIVEL.name();
        }
        boolean podeVerVisto = !alvo.ocultaVisto() && !observador.ocultaVisto();
        Instant visto = online || !podeVerVisto ? null : alvo.getVistoPorUltimo();
        return new ChatPresencaDTO(alvoId, status, alvo.getFrase(), online, visto);
    }

    public UsuarioPresenca carregar(Long usuarioId) {
        return repository.findById(usuarioId).orElseGet(() -> new UsuarioPresenca(usuarioId));
    }

    private void carimbarVisto(Long usuarioId) {
        UsuarioPresenca p = carregar(usuarioId);
        if (p.getStatus() == StatusPresenca.INVISIVEL) {
            return;
        }
        p.setVistoPorUltimo(Instant.now(clock));
        repository.save(p);
    }

    /** Cada pessoa conectada recebe a presença calculada com a privacidade dela. */
    private void avisarTodos(Long alvoId) {
        for (Long observadorId : sessoes.keySet()) {
            if (observadorId.equals(alvoId)) {
                continue;
            }
            notificador.paraUsuario(observadorId, new ChatEvento("PRESENCA", verComo(observadorId, alvoId)));
        }
    }
}
