import React, { createContext, useCallback, useContext, useEffect, useMemo, useReducer, useRef, useState } from 'react';
import { useAuth } from '@/contexts/AuthContext';
import { API_BASE_URL } from '@/lib/api';
import { getAuthToken } from '@/lib/http';
import {
  chatApi,
  classificarErroChat,
  gerarIdEnvio,
  TAMANHO_PAGINA,
  urlDoSocket,
  type ChatUsuario,
  type ErroChat,
  type MinhaPresenca,
  type OpcaoSilenciar,
} from '@/lib/chat';
import {
  chatReducer,
  estadoInicial,
  totalNaoLidas,
  type ChatClienteRef,
  type ChatConversa,
  type ChatEstado,
  type ChatMensagem,
  type ChatPreferencias,
  type ChatPresenca,
  type StatusEntrega,
} from '@/lib/chatEstado';
import { categoriaDoArquivo, enviarAnexo as enviarAnexoApi } from '@/lib/chatAnexos';
import { criarChatSocket, type ChatSocket, type EstadoConexao, type EventoChat } from '@/lib/chatSocket';
import { useChatAvisos, type PermissaoAvisos } from '@/hooks/useChatAvisos';

const DIGITANDO_MS = 5000;
const INTERVALO_DIGITANDO_MS = 3000;

interface ChatContextType {
  habilitado: boolean;
  estado: ChatEstado;
  usuarios: ChatUsuario[];
  minhaPresenca: MinhaPresenca | null;
  conexao: EstadoConexao;
  carregando: boolean;
  erro: ErroChat | null;
  naoLidas: number;
  painelAberto: boolean;
  conversaAbertaId: number | null;
  setPainelAberto: (aberto: boolean) => void;
  abrirConversa: (id: number) => void;
  fecharConversa: () => void;
  conversarCom: (usuarioId: number) => Promise<void>;
  carregarMensagens: (conversaId: number) => Promise<void>;
  carregarAntigas: (conversaId: number) => Promise<void>;
  enviar: (conversaId: number, texto: string, respondendo?: ChatMensagem | null, cliente?: ChatClienteRef | null,
    mencoes?: number[]) => Promise<void>;
  /** Silenciar, fixar e arquivar a conversa (só para mim). */
  preferencias: (conversaId: number, p: { silenciar?: OpcaoSilenciar; fixada?: boolean; arquivada?: boolean }) => Promise<void>;
  /** Só para mim: limpar esconde o histórico; apagar também tira a conversa da lista. */
  limparConversa: (conversaId: number, apagar: boolean) => Promise<void>;
  /** Mensagem no topo da conversa, para todos; null desafixa. */
  fixarMensagem: (conversaId: number, mensagemId: number | null) => Promise<void>;
  favoritas: Set<number>;
  favoritar: (m: ChatMensagem) => Promise<void>;
  /** Permissão de notificação do navegador e o pedido (precisa de um clique). */
  permissaoAvisos: PermissaoAvisos;
  pedirPermissaoAvisos: () => Promise<void>;
  /** Um arquivo por mensagem, como no WhatsApp; a legenda vai junto. */
  enviarAnexo: (conversaId: number, arquivo: File, op?: { legenda?: string; respondendo?: ChatMensagem | null;
    duracaoSegundos?: number | null }) => Promise<void>;
  /** Porcentagem do envio de cada anexo em andamento, pelo idEnvio. */
  progresso: Record<string, number>;
  reagir: (m: ChatMensagem, emoji: string) => Promise<void>;
  editar: (m: ChatMensagem, texto: string) => Promise<void>;
  apagar: (m: ChatMensagem) => Promise<void>;
  encaminhar: (m: ChatMensagem, conversaIds: number[]) => Promise<void>;
  /** Abre a conversa no ponto de uma mensagem (resultado de busca, citação de resposta). */
  irParaMensagem: (conversaId: number, mensagemId: number) => Promise<void>;
  carregarNovas: (conversaId: number) => Promise<void>;
  alvo: { conversaId: number; mensagemId: number; vez: number } | null;
  aplicarConversa: (c: ChatConversa) => void;
  removerConversa: (conversaId: number) => void;
  tentarDeNovo: (m: ChatMensagem) => Promise<void>;
  marcarLida: (conversaId: number) => void;
  avisarDigitando: (conversaId: number) => void;
  atualizarPresenca: (p: Partial<Pick<MinhaPresenca, 'status' | 'frase' | 'ocultarVistoPorUltimo' | 'somAtivo'>>) => Promise<void>;
  recarregar: () => Promise<void>;
}

