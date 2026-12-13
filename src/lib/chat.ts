import { API_BASE_URL } from '@/lib/api';
import type { ClienteCitavel } from '@/lib/chatClientes';
import { apiFetch } from '@/lib/http';
import type { ChatConversa, ChatMensagem, ChatPreferencias, ChatPresenca } from '@/lib/chatEstado';

/** Escritório no Brasil: horários do chat sempre no fuso de Brasília. */
const FUSO = 'America/Sao_Paulo';

export interface ChatUsuario {
  id: number;
  nome: string;
  temFoto: boolean;
  inativo: boolean;
  presenca: ChatPresenca;
}

export type StatusEscolhido = 'DISPONIVEL' | 'OCUPADO' | 'AUSENTE' | 'INVISIVEL';

export interface MinhaPresenca {
  status: StatusEscolhido;
  frase: string | null;
  ocultarVistoPorUltimo: boolean;
  somAtivo: boolean;
  ausenteAposMinutos: number;
}

// ------------------------------------------------------------------ erros

export type TipoErroChat = 'rede' | 'permissao' | 'limite' | 'validacao' | 'servidor';

export interface ErroChat {
  tipo: TipoErroChat;
  mensagem: string;
}

/** Erro HTTP do chat, com a mensagem do backend. */
export class ChatHttpErro extends Error {
  constructor(public status: number, public mensagem: string) {
    super(mensagem);
  }
}

/** Separa falta de conexão (tentar de novo) de falta de permissão (não adianta tentar). */
export function classificarErroChat(e: unknown): ErroChat {
  const status = typeof e === 'object' && e !== null && 'status' in e ? Number((e as { status: unknown }).status) : NaN;
  const msg = typeof e === 'object' && e !== null && 'mensagem' in e ? String((e as { mensagem: unknown }).mensagem ?? '') : '';
  if (Number.isNaN(status)) {
    return { tipo: 'rede', mensagem: 'Sem conexão com o servidor. Confira a internet e tente de novo.' };
  }
  if (status === 401 || status === 403) {
    return { tipo: 'permissao', mensagem: msg || 'Você não tem permissão para isso.' };
  }
  if (status === 429) {
    return { tipo: 'limite', mensagem: msg || 'Muitas mensagens em pouco tempo. Espere um minuto.' };
  }
  if (status === 400 || status === 409) {
    return { tipo: 'validacao', mensagem: msg || 'Confira o que foi digitado.' };
  }
  return { tipo: 'servidor', mensagem: msg || 'O servidor não conseguiu atender agora. Tente de novo.' };
}

async function chamar<T>(caminho: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers ?? {});
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  // manterNo403: falta de permissão no chat aparece na tela, não derruba a sessão.
  const res = await apiFetch(`${API_BASE_URL}${caminho}`, { ...init, headers }, { manterNo403: true });
  if (!res.ok) {
    let mensagem = '';
    try {
      const corpo = await res.json();
      mensagem = typeof corpo?.message === 'string' ? corpo.message : '';
    } catch {
      /* corpo vazio */
    }
    throw new ChatHttpErro(res.status, mensagem);
  }
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

// ------------------------------------------------------------------ API

