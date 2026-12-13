package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Perfil;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.UsuarioRepository;
import br.com.someli.service.AuthorizationService;
import org.springframework.stereotype.Component;

/**
 * Autorização do chat, apoiada no AuthorizationService: usuário interno, ativo, com CHAT_USAR,
 * e participante da conversa para ler, enviar ou marcar leitura.
 */
@Component
public class ChatAcesso {

    private final AuthorizationService authorizationService;
    private final UsuarioRepository usuarioRepository;
    private final ChatParticipanteRepository participanteRepository;
    private final ClienteRepository clienteRepository;

    public ChatAcesso(AuthorizationService authorizationService,
                      UsuarioRepository usuarioRepository,
                      ChatParticipanteRepository participanteRepository,
                      ClienteRepository clienteRepository) {
        this.authorizationService = authorizationService;
        this.usuarioRepository = usuarioRepository;
        this.participanteRepository = participanteRepository;
        this.clienteRepository = clienteRepository;
    }

    /**
     * Citar um cliente (ou ver as conversas dele) exige alçada sobre ele. A alçada vem antes da existência,
     * para quem não atende o cliente não descobrir quais ids existem.
     */
    public void exigirCliente(Long clienteId) {
        authorizationService.requireCompanyAccess(clienteId);
        if (!clienteRepository.existsById(clienteId)) {
            throw new RegraNegocioException("Cliente não encontrado");
        }
    }

    /** Usuário da requisição REST. */
    public Usuario usuarioAtual() {
        return validar(authorizationService.currentUser());
    }

    /** Usuário identificado na conexão do WebSocket. */
    public Usuario usuario(Long usuarioId) {
        Usuario u = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new AcessoNegadoException("Usuário não autenticado"));
        return validar(u);
    }

    public Usuario usuarioPorCpf(String cpf) {
        Usuario u = usuarioRepository.findByCpf(cpf)
                .orElseThrow(() -> new AcessoNegadoException("Usuário não autenticado"));
        return validar(u);
    }

    public ChatParticipante exigirParticipante(Long conversaId, Long usuarioId) {
        return participanteRepository.findByConversaIdAndUsuarioIdAndSaiuEmIsNull(conversaId, usuarioId)
                .orElseThrow(() -> new AcessoNegadoException("Você não participa desta conversa"));
    }

    /** Para incluir alguém num grupo: mesma regra do acesso, sem lançar exceção. */
    public boolean podeUsar(Usuario u) {
        try {
            validar(u);
            return true;
        } catch (AcessoNegadoException e) {
            return false;
        }
    }

    private Usuario validar(Usuario u) {
        if (u == null || !Boolean.TRUE.equals(u.getAtivo())) {
            throw new AcessoNegadoException("Usuário inativo");
        }
        if ("CLIENTE".equalsIgnoreCase(u.getTipoUsuario()) || u.getPerfil() == Perfil.CLIENTE) {
            throw new AcessoNegadoException("O chat é só para a equipe do escritório");
        }
        if (!authorizationService.hasPermission(u, PermissaoCodigo.CHAT_USAR)) {
            throw new AcessoNegadoException("Sem permissão: " + PermissaoCodigo.CHAT_USAR);
        }
        return u;
    }
}
