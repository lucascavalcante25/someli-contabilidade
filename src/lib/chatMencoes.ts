import type { ChatParticipante } from './chatEstado';

export interface MencaoAberta {
  /** Posição do @. */
  inicio: number;
  termo: string;
}

export const MAX_SUGESTOES_PESSOAS = 8;

function semAcento(s: string): string {
  return s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

/** "@termo" logo antes do cursor, no início do texto ou depois de espaço (e-mail não abre a lista). */
export function mencaoAberta(texto: string, cursor: number): MencaoAberta | null {
  const antes = texto.slice(0, cursor);
  const m = /(^|\s)@([^\s@]{0,30})$/.exec(antes);
  if (!m) return null;
  return { inicio: antes.length - m[2].length - 1, termo: m[2] };
}

/** Participantes ativos cujo nome (ou sobrenome) começa pelo termo, sem a própria pessoa. */
export function sugerirPessoas(participantes: ChatParticipante[], termo: string, euId: number | undefined): ChatParticipante[] {
  const t = semAcento(termo.trim());
  return participantes
    .filter((p) => p.usuarioId !== euId && !p.inativo)
    .filter((p) => !t || semAcento(p.nome).split(/\s+/).some((parte) => parte.startsWith(t)))
    .slice(0, MAX_SUGESTOES_PESSOAS);
}

export function aplicarMencao(texto: string, m: MencaoAberta, nome: string): { texto: string; cursor: number } {
  const fim = m.inicio + 1 + m.termo.length;
  const jaTemEspaco = texto[fim] === ' ';
  const inserido = `@${nome}${jaTemEspaco ? '' : ' '}`;
  return { texto: texto.slice(0, m.inicio) + inserido + texto.slice(fim), cursor: m.inicio + inserido.length + (jaTemEspaco ? 1 : 0) };
}

/** Ids das pessoas escolhidas cujo "@Nome" continua no texto na hora de enviar. */
export function mencoesNoTexto(texto: string, escolhidas: Pick<ChatParticipante, 'usuarioId' | 'nome'>[]): number[] {
  return [...new Set(escolhidas.filter((p) => texto.includes(`@${p.nome}`)).map((p) => p.usuarioId))];
}

export type ParteMencao = { tipo: 'texto'; valor: string } | { tipo: 'mencao'; valor: string };

/** Divide o texto destacando "@Nome" das pessoas mencionadas. */
export function partesComMencoes(texto: string, nomes: string[]): ParteMencao[] {
  const alvos = [...new Set(nomes.filter(Boolean))].sort((a, b) => b.length - a.length);
  if (!alvos.length) return [{ tipo: 'texto', valor: texto }];
  const escapar = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const re = new RegExp(`@(?:${alvos.map(escapar).join('|')})`, 'g');
  const partes: ParteMencao[] = [];
  let ultimo = 0;
  for (const m of texto.matchAll(re)) {
    const inicio = m.index ?? 0;
    if (inicio > ultimo) partes.push({ tipo: 'texto', valor: texto.slice(ultimo, inicio) });
    partes.push({ tipo: 'mencao', valor: m[0] });
    ultimo = inicio + m[0].length;
  }
  if (ultimo < texto.length) partes.push({ tipo: 'texto', valor: texto.slice(ultimo) });
  return partes.length ? partes : [{ tipo: 'texto', valor: texto }];
}
