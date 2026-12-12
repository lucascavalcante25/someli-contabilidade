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
} from '@/lib/chat';
import {
  chatReducer,
  estadoInicial,
  totalNaoLidas,
  type ChatConversa,
  type ChatEstado,
  type ChatMensagem,
  type ChatPresenca,
  type StatusEntrega,
} from '@/lib/chatEstado';
import { criarChatSocket, type ChatSocket, type EstadoConexao, type EventoChat } from '@/lib/chatSocket';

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
  enviar: (conversaId: number, texto: string) => Promise<void>;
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

  const socketRef = useRef<ChatSocket | null>(null);
  const estadoRef = useRef(estado);
  estadoRef.current = estado;
  const abertaRef = useRef<{ id: number | null; painel: boolean }>({ id: null, painel: false });
  abertaRef.current = { id: conversaAbertaId, painel: painelAberto };
  const ultimoDigitandoRef = useRef<Record<number, number>>({});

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
      const [conversas, pessoas, presenca] = await Promise.all([
        chatApi.conversas(),
        chatApi.usuarios(),
        chatApi.minhaPresenca(),
      ]);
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
        if (m.remetenteId !== euId) {
          socketRef.current?.entregue([m.id]);
          if (aberta) chatApi.marcarLida(m.conversaId, m.id).catch(() => undefined);
        }
        break;
      }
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

  const mandar = useCallback(async (conversaId: number, texto: string, idEnvio: string) => {
    try {
      const salva = await chatApi.enviar(conversaId, texto, idEnvio);
      if (euId) dispatch({ tipo: 'MENSAGEM_NOVA', mensagem: salva, euId, aberta: true });
    } catch (e) {
      dispatch({ tipo: 'FALHOU', conversaId, idEnvio });
      throw e;
    }
  }, [euId]);

  const enviar = useCallback(async (conversaId: number, texto: string) => {
    if (!euId || !user) return;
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
        estadoLocal: 'enviando',
      },
    });
    await mandar(conversaId, texto, idEnvio);
  }, [euId, user, mandar]);

  const tentarDeNovo = useCallback(async (m: ChatMensagem) => {
    if (!m.idEnvio || !m.texto) return;
    dispatch({ tipo: 'ENVIANDO', mensagem: { ...m, estadoLocal: 'enviando' } });
    // Mesmo idEnvio: se a primeira tentativa chegou a gravar, o servidor devolve a mesma mensagem.
    await mandar(m.conversaId, m.texto, m.idEnvio);
  }, [mandar]);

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
    tentarDeNovo,
    marcarLida,
    avisarDigitando,
    atualizarPresenca,
    recarregar,
  }), [habilitado, estado, usuarios, minhaPresenca, conexao, carregando, erro, painelAberto, conversaAbertaId,
    abrirConversa, fecharConversa, conversarCom, carregarMensagens, carregarAntigas, enviar, tentarDeNovo, marcarLida,
    avisarDigitando, atualizarPresenca, recarregar]);

  return <ChatContext.Provider value={valor}>{children}</ChatContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useChat(): ChatContextType {
  const ctx = useContext(ChatContext);
  if (!ctx) throw new Error('useChat precisa estar dentro de ChatProvider');
  return ctx;
}
