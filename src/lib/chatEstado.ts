import { rotuloAnexo, type ChatAnexo } from './chatAnexos';
/** Estado do chat no navegador: funções puras, testadas sem React. */

export type StatusVisivel = 'DISPONIVEL' | 'OCUPADO' | 'AUSENTE' | 'OFFLINE';
export type StatusEntrega = 'ENVIADA' | 'ENTREGUE' | 'LIDA';

export interface ChatPresenca {
  usuarioId: number;
  status: StatusVisivel;
  frase: string | null;
  online: boolean;
  vistoPorUltimo: string | null;
}

export interface ChatParticipante {
  usuarioId: number;
  nome: string;
  temFoto: boolean;
  inativo: boolean;
  papel: string;
}

export interface ChatReacao {
  emoji: string;
  usuarioIds: number[];
}

export interface ChatResposta {
  id: number;
  remetenteId: number;
  remetenteNome: string;
  texto: string | null;
  apagada: boolean;
}

export interface ChatClienteRef {
  id: number;
  nome: string;
}

export interface ChatMensagem {
  id: number;
  conversaId: number;
  remetenteId: number;
  remetenteNome: string;
  remetenteInativo: boolean;
  tipo: string;
  texto: string | null;
  enviadaEm: string;
  editadaEm: string | null;
  apagada: boolean;
  idEnvio: string | null;
  /** Só nas minhas mensagens: ✓ ENVIADA, ✓✓ ENTREGUE, ✓✓ azul LIDA. */
  status: StatusEntrega | null;
  respostaA: ChatResposta | null;
  encaminhada: boolean;
  reacoes: ChatReacao[];
  /** Só em mensagens do tipo ANEXO; null se o arquivo foi apagado pelo tempo de guarda. */
  anexo: ChatAnexo | null;
  /** Cliente citado com # ou dono do documento enviado da aba Docs. */
  cliente: ChatClienteRef | null;
  /** Ids das pessoas mencionadas com @. */
  mencoes: number[];
  /** Só no navegador: mensagem ainda não confirmada pelo servidor. */
  estadoLocal?: 'enviando' | 'falhou';
  /** Só no navegador: endereço local do arquivo enquanto ele sobe (mostra a foto/áudio na hora). */
  urlLocal?: string;
}

export interface ChatConversa {
  id: number;
  tipo: 'DIRETA' | 'GRUPO';
  nome: string | null;
  setor: string | null;
  temFoto: boolean;
  participantes: ChatParticipante[];
  ultimaMensagem: ChatMensagem | null;
  naoLidas: number;
  primeiraNaoLidaId: number | null;
  silenciadoAte: string | null;
  ultimaMensagemEm: string | null;
  /** Fixada no topo da minha lista (só para mim). */
  fixada: boolean;
  /** Arquivada por mim: sai da lista principal. */
  arquivada: boolean;
  /** Mensagem fixada no topo da conversa (para todos). */
  mensagemFixada: ChatResposta | null;
}

export interface ChatPreferencias {
  conversaId: number;
  silenciadoAte: string | null;
  fixada: boolean;
  arquivada: boolean;
}

export interface Digitando {
  usuarioId: number;
  nome: string;
  ate: number;
}

export interface ChatEstado {
  conversas: Record<number, ChatConversa>;
  ordem: number[];
  mensagens: Record<number, ChatMensagem[]>;
  temMais: Record<number, boolean>;
  /** Depois de saltar para uma mensagem antiga: há mensagens mais novas ainda não carregadas. */
  temMaisNovas: Record<number, boolean>;
  presencas: Record<number, ChatPresenca>;
  digitando: Record<number, Digitando | undefined>;
}

export const estadoInicial: ChatEstado = {
  conversas: {},
  ordem: [],
  mensagens: {},
  temMais: {},
  temMaisNovas: {},
  presencas: {},
  digitando: {},
};