export const chatApi = {
  usuarios: () => chamar<ChatUsuario[]>('/chat/usuarios'),
  minhaPresenca: () => chamar<MinhaPresenca>('/chat/presenca/me'),
  atualizarPresenca: (p: Pick<MinhaPresenca, 'status' | 'frase' | 'ocultarVistoPorUltimo' | 'somAtivo'>) =>
    chamar<MinhaPresenca>('/chat/presenca/me', { method: 'PUT', body: JSON.stringify(p) }),
  conversas: () => chamar<ChatConversa[]>('/chat/conversas'),
  abrirDireta: (usuarioId: number) =>
    chamar<ChatConversa>('/chat/conversas/diretas', { method: 'POST', body: JSON.stringify({ usuarioId }) }),
  mensagens: (conversaId: number, params: { antesDe?: number; depoisDe?: number; limite?: number } = {}) => {
    const q = new URLSearchParams();
    if (params.antesDe) q.set('antesDe', String(params.antesDe));
    if (params.depoisDe) q.set('depoisDe', String(params.depoisDe));
    q.set('limite', String(params.limite ?? TAMANHO_PAGINA));
    return chamar<ChatMensagem[]>(`/chat/conversas/${conversaId}/mensagens?${q.toString()}`);
  },
  enviar: (conversaId: number, texto: string, idEnvio: string, respostaAId?: number | null, clienteId?: number | null,
    mencoes?: number[]) =>
    chamar<ChatMensagem>(`/chat/conversas/${conversaId}/mensagens`, {
      method: 'POST',
      body: JSON.stringify({ texto, idEnvio, respostaAId: respostaAId ?? null, clienteId: clienteId ?? null,
        mencoes: mencoes?.length ? mencoes : null }),
    }),
  /** Silenciar, fixar e arquivar: só muda o que vier. */
  preferencias: (conversaId: number, p: { silenciar?: OpcaoSilenciar; fixada?: boolean; arquivada?: boolean }) =>
    chamar<ChatPreferencias>(`/chat/conversas/${conversaId}/preferencias`, { method: 'PUT', body: JSON.stringify(p) }),
  /** null desafixa. */
  /** Só para mim: limpar esconde o histórico; apagar também tira da lista. */
  limparConversa: (conversaId: number, apagar: boolean) =>
    chamar<void>(`/chat/conversas/${conversaId}/${apagar ? 'apagar' : 'limpar'}`, { method: 'POST' }),
  fixarMensagem: (conversaId: number, mensagemId: number | null) =>
    chamar<void>(`/chat/conversas/${conversaId}/mensagem-fixada`, { method: 'PUT', body: JSON.stringify({ mensagemId }) }),
  favoritar: (mensagemId: number) =>
    chamar<{ favorita: boolean }>(`/chat/mensagens/${mensagemId}/favorita`, { method: 'POST' }),
  favoritas: () => chamar<ChatMensagem[]>('/chat/favoritas'),
  idsFavoritas: () => chamar<number[]>('/chat/favoritas/ids'),
  /** null quando a página não tem prévia (204). */
  previaLink: (url: string) =>
    chamar<ChatPreviaLink | undefined>(`/chat/previa-link?url=${encodeURIComponent(url)}`).then((r) => r ?? null),
  /** Clientes na alçada de quem pede, para citar com #. */
  clientesParaCitar: () => chamar<ClienteCitavel[]>('/clientes'),
  /** "Conversas" da ficha do cliente. */
  conversasDoCliente: (clienteId: number) => chamar<ChatMensagem[]>(`/chat/clientes/${clienteId}/mensagens`),
  enviarDocumento: (conversaId: number, documentoId: number, idEnvio: string, legenda?: string) =>
    chamar<ChatMensagem>(`/chat/conversas/${conversaId}/documentos`, {
      method: 'POST',
      body: JSON.stringify({ documentoId, idEnvio, legenda: legenda || null }),
    }),
  mensagensAoRedor: (conversaId: number, mensagemId: number) =>
    chamar<ChatMensagem[]>(`/chat/conversas/${conversaId}/mensagens?aoRedorDe=${mensagemId}`),
  buscar: (termo: string, conversaId?: number) => {
    const q = new URLSearchParams({ q: termo });
    if (conversaId) q.set('conversaId', String(conversaId));
    return chamar<ChatMensagem[]>(`/chat/busca?${q.toString()}`);
  },
  reagir: (mensagemId: number, emoji: string) =>
    chamar<ChatMensagem>(`/chat/mensagens/${mensagemId}/reacoes`, { method: 'POST', body: JSON.stringify({ emoji }) }),
  editar: (mensagemId: number, texto: string) =>
    chamar<ChatMensagem>(`/chat/mensagens/${mensagemId}`, { method: 'PUT', body: JSON.stringify({ texto }) }),
  apagar: (mensagemId: number) => chamar<ChatMensagem>(`/chat/mensagens/${mensagemId}`, { method: 'DELETE' }),
  encaminhar: (mensagemId: number, conversaIds: number[]) =>
    chamar<ChatMensagem[]>(`/chat/mensagens/${mensagemId}/encaminhar`, {
      method: 'POST',
      body: JSON.stringify({ conversaIds }),
    }),
  criarGrupo: (nome: string, participantes: number[]) =>
    chamar<ChatConversa>('/chat/grupos', { method: 'POST', body: JSON.stringify({ nome, participantes }) }),
  renomearGrupo: (id: number, nome: string) =>
    chamar<ChatConversa>(`/chat/grupos/${id}`, { method: 'PUT', body: JSON.stringify({ nome }) }),
  adicionarAoGrupo: (id: number, usuarioIds: number[]) =>
    chamar<ChatConversa>(`/chat/grupos/${id}/participantes`, { method: 'POST', body: JSON.stringify({ usuarioIds }) }),
  removerDoGrupo: (id: number, usuarioId: number) =>
    chamar<ChatConversa>(`/chat/grupos/${id}/participantes/${usuarioId}`, { method: 'DELETE' }),
  sairDoGrupo: (id: number) => chamar<void>(`/chat/grupos/${id}/sair`, { method: 'POST' }),
  marcarLida: (conversaId: number, ateMensagemId: number) =>
    chamar<void>(`/chat/conversas/${conversaId}/leitura`, { method: 'POST', body: JSON.stringify({ ateMensagemId }) }),
  marcarEntregues: (mensagemIds: number[]) =>
    chamar<void>('/chat/mensagens/entregues', { method: 'POST', body: JSON.stringify({ mensagemIds }) }),
};

