package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatHistorico;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.dto.ChatArquivoAnexoDTO;
import br.com.someli.chat.dto.ChatArquivoConversaDTO;
import br.com.someli.chat.dto.ChatArquivoDetalheDTO;
import br.com.someli.chat.dto.ChatArquivoEventoDTO;
import br.com.someli.chat.dto.ChatArquivoMensagemDTO;
import br.com.someli.chat.dto.ChatArquivoVersaoDTO;
import br.com.someli.chat.repository.ChatAnexoRepository;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatHistoricoRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.UsuarioRepository;
import br.com.someli.service.AuditLogService;
import br.com.someli.service.AuthorizationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Arquivo do chat: o histórico completo das conversas, com o que cada pessoa limpou ou apagou só para si,
 * os textos antes de editar e os arquivos de mensagens apagadas. Só quem tem CHAT_ARQUIVO_VER (por padrão,
 * o administrador) acessa, e abrir uma conversa ou baixar um arquivo fica no log de auditoria.
 */
@Service
public class ChatArquivoService {

    static final int MAX_CONVERSAS = 200;
    static final int POR_PAGINA = 100;
    private static final List<String> DA_MENSAGEM =
            List.of(ChatHistorico.EDITADA, ChatHistorico.APAGADA, ChatHistorico.ANEXO_APAGADO);
    private static final List<String> DA_CONVERSA =
            List.of(ChatHistorico.CONVERSA_LIMPA, ChatHistorico.CONVERSA_APAGADA);

    private final AuthorizationService authorizationService;
    private final AuditLogService auditLog;
    private final ChatConversaRepository conversaRepository;
    private final ChatParticipanteRepository participanteRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatAnexoRepository anexoRepository;
    private final ChatHistoricoRepository historicoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ChatArquivos arquivos;

    public ChatArquivoService(AuthorizationService authorizationService,
                              AuditLogService auditLog,
                              ChatConversaRepository conversaRepository,
                              ChatParticipanteRepository participanteRepository,
                              ChatMensagemRepository mensagemRepository,
                              ChatAnexoRepository anexoRepository,
                              ChatHistoricoRepository historicoRepository,
                              UsuarioRepository usuarioRepository,
                              ChatArquivos arquivos) {
        this.authorizationService = authorizationService;
        this.auditLog = auditLog;
        this.conversaRepository = conversaRepository;
        this.participanteRepository = participanteRepository;
        this.mensagemRepository = mensagemRepository;
        this.anexoRepository = anexoRepository;
        this.historicoRepository = historicoRepository;
        this.usuarioRepository = usuarioRepository;
        this.arquivos = arquivos;
    }

    /** Todas as conversas do escritório, mais recentes primeiro; busca pelo nome do grupo ou de quem participa. */
    @Transactional(readOnly = true)
    public List<ChatArquivoConversaDTO> conversas(String busca) {
        exigirPermissao();
        List<ChatConversa> todas = new ArrayList<>(conversaRepository.findAll());
        todas.sort(Comparator.comparing(ChatConversa::getUltimaMensagemEm,
                Comparator.nullsLast(Comparator.<Instant>reverseOrder())));
        Map<Long, List<ChatParticipante>> participantes = participantesPorConversa(
                todas.stream().map(ChatConversa::getId).toList());
        Map<Long, Usuario> usuarios = usuarios(participantes.values().stream()
                .flatMap(List::stream).map(ChatParticipante::getUsuarioId).toList());
        Set<Long> comHistorico = new HashSet<>(historicoRepository.conversasComHistorico());
        String termo = normalizar(busca);

        List<ChatArquivoConversaDTO> saida = new ArrayList<>();
        for (ChatConversa c : todas) {
            ChatArquivoConversaDTO dto = conversaDTO(c, participantes.getOrDefault(c.getId(), List.of()), usuarios,
                    comHistorico.contains(c.getId()));
            if (termo.isEmpty() || casa(dto, termo)) {
                saida.add(dto);
            }
            if (saida.size() == MAX_CONVERSAS) {
                break;
            }
        }
        return saida;
    }