export type ChatAcao =
  | { tipo: 'CONVERSAS'; conversas: ChatConversa[] }
  | { tipo: 'CONVERSA'; conversa: ChatConversa }
  | { tipo: 'MENSAGENS'; conversaId: number; mensagens: ChatMensagem[]; modo: 'recentes' | 'antigas' | 'novas' | 'contexto'; temMais: boolean; temMaisNovas?: boolean }
  | { tipo: 'MENSAGEM_ATUALIZADA'; mensagem: ChatMensagem }
  | { tipo: 'CONVERSA_REMOVIDA'; conversaId: number }
  | { tipo: 'CONVERSA_LIMPA'; conversaId: number; apagada: boolean }
  | { tipo: 'PREFERENCIAS'; preferencias: ChatPreferencias }
  | { tipo: 'ENVIANDO'; mensagem: ChatMensagem }
  | { tipo: 'FALHOU'; conversaId: number; idEnvio: string }
  | { tipo: 'MENSAGEM_NOVA'; mensagem: ChatMensagem; euId: number; aberta: boolean }
  | { tipo: 'RECIBOS'; conversaId: number; itens: { mensagemId: number; status: StatusEntrega }[] }
  | { tipo: 'LEITURA'; conversaId: number }
  | { tipo: 'PRESENCA'; presenca: ChatPresenca }
  | { tipo: 'PRESENCAS'; presencas: ChatPresenca[] }
  | { tipo: 'DIGITANDO'; conversaId: number; usuarioId: number; nome: string; ate: number }
  | { tipo: 'PAROU_DIGITAR'; conversaId: number }
  | { tipo: 'LIMPAR' };

const PESO: Record<StatusEntrega, number> = { ENVIADA: 1, ENTREGUE: 2, LIDA: 3 };

function ordenar(conversas: Record<number, ChatConversa>): number[] {
  return Object.values(conversas)
    .sort((a, b) => {
      if (!!a.fixada !== !!b.fixada) return a.fixada ? -1 : 1;
      const ta = a.ultimaMensagemEm ? Date.parse(a.ultimaMensagemEm) : 0;
      const tb = b.ultimaMensagemEm ? Date.parse(b.ultimaMensagemEm) : 0;
      return tb - ta || b.id - a.id;
    })
    .map((c) => c.id);
}

/** Junta mensagens sem duplicar (por id ou pelo idEnvio da otimista) e ordena por id. */
function mesclar(atuais: ChatMensagem[], novas: ChatMensagem[]): ChatMensagem[] {
  const lista = [...atuais];
  for (const nova of novas) {
    const i = lista.findIndex((m) => m.id === nova.id || (!!nova.idEnvio && m.idEnvio === nova.idEnvio));
    if (i >= 0) {
      const antiga = lista[i];
      const status =
        antiga.status && nova.status && PESO[antiga.status] > PESO[nova.status] ? antiga.status : nova.status;
      lista[i] = { ...nova, status, estadoLocal: nova.estadoLocal };
    } else {
      lista.push(nova);
    }
  }
  // Otimistas (id negativo) ficam no fim, na ordem em que foram escritas.
  return lista.sort((a, b) => {
    if (a.id < 0 && b.id < 0) return b.id - a.id;
    if (a.id < 0) return 1;
    if (b.id < 0) return -1;
    return a.id - b.id;
  });
}