const ChatContext = createContext<ChatContextType | null>(null);

export function ChatProvider({ children }: { children: React.ReactNode }) {
  const { user, isAuthenticated, can } = useAuth();
  const euId = user?.id;
  const habilitado = isAuthenticated && !!euId && can('CHAT_USAR');

  const [estado, dispatch] = useReducer(chatReducer, estadoInicial);
  const [usuarios, setUsuarios] = useState<ChatUsuario[]>([]);
  const [minhaPresenca, setMinhaPresenca] = useState<MinhaPresenca | null>(null);
  const [conexao, setConexao] = useState<EstadoConexao>('desconectado');
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState<ErroChat | null>(null);
  const [painelAberto, setPainelAberto] = useState(false);
  const [conversaAbertaId, setConversaAbertaId] = useState<number | null>(null);
  const [alvo, setAlvo] = useState<{ conversaId: number; mensagemId: number; vez: number } | null>(null);

  const socketRef = useRef<ChatSocket | null>(null);
  const estadoRef = useRef(estado);
  estadoRef.current = estado;
  const abertaRef = useRef<{ id: number | null; painel: boolean }>({ id: null, painel: false });
  abertaRef.current = { id: conversaAbertaId, painel: painelAberto };
  const ultimoDigitandoRef = useRef<Record<number, number>>({});
  const [favoritas, setFavoritas] = useState<Set<number>>(() => new Set());
  const irParaMensagemRef = useRef<(conversaId: number, mensagemId: number) => void>(() => undefined);
  const avisos = useChatAvisos({
    naoLidas: habilitado ? totalNaoLidas(estado) : 0,
    euId,
    somAtivo: minhaPresenca?.somAtivo ?? true,
    status: minhaPresenca?.status,
    aoAbrir: (conversaId, mensagemId) => irParaMensagemRef.current(conversaId, mensagemId),
  });
  const avisarRef = useRef(avisos.avisar);
  avisarRef.current = avisos.avisar;

  const conversaVisivel = useCallback((conversaId: number) => {
    const { id, painel } = abertaRef.current;
    return painel && id === conversaId && typeof document !== 'undefined' && document.visibilityState === 'visible';
  }, []);

  const marcarLida = useCallback((conversaId: number) => {
    const lista = estadoRef.current.mensagens[conversaId] ?? [];
    const ultimaDosOutros = [...lista].reverse().find((m) => m.id > 0 && m.remetenteId !== euId);
    const conversa = estadoRef.current.conversas[conversaId];
    if (!ultimaDosOutros && !conversa?.naoLidas) return;
    dispatch({ tipo: 'LEITURA', conversaId });
    const ate = ultimaDosOutros?.id ?? conversa?.ultimaMensagem?.id;
    if (ate) chatApi.marcarLida(conversaId, ate).catch(() => undefined);
  }, [euId]);

  const recarregar = useCallback(async () => {
    if (!habilitado) return;
    setCarregando(true);
    try {
      const [conversas, pessoas, presenca, idsFavoritas] = await Promise.all([
        chatApi.conversas(),
        chatApi.usuarios(),
        chatApi.minhaPresenca(),
        chatApi.idsFavoritas().catch(() => [] as number[]),
      ]);
      setFavoritas(new Set(idsFavoritas));
      dispatch({ tipo: 'CONVERSAS', conversas });
      setUsuarios(pessoas);
      dispatch({ tipo: 'PRESENCAS', presencas: pessoas.map((u) => u.presenca) });
      setMinhaPresenca(presenca);
      setErro(null);
    } catch (e) {
      setErro(classificarErroChat(e));
    } finally {
      setCarregando(false);
    }
  }, [habilitado]);

  /** Depois de reconectar: conversas, presenças e o que chegou na conversa aberta. */
  const sincronizar = useCallback(async () => {
    await recarregar();
    const aberta = abertaRef.current.id;
    if (!aberta) return;
    const lista = estadoRef.current.mensagens[aberta] ?? [];
    const ultimoId = [...lista].reverse().find((m) => m.id > 0)?.id;
    try {
      const novas = ultimoId
        ? await chatApi.mensagens(aberta, { depoisDe: ultimoId, limite: 100 })
        : await chatApi.mensagens(aberta);
      dispatch({ tipo: 'MENSAGENS', conversaId: aberta, mensagens: novas, modo: ultimoId ? 'novas' : 'recentes', temMais: novas.length >= TAMANHO_PAGINA });
      if (conversaVisivel(aberta)) marcarLida(aberta);
    } catch {
      /* próxima reconexão tenta de novo */
    }
  }, [recarregar, conversaVisivel, marcarLida]);

  const tratarEvento = useCallback((e: EventoChat) => {
    if (!euId) return;
    switch (e.tipo) {
      case 'MENSAGEM_NOVA': {
        const m = e.dados as ChatMensagem;
        const aberta = conversaVisivel(m.conversaId);
        if (!estadoRef.current.conversas[m.conversaId]) void recarregar();
        dispatch({ tipo: 'MENSAGEM_NOVA', mensagem: m, euId, aberta });
        const { id: abertaId, painel } = abertaRef.current;
        avisarRef.current(m, estadoRef.current.conversas[m.conversaId], painel && abertaId === m.conversaId);
        if (m.remetenteId !== euId) {
          socketRef.current?.entregue([m.id]);
          if (aberta) chatApi.marcarLida(m.conversaId, m.id).catch(() => undefined);
        }
        break;
      }
      case 'MENSAGEM_ATUALIZADA':
        dispatch({ tipo: 'MENSAGEM_ATUALIZADA', mensagem: e.dados as ChatMensagem });
        break;
      case 'CONVERSA_ATUALIZADA':
      case 'MENSAGEM_FIXADA':
        dispatch({ tipo: 'CONVERSA', conversa: e.dados as ChatConversa });
        break;
      case 'PREFERENCIAS':
        dispatch({ tipo: 'PREFERENCIAS', preferencias: e.dados as ChatPreferencias });
        break;
      case 'CONVERSA_LIMPA': {
        const d = e.dados as { conversaId: number; apagada: boolean };
        if (d.apagada && abertaRef.current.id === d.conversaId) setConversaAbertaId(null);
        dispatch({ tipo: 'CONVERSA_LIMPA', conversaId: d.conversaId, apagada: d.apagada });
        break;
      }
      case 'CONVERSA_REMOVIDA': {
        const d = e.dados as { conversaId: number };
        if (abertaRef.current.id === d.conversaId) setConversaAbertaId(null);
        dispatch({ tipo: 'CONVERSA_REMOVIDA', conversaId: d.conversaId });
        break;
      }
      case 'CONVERSAS_MUDARAM':
        void recarregar();
        break;
      case 'RECIBOS': {
        const d = e.dados as { conversaId: number; itens: { mensagemId: number; status: StatusEntrega }[] };
        dispatch({ tipo: 'RECIBOS', conversaId: d.conversaId, itens: d.itens });
        break;
      }
      case 'LEITURA': {
        const d = e.dados as { conversaId: number };
        dispatch({ tipo: 'LEITURA', conversaId: d.conversaId });
        break;
      }
      case 'PRESENCA':
        dispatch({ tipo: 'PRESENCA', presenca: e.dados as ChatPresenca });
        break;
      case 'DIGITANDO': {
        const d = e.dados as { conversaId: number; usuarioId: number; nome: string };
        const ate = Date.now() + DIGITANDO_MS;
        dispatch({ tipo: 'DIGITANDO', conversaId: d.conversaId, usuarioId: d.usuarioId, nome: d.nome, ate });
        window.setTimeout(() => {
          const atual = estadoRef.current.digitando[d.conversaId];
          if (atual && atual.ate <= Date.now()) dispatch({ tipo: 'PAROU_DIGITAR', conversaId: d.conversaId });
        }, DIGITANDO_MS + 100);
        break;
      }
    }
  }, [euId, conversaVisivel, recarregar]);

  // Conexão: abre ao entrar, fecha ao sair.
  const tratarEventoRef = useRef(tratarEvento);
  tratarEventoRef.current = tratarEvento;
  const sincronizarRef = useRef(sincronizar);
  sincronizarRef.current = sincronizar;

  useEffect(() => {
    if (!habilitado) {
      dispatch({ tipo: 'LIMPAR' });
      return;
    }
    void recarregar();
    const socket = criarChatSocket({
      url: urlDoSocket(API_BASE_URL),
      token: getAuthToken,
      onEvento: (e) => tratarEventoRef.current(e),
      onEstado: setConexao,
      onReconectou: () => void sincronizarRef.current(),
    });
    socketRef.current = socket;
    socket.ativar();
    return () => {
      socketRef.current = null;
      void socket.desativar();
      setConexao('desconectado');
    };
  }, [habilitado, euId, recarregar]);

  // Celular voltando do segundo plano ou rede voltando: reconecta na hora.
  useEffect(() => {
    if (!habilitado) return;
    const tentar = () => {
      if (document.visibilityState === 'visible') void socketRef.current?.reconectarJa();
    };
    document.addEventListener('visibilitychange', tentar);
    window.addEventListener('online', tentar);
    window.addEventListener('focus', tentar);
    return () => {
      document.removeEventListener('visibilitychange', tentar);
      window.removeEventListener('online', tentar);
      window.removeEventListener('focus', tentar);
    };
  }, [habilitado]);

  // Ausente automático: sem mexer por X minutos; volta sozinho ao mexer.
  useEffect(() => {
    if (!habilitado || !minhaPresenca) return;
    const limiteMs = Math.max(1, minhaPresenca.ausenteAposMinutos) * 60_000;
    let ultimaInteracao = Date.now();
    let inativo = false;
    const mexeu = () => {
      ultimaInteracao = Date.now();
      if (inativo) {
        inativo = false;
        socketRef.current?.atividade(true);
      }
    };
    const eventos = ['mousemove', 'keydown', 'mousedown', 'touchstart', 'scroll'] as const;
    eventos.forEach((ev) => window.addEventListener(ev, mexeu, { passive: true }));
    const timer = window.setInterval(() => {
      if (!inativo && Date.now() - ultimaInteracao > limiteMs) {
        inativo = true;
        socketRef.current?.atividade(false);
      }
    }, 30_000);
    return () => {
      eventos.forEach((ev) => window.removeEventListener(ev, mexeu));
      window.clearInterval(timer);
    };
  }, [habilitado, minhaPresenca]);

  // Voltar para a aba com a conversa aberta conta como leitura.
  useEffect(() => {
    const aoVoltar = () => {
      const id = abertaRef.current.id;
      if (id && conversaVisivel(id)) marcarLida(id);
    };
    document.addEventListener('visibilitychange', aoVoltar);
    return () => document.removeEventListener('visibilitychange', aoVoltar);
  }, [conversaVisivel, marcarLida]);

  const carregarMensagens = useCallback(async (conversaId: number) => {
    const lista = await chatApi.mensagens(conversaId);
    dispatch({ tipo: 'MENSAGENS', conversaId, mensagens: lista, modo: 'recentes', temMais: lista.length >= TAMANHO_PAGINA });
  }, []);

  const carregarAntigas = useCallback(async (conversaId: number) => {
    const lista = estadoRef.current.mensagens[conversaId] ?? [];
    const primeira = lista.find((m) => m.id > 0);
    if (!primeira) return;
    const antigas = await chatApi.mensagens(conversaId, { antesDe: primeira.id });
    dispatch({ tipo: 'MENSAGENS', conversaId, mensagens: antigas, modo: 'antigas', temMais: antigas.length >= TAMANHO_PAGINA });
  }, []);

  const carregarNovas = useCallback(async (conversaId: number) => {
    const lista = estadoRef.current.mensagens[conversaId] ?? [];
    const ultima = [...lista].reverse().find((m) => m.id > 0);
    if (!ultima) return;
    const novas = await chatApi.mensagens(conversaId, { depoisDe: ultima.id });
    dispatch({ tipo: 'MENSAGENS', conversaId, mensagens: novas, modo: 'novas', temMais: novas.length >= TAMANHO_PAGINA });
  }, []);

  const abrirConversa = useCallback((id: number) => {
    setConversaAbertaId(id);
    setPainelAberto(true);
  }, []);

  const fecharConversa = useCallback(() => setConversaAbertaId(null), []);

  const conversarCom = useCallback(async (usuarioId: number) => {
    const existente = Object.values(estadoRef.current.conversas).find(
      (c: ChatConversa) => c.tipo === 'DIRETA' && c.participantes.some((p) => p.usuarioId === usuarioId),
    );
    if (existente) {
      abrirConversa(existente.id);
      return;
    }
    const conversa = await chatApi.abrirDireta(usuarioId);
    dispatch({ tipo: 'CONVERSA', conversa });
    abrirConversa(conversa.id);
  }, [abrirConversa]);

  const irParaMensagem = useCallback(async (conversaId: number, mensagemId: number) => {
    abrirConversa(conversaId);
    const ja = estadoRef.current.mensagens[conversaId]?.some((m) => m.id === mensagemId);
    if (!ja) {
      const lista = await chatApi.mensagensAoRedor(conversaId, mensagemId);
      const depois = lista.filter((m) => m.id > mensagemId).length;
      const antes = lista.filter((m) => m.id < mensagemId).length;
      dispatch({ tipo: 'MENSAGENS', conversaId, mensagens: lista, modo: 'contexto', temMais: antes >= 15, temMaisNovas: depois >= 15 });
    }
    setAlvo({ conversaId, mensagemId, vez: Date.now() });
  }, [abrirConversa]);

    irParaMensagemRef.current = (c, m) => void irParaMensagem(c, m);

const mandar = useCallback(async (conversaId: number, texto: string, idEnvio: string, respostaAId?: number | null,
    clienteId?: number | null, mencoes?: number[]) => {
    try {
      const salva = await chatApi.enviar(conversaId, texto, idEnvio, respostaAId, clienteId, mencoes);
      if (euId) dispatch({ tipo: 'MENSAGEM_NOVA', mensagem: salva, euId, aberta: true });
    } catch (e) {
      dispatch({ tipo: 'FALHOU', conversaId, idEnvio });
      throw e;
    }
  }, [euId]);

  const enviar = useCallback(async (conversaId: number, texto: string, respondendo?: ChatMensagem | null,
    cliente?: ChatClienteRef | null, mencoes: number[] = []) => {
    if (!euId || !user) return;
    // Depois de saltar para uma mensagem antiga, volta ao fim antes de mandar.
    if (estadoRef.current.temMaisNovas[conversaId]) await carregarMensagens(conversaId);
    const idEnvio = gerarIdEnvio();
    dispatch({
      tipo: 'ENVIANDO',
      mensagem: {
        id: -Date.now(),
        conversaId,
        remetenteId: euId,
        remetenteNome: user.nome,
        remetenteInativo: false,
        tipo: 'TEXTO',
        texto,
        enviadaEm: new Date().toISOString(),
        editadaEm: null,
        apagada: false,
        idEnvio,
        status: null,
        respostaA: respondendo
          ? { id: respondendo.id, remetenteId: respondendo.remetenteId, remetenteNome: respondendo.remetenteNome,
              texto: respondendo.texto, apagada: respondendo.apagada }
          : null,
        encaminhada: false,
        reacoes: [],
        anexo: null,
        cliente: cliente ?? null,
        mencoes,
        estadoLocal: 'enviando',
      },
    });
    await mandar(conversaId, texto, idEnvio, respondendo?.id, cliente?.id, mencoes);
  }, [euId, user, mandar, carregarMensagens]);

  const limparConversa = useCallback(async (conversaId: number, apagar: boolean) => {
    await chatApi.limparConversa(conversaId, apagar);
    if (apagar && abertaRef.current.id === conversaId) setConversaAbertaId(null);
    dispatch({ tipo: 'CONVERSA_LIMPA', conversaId, apagada: apagar });
  }, []);

  const preferencias = useCallback(async (conversaId: number, p: { silenciar?: OpcaoSilenciar; fixada?: boolean; arquivada?: boolean }) => {
    dispatch({ tipo: 'PREFERENCIAS', preferencias: await chatApi.preferencias(conversaId, p) });
  }, []);

  const fixarMensagem = useCallback(async (conversaId: number, mensagemId: number | null) => {
    // O servidor avisa todos (inclusive quem fixou) com a conversa atualizada.
    await chatApi.fixarMensagem(conversaId, mensagemId);
  }, []);

  const favoritar = useCallback(async (m: ChatMensagem) => {
    const { favorita } = await chatApi.favoritar(m.id);
    setFavoritas((atual) => {
      const nova = new Set(atual);
      if (favorita) nova.add(m.id);
      else nova.delete(m.id);
      return nova;
    });
  }, []);

  const [progresso, setProgresso] = useState<Record<string, number>>({});
  /** Arquivo de cada envio em andamento ou que falhou: "tentar de novo" manda o mesmo arquivo. */
  const pendentesRef = useRef(new Map<string, { arquivo: File; legenda?: string; duracaoSegundos?: number | null }>());

  const subirAnexo = useCallback(async (conversaId: number, idEnvio: string, respostaAId?: number | null) => {
    const p = pendentesRef.current.get(idEnvio);
    if (!p) return;
    try {
      const salva = await enviarAnexoApi(conversaId, p.arquivo, {
        idEnvio,
        legenda: p.legenda,
        respostaAId,
        duracaoSegundos: p.duracaoSegundos,
        aoProgredir: (pc) => setProgresso((atual) => ({ ...atual, [idEnvio]: pc })),
      });
      pendentesRef.current.delete(idEnvio);
      if (euId) dispatch({ tipo: 'MENSAGEM_NOVA', mensagem: salva, euId, aberta: true });
    } catch (e) {
      dispatch({ tipo: 'FALHOU', conversaId, idEnvio });
      throw e;
    } finally {
      setProgresso((atual) => {
        const { [idEnvio]: _fim, ...resto } = atual;
        return resto;
      });
    }
  }, [euId]);

  const enviarAnexo = useCallback(async (conversaId: number, arquivo: File, op: { legenda?: string;
    respondendo?: ChatMensagem | null; duracaoSegundos?: number | null } = {}) => {
    if (!euId || !user) return;
    if (estadoRef.current.temMaisNovas[conversaId]) await carregarMensagens(conversaId);
    const idEnvio = gerarIdEnvio();
    const categoria = categoriaDoArquivo(arquivo.name) ?? 'ARQUIVO';
    const legenda = op.legenda?.trim() || undefined;
    pendentesRef.current.set(idEnvio, { arquivo, legenda, duracaoSegundos: op.duracaoSegundos });
    const respondendo = op.respondendo;
    dispatch({
      tipo: 'ENVIANDO',
      mensagem: {
        id: -Date.now() - Math.floor(Math.random() * 1000),
        conversaId,
        remetenteId: euId,
        remetenteNome: user.nome,
        remetenteInativo: false,
        tipo: 'ANEXO',
        texto: legenda ?? null,
        enviadaEm: new Date().toISOString(),
        editadaEm: null,
        apagada: false,
        idEnvio,
        status: null,
        respostaA: respondendo
          ? { id: respondendo.id, remetenteId: respondendo.remetenteId, remetenteNome: respondendo.remetenteNome,
              texto: respondendo.texto, apagada: respondendo.apagada }
          : null,
        encaminhada: false,
        reacoes: [],
        anexo: {
          id: -1, nome: arquivo.name, tipo: arquivo.type, categoria, tamanho: arquivo.size, largura: null,
          altura: null, duracaoSegundos: op.duracaoSegundos ?? null, temMiniatura: false,
        },
        cliente: null,
        mencoes: [],
        estadoLocal: 'enviando',
        urlLocal: categoria === 'ARQUIVO' ? undefined : URL.createObjectURL(arquivo),
      },
    });
    await subirAnexo(conversaId, idEnvio, respondendo?.id);
  }, [euId, user, carregarMensagens, subirAnexo]);

  const reagir = useCallback(async (m: ChatMensagem, emoji: string) => {
    dispatch({ tipo: 'MENSAGEM_ATUALIZADA', mensagem: await chatApi.reagir(m.id, emoji) });
  }, []);

  const editar = useCallback(async (m: ChatMensagem, texto: string) => {
    dispatch({ tipo: 'MENSAGEM_ATUALIZADA', mensagem: await chatApi.editar(m.id, texto) });
  }, []);

  const apagar = useCallback(async (m: ChatMensagem) => {
    dispatch({ tipo: 'MENSAGEM_ATUALIZADA', mensagem: await chatApi.apagar(m.id) });
  }, []);

  const encaminhar = useCallback(async (m: ChatMensagem, conversaIds: number[]) => {
    const enviadas = await chatApi.encaminhar(m.id, conversaIds);
    if (euId) enviadas.forEach((e) => dispatch({ tipo: 'MENSAGEM_NOVA', mensagem: e, euId, aberta: true }));
  }, [euId]);

  const aplicarConversa = useCallback((c: ChatConversa) => dispatch({ tipo: 'CONVERSA', conversa: c }), []);
  const removerConversa = useCallback((conversaId: number) => {
    if (abertaRef.current.id === conversaId) setConversaAbertaId(null);
    dispatch({ tipo: 'CONVERSA_REMOVIDA', conversaId });
  }, []);

  const tentarDeNovo = useCallback(async (m: ChatMensagem) => {
    if (m.tipo === 'ANEXO' && m.idEnvio) {
      dispatch({ tipo: 'ENVIANDO', mensagem: { ...m, estadoLocal: 'enviando' } });
      await subirAnexo(m.conversaId, m.idEnvio, m.respostaA?.id);
      return;
    }
    if (!m.idEnvio || !m.texto) return;
    dispatch({ tipo: 'ENVIANDO', mensagem: { ...m, estadoLocal: 'enviando' } });
    // Mesmo idEnvio: se a primeira tentativa chegou a gravar, o servidor devolve a mesma mensagem.
    await mandar(m.conversaId, m.texto, m.idEnvio, m.respostaA?.id, m.cliente?.id, m.mencoes);
  }, [mandar, subirAnexo]);

  const avisarDigitando = useCallback((conversaId: number) => {
    const agora = Date.now();
    if ((ultimoDigitandoRef.current[conversaId] ?? 0) + INTERVALO_DIGITANDO_MS > agora) return;
    ultimoDigitandoRef.current[conversaId] = agora;
    socketRef.current?.digitando(conversaId);
  }, []);

  const atualizarPresenca = useCallback(async (p: Partial<Pick<MinhaPresenca, 'status' | 'frase' | 'ocultarVistoPorUltimo' | 'somAtivo'>>) => {
    const atual = minhaPresenca;
    if (!atual) return;
    const nova = await chatApi.atualizarPresenca({
      status: p.status ?? atual.status,
      frase: p.frase !== undefined ? p.frase : atual.frase,
      ocultarVistoPorUltimo: p.ocultarVistoPorUltimo ?? atual.ocultarVistoPorUltimo,
      somAtivo: p.somAtivo ?? atual.somAtivo,
    });
    setMinhaPresenca(nova);
    if (p.ocultarVistoPorUltimo !== undefined && p.ocultarVistoPorUltimo !== atual.ocultarVistoPorUltimo) {
      // Quem esconde o próprio visto deixa de ver o dos outros: busca as presenças de novo.
      void recarregar();
    }
  }, [minhaPresenca, recarregar]);

  const valor = useMemo<ChatContextType>(() => ({
    habilitado,
    estado,
    usuarios,
    minhaPresenca,
    conexao,
    carregando,
    erro,
    naoLidas: totalNaoLidas(estado),
    painelAberto,
    conversaAbertaId,
    setPainelAberto,
    abrirConversa,
    fecharConversa,
    conversarCom,
    carregarMensagens,
    carregarAntigas,
    enviar,
    enviarAnexo,
    progresso,
    reagir,
    editar,
    apagar,
    encaminhar,
    irParaMensagem,
    carregarNovas,
    alvo,
    aplicarConversa,
    removerConversa,
    tentarDeNovo,
    marcarLida,
    avisarDigitando,
    atualizarPresenca,
    recarregar,
    preferencias,
    limparConversa,
    fixarMensagem,
    favoritas,
    favoritar,
    permissaoAvisos: avisos.permissao,
    pedirPermissaoAvisos: avisos.pedirPermissao,
  }), [avisos.permissao, avisos.pedirPermissao, preferencias, limparConversa, fixarMensagem, favoritas, favoritar, habilitado, estado, usuarios, minhaPresenca, conexao, carregando, erro, painelAberto, conversaAbertaId,
    abrirConversa, fecharConversa, conversarCom, carregarMensagens, carregarAntigas, enviar, enviarAnexo, progresso, reagir, editar, apagar,
    encaminhar, irParaMensagem, carregarNovas, alvo, aplicarConversa, removerConversa, tentarDeNovo, marcarLida,
    avisarDigitando, atualizarPresenca, recarregar]);

  return <ChatContext.Provider value={valor}>{children}</ChatContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useChat(): ChatContextType {
  const ctx = useContext(ChatContext);
  if (!ctx) throw new Error('useChat precisa estar dentro de ChatProvider');
  return ctx;
}
