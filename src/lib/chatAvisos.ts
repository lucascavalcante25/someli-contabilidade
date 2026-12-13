import { previaMensagem, type ChatConversa, type ChatMensagem } from './chatEstado';

/** Som, contador no título da aba e notificação do navegador: só decisões, sem tocar em DOM. */

export interface Aviso {
  som: boolean;
  notificacao: boolean;
}

export function estaSilenciada(c: Pick<ChatConversa, 'silenciadoAte'>, agora: number = Date.now()): boolean {
  return !!c.silenciadoAte && Date.parse(c.silenciadoAte) > agora;
}

export function fuiMencionado(m: Pick<ChatMensagem, 'mencoes'>, euId: number | undefined): boolean {
  return euId != null && (m.mencoes ?? []).includes(euId);
}

export function decidirAviso(p: {
  mensagem: ChatMensagem;
  euId: number | undefined;
  conversa: ChatConversa | undefined;
  conversaAberta: boolean;
  abaVisivel: boolean;
  status: string | undefined;
  somAtivo: boolean;
  agora?: number;
}): Aviso {
  const nada = { som: false, notificacao: false };
  const m = p.mensagem;
  if (m.remetenteId === p.euId || m.tipo === 'SISTEMA' || m.apagada) return nada;
  if (p.conversaAberta && p.abaVisivel) return nada;
  if (p.conversa && estaSilenciada(p.conversa, p.agora) && !fuiMencionado(m, p.euId)) return nada;
  return {
    som: p.somAtivo && p.status !== 'OCUPADO',
    notificacao: !p.abaVisivel,
  };
}

export function tituloComContador(base: string, total: number): string {
  if (total <= 0) return base;
  return `(${total > 99 ? '99+' : total}) ${base}`;
}

export function textoDaNotificacao(m: ChatMensagem, c: ChatConversa | undefined, euId: number | undefined): { titulo: string; corpo: string } {
  const quem = m.remetenteNome;
  const grupo = c?.tipo === 'GRUPO' ? c.nome ?? 'grupo' : null;
  let titulo = quem;
  if (grupo) titulo = fuiMencionado(m, euId) ? `${quem} mencionou você em ${grupo}` : `${quem} em ${grupo}`;
  const previa = previaMensagem(m, euId, false);
  return { titulo, corpo: previa.length > 120 ? `${previa.slice(0, 119)}…` : previa };
}