    /**
     * Uma página do histórico completo, sem nenhum filtro de limpeza. Fica registrado na auditoria, por isso
     * a transação não é só leitura.
     */
    @Transactional
    public ChatArquivoDetalheDTO detalhe(Long conversaId, Long antesDe) {
        exigirPermissao();
        ChatConversa c = conversaRepository.findById(conversaId)
                .orElseThrow(() -> new RegraNegocioException("Conversa não encontrada"));
        PageRequest pagina = PageRequest.of(0, POR_PAGINA + 1);
        List<ChatMensagem> lote = new ArrayList<>(antesDe == null
                ? mensagemRepository.findByConversaIdOrderByIdDesc(conversaId, pagina)
                : mensagemRepository.findByConversaIdAndIdLessThanOrderByIdDesc(conversaId, antesDe, pagina));
        boolean maisAntigas = lote.size() > POR_PAGINA;
        if (maisAntigas) {
            lote = lote.subList(0, POR_PAGINA);
        }
        List<ChatMensagem> mensagens = new ArrayList<>(lote);
        mensagens.sort(Comparator.comparing(ChatMensagem::getId));
        List<Long> ids = mensagens.stream().map(ChatMensagem::getId).toList();

        List<ChatHistorico> historico = ids.isEmpty() ? List.of()
                : historicoRepository.findByMensagemIdInAndAcaoInOrderByIdAsc(ids, DA_MENSAGEM);
        List<ChatHistorico> eventos = historicoRepository.findByConversaIdAndAcaoInOrderByIdAsc(conversaId, DA_CONVERSA);
        List<ChatAnexo> anexos = ids.isEmpty() ? List.of() : anexoRepository.findByMensagemIdIn(ids);
        List<ChatParticipante> participantes = participantesPorConversa(List.of(conversaId))
                .getOrDefault(conversaId, List.of());

        Set<Long> pessoas = new HashSet<>();
        mensagens.forEach(m -> pessoas.add(m.getRemetenteId()));
        historico.forEach(h -> pessoas.add(h.getUsuarioId()));
        eventos.forEach(h -> pessoas.add(h.getUsuarioId()));
        participantes.forEach(p -> pessoas.add(p.getUsuarioId()));
        Map<Long, Usuario> usuarios = usuarios(pessoas);

        Map<Long, List<ChatHistorico>> historicoPorMensagem = historico.stream()
                .collect(Collectors.groupingBy(ChatHistorico::getMensagemId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, List<ChatAnexo>> anexosPorMensagem = anexos.stream()
                .collect(Collectors.groupingBy(ChatAnexo::getMensagemId));

        List<ChatArquivoMensagemDTO> saida = mensagens.stream()
                .map(m -> mensagemDTO(m, historicoPorMensagem.getOrDefault(m.getId(), List.of()),
                        anexosPorMensagem.getOrDefault(m.getId(), List.of()), usuarios))
                .toList();
        List<ChatArquivoEventoDTO> eventosDTO = eventos.stream()
                .map(h -> new ChatArquivoEventoDTO(h.getAcao(), ChatMontador.nome(usuarios.get(h.getUsuarioId())),
                        h.getRegistradoEm(), h.getMensagemId()))
                .toList();

        auditLog.registrar("CHAT_ARQUIVO_CONSULTAR", "chat_conversa", String.valueOf(conversaId), null,
                antesDe == null ? null : "antesDe=" + antesDe);
        return new ChatArquivoDetalheDTO(
                conversaDTO(c, participantes, usuarios, !historico.isEmpty() || !eventos.isEmpty()),
                saida, eventosDTO, maisAntigas);
    }

    /** Arquivo ainda na conversa. Sempre como download: o administrador não abre conteúdo no navegador. */
    @Transactional
    public ChatAnexoService.Download baixarAnexo(Long anexoId) {
        exigirPermissao();
        ChatAnexo a = anexoRepository.findById(anexoId)
                .orElseThrow(() -> new RegraNegocioException("Arquivo não encontrado"));
        Path arquivo = caminho(a.getConversaId(), a.getNomeGerado());
        auditLog.registrar("CHAT_ARQUIVO_BAIXAR", "chat_anexo", String.valueOf(anexoId), null, null);
        return new ChatAnexoService.Download(arquivo, a.getTipo(), a.getNomeOriginal(), false);
    }

    /** Arquivo de mensagem apagada para todos, guardado no arquivo do chat. */
    @Transactional
    public ChatAnexoService.Download baixarApagado(Long historicoId) {
        exigirPermissao();
        ChatHistorico h = historicoRepository.findById(historicoId)
                .filter(x -> ChatHistorico.ANEXO_APAGADO.equals(x.getAcao()))
                .orElseThrow(() -> new RegraNegocioException("Arquivo não encontrado"));
        Path arquivo = caminho(h.getConversaId(), h.getAnexoNomeGerado());
        auditLog.registrar("CHAT_ARQUIVO_BAIXAR", "chat_historico", String.valueOf(historicoId), null, null);
        return new ChatAnexoService.Download(arquivo, h.getAnexoTipo(), h.getAnexoNomeOriginal(), false);
    }

    private void exigirPermissao() {
        authorizationService.requirePermission(PermissaoCodigo.CHAT_ARQUIVO_VER);
    }

    private Path caminho(Long conversaId, String nomeGerado) {
        return arquivos.caminho(conversaId, nomeGerado)
                .orElseThrow(() -> new RegraNegocioException("O arquivo não está mais disponível"));
    }

    private Map<Long, List<ChatParticipante>> participantesPorConversa(Collection<Long> conversaIds) {
        if (conversaIds.isEmpty()) {
            return Map.of();
        }
        return participanteRepository.findByConversaIdIn(conversaIds).stream()
                .collect(Collectors.groupingBy(ChatParticipante::getConversaId));
    }

    private Map<Long, Usuario> usuarios(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Usuario> saida = new HashMap<>();
        usuarioRepository.findAllById(new HashSet<>(ids)).forEach(u -> saida.put(u.getId(), u));
        return saida;
    }

    private static ChatArquivoConversaDTO conversaDTO(ChatConversa c, List<ChatParticipante> participantes,
                                                      Map<Long, Usuario> usuarios, boolean temHistorico) {
        List<String> nomes = participantes.stream()
                .map(p -> ChatMontador.nome(usuarios.get(p.getUsuarioId())))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        String nome = c.getNome() != null && !c.getNome().isBlank() ? c.getNome()
                : c.getSetor() != null ? c.getSetor()
                : String.join(" e ", nomes);
        return new ChatArquivoConversaDTO(c.getId(), c.getTipo() == null ? null : c.getTipo().name(), nome, nomes,
                c.getUltimaMensagemEm(), temHistorico);
    }

    private static ChatArquivoMensagemDTO mensagemDTO(ChatMensagem m, List<ChatHistorico> historico,
                                                      List<ChatAnexo> anexos, Map<Long, Usuario> usuarios) {
        Function<Long, String> nome = id -> ChatMontador.nome(usuarios.get(id));
        List<ChatArquivoVersaoDTO> versoes = historico.stream()
                .filter(h -> !ChatHistorico.ANEXO_APAGADO.equals(h.getAcao()))
                .map(h -> new ChatArquivoVersaoDTO(h.getAcao(), h.getTexto(), nome.apply(h.getUsuarioId()),
                        h.getRegistradoEm()))
                .toList();
        List<ChatArquivoAnexoDTO> arquivosDTO = new ArrayList<>();
        anexos.forEach(a -> arquivosDTO.add(new ChatArquivoAnexoDTO(a.getId(), null, a.getNomeOriginal(), a.getTipo(),
                a.getTamanho(), false)));
        historico.stream()
                .filter(h -> ChatHistorico.ANEXO_APAGADO.equals(h.getAcao()))
                .forEach(h -> arquivosDTO.add(new ChatArquivoAnexoDTO(null, h.getId(), h.getAnexoNomeOriginal(),
                        h.getAnexoTipo(), h.getAnexoTamanho(), true)));
        return new ChatArquivoMensagemDTO(m.getId(), nome.apply(m.getRemetenteId()), m.getTipo(), m.getTexto(),
                m.getEnviadaEm(), m.getEditadaEm(), m.getApagadaEm(), Boolean.TRUE.equals(m.getEncaminhada()),
                versoes, arquivosDTO);
    }

    private static boolean casa(ChatArquivoConversaDTO c, String termo) {
        if (normalizar(c.nome()).contains(termo)) {
            return true;
        }
        return c.participantes().stream().anyMatch(n -> normalizar(n).contains(termo));
    }

    private static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