export const TAMANHO_PAGINA = 30;

export type OpcaoSilenciar = 'OITO_HORAS' | 'UMA_SEMANA' | 'SEMPRE' | 'NAO';

export interface ChatPreviaLink {
  url: string;
  titulo: string;
  descricao: string | null;
  site: string;
}

export function gerarIdEnvio(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) return crypto.randomUUID();
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
}

/** ws(s)://host/ws a partir do endereço da API. */
export function urlDoSocket(apiBase: string): string {
  return `${apiBase.replace(/\/+$/, '').replace(/^http/, 'ws')}/ws`;
}

// ------------------------------------------------------------------ datas

function partesData(d: Date) {
  const f = new Intl.DateTimeFormat('pt-BR', {
    timeZone: FUSO,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(d);
  const get = (t: string) => f.find((p) => p.type === t)?.value ?? '';
  return { dia: get('day'), mes: get('month'), ano: get('year'), hora: `${get('hour')}:${get('minute')}` };
}

function chaveDia(d: Date) {
  const p = partesData(d);
  return `${p.ano}-${p.mes}-${p.dia}`;
}

function diasAtras(iso: string, agora: Date): number {
  const [a1, m1, d1] = chaveDia(new Date(iso)).split('-').map(Number);
  const [a2, m2, d2] = chaveDia(agora).split('-').map(Number);
  return Math.round((Date.UTC(a2, m2 - 1, d2) - Date.UTC(a1, m1 - 1, d1)) / 86_400_000);
}

export function horaCurta(iso: string): string {
  return partesData(new Date(iso)).hora;
}

/** "Hoje", "Ontem" ou dd/mm (dd/mm/aaaa em outro ano). */
export function rotuloData(iso: string, agora: Date = new Date()): string {
  const dias = diasAtras(iso, agora);
  if (dias === 0) return 'Hoje';
  if (dias === 1) return 'Ontem';
  const p = partesData(new Date(iso));
  return p.ano === partesData(agora).ano ? `${p.dia}/${p.mes}` : `${p.dia}/${p.mes}/${p.ano}`;
}

/** Hora para a lista de conversas: HH:mm hoje, "Ontem" ou dd/mm. */
export function horaDaLista(iso: string | null, agora: Date = new Date()): string {
  if (!iso) return '';
  return diasAtras(iso, agora) === 0 ? horaCurta(iso) : rotuloData(iso, agora);
}

export const ROTULO_STATUS: Record<string, string> = {
  DISPONIVEL: 'Disponível',
  OCUPADO: 'Ocupado',
  AUSENTE: 'Ausente',
  INVISIVEL: 'Invisível',
  OFFLINE: 'Offline',
};

export function textoPresenca(p: ChatPresenca | undefined, agora: Date = new Date()): string {
  if (!p) return '';
  if (p.online) return p.status === 'DISPONIVEL' ? 'Online agora' : ROTULO_STATUS[p.status] ?? 'Online agora';
  if (!p.vistoPorUltimo) return 'Offline';
  const dias = diasAtras(p.vistoPorUltimo, agora);
  const hora = horaCurta(p.vistoPorUltimo);
  if (dias === 0) return `Visto por último hoje às ${hora}`;
  if (dias === 1) return `Visto por último ontem às ${hora}`;
  return `Visto por último em ${rotuloData(p.vistoPorUltimo, agora)} às ${hora}`;
}

export function agruparPorData<T extends { enviadaEm: string }>(itens: T[], agora: Date = new Date()) {
  const grupos: { chave: string; rotulo: string; itens: T[] }[] = [];
  for (const item of itens) {
    const chave = chaveDia(new Date(item.enviadaEm));
    const ultimo = grupos[grupos.length - 1];
    if (ultimo && ultimo.chave === chave) ultimo.itens.push(item);
    else grupos.push({ chave, rotulo: rotuloData(item.enviadaEm, agora), itens: [item] });
  }
  return grupos;
}

// ------------------------------------------------------------------ avatar

const CORES = [
  '#2563eb', '#16a34a', '#db2777', '#ea580c', '#7c3aed', '#0891b2',
  '#ca8a04', '#dc2626', '#4f46e5', '#059669', '#9333ea', '#0d9488',
];

/** Cor fixa por usuário (mesma pessoa, mesma cor em qualquer tela). */
export function corDoUsuario(id: number | undefined): string {
  if (!id) return CORES[0];
  return CORES[Math.abs(id) % CORES.length];
}

export function iniciais(nome: string | undefined | null): string {
  const partes = (nome ?? '').trim().split(/\s+/).filter(Boolean);
  if (partes.length === 0) return '?';
  if (partes.length === 1) return partes[0][0].toUpperCase();
  return (partes[0][0] + partes[partes.length - 1][0]).toUpperCase();
}

export function nomeExibido(nome: string, inativo: boolean): string {
  return inativo ? `${nome} (inativo)` : nome;
}

// ------------------------------------------------------------------ texto

export type ParteTexto = { tipo: 'texto'; valor: string } | { tipo: 'link'; valor: string; href: string };

const REGEX_LINK = /\b(https?:\/\/[^\s<>"']+|www\.[^\s<>"']+)/gi;

/** Divide o texto em trechos e links clicáveis (só http, https e www; nunca javascript:). */
export function partesComLinks(texto: string): ParteTexto[] {
  const partes: ParteTexto[] = [];
  let ultimo = 0;
  for (const m of texto.matchAll(REGEX_LINK)) {
    let link = m[0];
    // Pontuação no fim da frase não faz parte do link.
    const sobra = link.match(/[.,;:!?)\]]+$/);
    if (sobra) link = link.slice(0, -sobra[0].length);
    const inicio = m.index ?? 0;
    if (inicio > ultimo) partes.push({ tipo: 'texto', valor: texto.slice(ultimo, inicio) });
    partes.push({ tipo: 'link', valor: link, href: link.toLowerCase().startsWith('www.') ? `https://${link}` : link });
    ultimo = inicio + link.length;
  }
  if (ultimo < texto.length) partes.push({ tipo: 'texto', valor: texto.slice(ultimo) });
  return partes.length ? partes : [{ tipo: 'texto', valor: texto }];
}

// ------------------------------------------------------------------ ações

/** Mesmo prazo do backend (app.chat.editar-ate-minutos, padrão 15). */
export const EDITAR_ATE_MINUTOS = 15;

export function podeEditar(
  m: { remetenteId: number; tipo: string; apagada: boolean; id: number; enviadaEm: string },
  euId: number | undefined,
  agora: Date = new Date(),
): boolean {
  if (m.remetenteId !== euId || m.tipo !== 'TEXTO' || m.apagada || m.id < 0) return false;
  return agora.getTime() - Date.parse(m.enviadaEm) <= EDITAR_ATE_MINUTOS * 60_000;
}

// ------------------------------------------------------------------ prévia de link

const previasGuardadas = new Map<string, Promise<ChatPreviaLink | null>>();

/** Mesma URL só é pedida uma vez por sessão; erro (limite, rede) vira "sem prévia" e pode tentar de novo depois. */
export function previaLinkComCache(url: string): Promise<ChatPreviaLink | null> {
  const guardada = previasGuardadas.get(url);
  if (guardada) return guardada;
  const pedido = chatApi.previaLink(url).catch(() => {
    previasGuardadas.delete(url);
    return null;
  });
  if (previasGuardadas.size > 300) previasGuardadas.clear();
  previasGuardadas.set(url, pedido);
  return pedido;
}