export function chatReducer(s: ChatEstado, a: ChatAcao): ChatEstado {
  switch (a.tipo) {
    case 'CONVERSAS': {
      const conversas: Record<number, ChatConversa> = {};
      for (const c of a.conversas) conversas[c.id] = c;
      return { ...s, conversas, ordem: ordenar(conversas) };
    }
    case 'CONVERSA': {
      const existente = s.conversas[a.conversa.id];
      const conversa = existente ? { ...a.conversa, ...pickDefinidos(existente, a.conversa) } : a.conversa;
      const conversas = { ...s.conversas, [a.conversa.id]: conversa };
      return { ...s, conversas, ordem: ordenar(conversas) };
    }
    case 'MENSAGENS': {
      const atuais = s.mensagens[a.conversaId] ?? [];
      const saltou = s.temMaisNovas[a.conversaId] ?? false;
      const substituir = a.modo === 'contexto' || (a.modo === 'recentes' && (atuais.length === 0 || saltou));
      const lista = substituir ? mesclar([], a.mensagens) : mesclar(atuais, a.mensagens);
      const temMais = a.modo === 'novas' ? s.temMais : { ...s.temMais, [a.conversaId]: a.temMais };
      let temMaisNovas = s.temMaisNovas;
      if (a.modo === 'contexto') temMaisNovas = { ...s.temMaisNovas, [a.conversaId]: !!a.temMaisNovas };
      else if (a.modo === 'recentes') temMaisNovas = { ...s.temMaisNovas, [a.conversaId]: false };
      else if (a.modo === 'novas' && saltou) temMaisNovas = { ...s.temMaisNovas, [a.conversaId]: a.temMais };
      return { ...s, mensagens: { ...s.mensagens, [a.conversaId]: lista }, temMais, temMaisNovas };
    }
    case 'MENSAGEM_ATUALIZADA': {
      const m = a.mensagem;
      const atuais = s.mensagens[m.conversaId];
      const trocar = (x: ChatMensagem): ChatMensagem =>
        x.id === m.id ? { ...m, status: x.status ?? m.status, estadoLocal: x.estadoLocal } : x;
      const mensagens = atuais ? { ...s.mensagens, [m.conversaId]: atuais.map(trocar) } : s.mensagens;
      const conversa = s.conversas[m.conversaId];
      if (!conversa) return { ...s, mensagens };
      let nova = conversa;
      if (conversa.ultimaMensagem?.id === m.id) nova = { ...nova, ultimaMensagem: trocar(conversa.ultimaMensagem) };
      if (conversa.mensagemFixada?.id === m.id) {
        // Apagada sai do topo; editada atualiza o texto do topo.
        nova = { ...nova, mensagemFixada: m.apagada ? null : { ...conversa.mensagemFixada, texto: m.texto ?? conversa.mensagemFixada.texto } };
      }
      const conversas = nova === conversa ? s.conversas : { ...s.conversas, [m.conversaId]: nova };
      return { ...s, mensagens, conversas };
    }
    case 'PREFERENCIAS': {
      const { conversaId, ...resto } = a.preferencias;
      const atual = s.conversas[conversaId];
      if (!atual) return s;
      const conversas = { ...s.conversas, [conversaId]: { ...atual, ...resto } };
      return { ...s, conversas, ordem: ordenar(conversas) };
    }
    case 'CONVERSA_LIMPA': {
      // Só para mim: apagar tira da lista (volta quando chegar mensagem nova); limpar esvazia o histórico.
      if (a.apagada) return chatReducer(s, { tipo: 'CONVERSA_REMOVIDA', conversaId: a.conversaId });
      const conversa = s.conversas[a.conversaId];
      const conversas = conversa
        ? { ...s.conversas, [a.conversaId]: { ...conversa, ultimaMensagem: null, naoLidas: 0, primeiraNaoLidaId: null, mensagemFixada: null } }
        : s.conversas;
      return {
        ...s,
        conversas,
        mensagens: { ...s.mensagens, [a.conversaId]: [] },
        temMais: { ...s.temMais, [a.conversaId]: false },
        temMaisNovas: { ...s.temMaisNovas, [a.conversaId]: false },
      };
    }
    case 'CONVERSA_REMOVIDA': {
      const conversas = { ...s.conversas };
      delete conversas[a.conversaId];
      const mensagens = { ...s.mensagens };
      delete mensagens[a.conversaId];
      return { ...s, conversas, mensagens, ordem: ordenar(conversas) };
    }
    case 'ENVIANDO': {
      const atuais = s.mensagens[a.mensagem.conversaId] ?? [];
      return { ...s, mensagens: { ...s.mensagens, [a.mensagem.conversaId]: mesclar(atuais, [a.mensagem]) } };
    }
    case 'FALHOU': {
      const atuais = s.mensagens[a.conversaId] ?? [];
      return {
        ...s,
        mensagens: {
          ...s.mensagens,
          [a.conversaId]: atuais.map((m) => (m.idEnvio === a.idEnvio && m.id < 0 ? { ...m, estadoLocal: 'falhou' } : m)),
        },
      };
    }
    case 'MENSAGEM_NOVA': {
      const m = a.mensagem;
      const atuais = s.mensagens[m.conversaId];
      const jaTinha = atuais?.some((x) => x.id === m.id) ?? false;
      // Com um buraco depois de um salto, a mensagem nova só entra quando o fim for carregado.
      const noBuraco = s.temMaisNovas[m.conversaId] ?? false;
      const mensagens = atuais && !noBuraco ? { ...s.mensagens, [m.conversaId]: mesclar(atuais, [m]) } : s.mensagens;
      const conversa = s.conversas[m.conversaId];
      if (!conversa) return { ...s, mensagens };
      const deOutro = m.remetenteId !== a.euId;
      const somar = deOutro && !a.aberta && !jaTinha;
      const atualizada: ChatConversa = {
        ...conversa,
        ultimaMensagem: m,
        ultimaMensagemEm: m.enviadaEm,
        naoLidas: somar ? conversa.naoLidas + 1 : conversa.naoLidas,
        primeiraNaoLidaId: somar ? conversa.primeiraNaoLidaId ?? m.id : conversa.primeiraNaoLidaId,
      };
      const conversas = { ...s.conversas, [m.conversaId]: atualizada };
      const digitando = deOutro ? { ...s.digitando, [m.conversaId]: undefined } : s.digitando;
      return { ...s, mensagens, conversas, ordem: ordenar(conversas), digitando };
    }
    case 'RECIBOS': {
      const status = new Map(a.itens.map((i) => [i.mensagemId, i.status]));
      const atuais = s.mensagens[a.conversaId];
      const mensagens = atuais
        ? {
            ...s.mensagens,
            [a.conversaId]: atuais.map((m) => {
              const novo = status.get(m.id);
              if (!novo || (m.status && PESO[m.status] >= PESO[novo])) return m;
              return { ...m, status: novo };
            }),
          }
        : s.mensagens;
      const conversa = s.conversas[a.conversaId];
      let conversas = s.conversas;
      if (conversa?.ultimaMensagem && status.has(conversa.ultimaMensagem.id)) {
        const u = conversa.ultimaMensagem;
        const novo = status.get(u.id)!;
        if (!u.status || PESO[novo] > PESO[u.status]) {
          conversas = { ...s.conversas, [a.conversaId]: { ...conversa, ultimaMensagem: { ...u, status: novo } } };
        }
      }
      return { ...s, mensagens, conversas };
    }
    case 'LEITURA': {
      const conversa = s.conversas[a.conversaId];
      if (!conversa) return s;
      return { ...s, conversas: { ...s.conversas, [a.conversaId]: { ...conversa, naoLidas: 0, primeiraNaoLidaId: null } } };
    }
    case 'PRESENCA':
      return { ...s, presencas: { ...s.presencas, [a.presenca.usuarioId]: a.presenca } };
    case 'PRESENCAS': {
      const presencas = { ...s.presencas };
      for (const p of a.presencas) presencas[p.usuarioId] = p;
      return { ...s, presencas };
    }
    case 'DIGITANDO':
      return { ...s, digitando: { ...s.digitando, [a.conversaId]: { usuarioId: a.usuarioId, nome: a.nome, ate: a.ate } } };
    case 'PAROU_DIGITAR':
      return { ...s, digitando: { ...s.digitando, [a.conversaId]: undefined } };
    case 'LIMPAR':
      return estadoInicial;
    default:
      return s;
  }
}

/** Ao reabrir uma conversa já conhecida, mantém contador e última mensagem que o servidor não mandou. */
function pickDefinidos(existente: ChatConversa, nova: ChatConversa): Partial<ChatConversa> {
  return {
    ultimaMensagem: nova.ultimaMensagem ?? existente.ultimaMensagem,
    ultimaMensagemEm: nova.ultimaMensagemEm ?? existente.ultimaMensagemEm,
    naoLidas: nova.ultimaMensagem ? nova.naoLidas : existente.naoLidas,
    primeiraNaoLidaId: nova.ultimaMensagem ? nova.primeiraNaoLidaId : existente.primeiraNaoLidaId,
    // Preferências são de cada pessoa: um aviso do grupo (renomear, fixar mensagem) não as traz.
    silenciadoAte: existente.silenciadoAte,
    fixada: existente.fixada,
    arquivada: existente.arquivada,
  };
}

export function totalNaoLidas(s: ChatEstado): number {
  return Object.values(s.conversas).reduce((t, c) => t + (c.naoLidas || 0), 0);
}

/** A outra pessoa de uma conversa 1 a 1. */
export function outroParticipante(c: ChatConversa, euId: number | undefined): ChatParticipante | undefined {
  return c.participantes.find((p) => p.usuarioId !== euId) ?? c.participantes[0];
}

export function tituloConversa(c: ChatConversa, euId: number | undefined): string {
  if (c.tipo === 'GRUPO') return c.nome ?? 'Grupo';
  const outro = outroParticipante(c, euId);
  if (!outro) return 'Conversa';
  return outro.inativo ? `${outro.nome} (inativo)` : outro.nome;
}

/** Texto curto da última mensagem para a lista de conversas. */
export function previaMensagem(m: ChatMensagem, euId: number | undefined, ehGrupo: boolean): string {
  if (m.apagada) return 'Mensagem apagada';
  if (m.tipo === 'SISTEMA') return m.texto ?? '';
  let texto = m.texto ?? '';
  if (m.tipo === 'ANEXO') {
    const rotulo = rotuloAnexo(m.anexo);
    // Com legenda: só o ícone e a legenda ("📷 segue"); sem legenda: o rótulo inteiro.
    texto = texto ? `${rotulo.split(' ')[0]} ${texto}` : rotulo;
  }
  if (m.remetenteId === euId) return `Você: ${texto}`;
  return ehGrupo ? `${m.remetenteNome.split(' ')[0]}: ${texto}` : texto;
}

/** Dono de um grupo livre (grupo de setor não tem dono: é mantido pelo perfil). */
export function souDono(c: ChatConversa, euId: number | undefined): boolean {
  return c.tipo === 'GRUPO' && !c.setor && c.participantes.some((p) => p.usuarioId === euId && p.papel === 'DONO');
}
