import { correspondeBusca } from '@/lib/buscaClientes';

/** Cliente que pode ser citado com # (o /clientes já vem filtrado pela alçada de quem pede). */
export interface ClienteCitavel {
  id: number;
  razaoSocial: string;
  nomeFantasia?: string | null;
  cnpj: string;
}

export interface CitacaoAberta {
  /** Posição do #. */
  inicio: number;
  termo: string;
}

export const MAX_SUGESTOES = 8;

export function nomeDoCliente(c: Pick<ClienteCitavel, 'razaoSocial' | 'nomeFantasia'>): string {
  return c.nomeFantasia?.trim() || c.razaoSocial;
}

/** "#termo" logo antes do cursor, começando no início do texto ou depois de um espaço. */
export function citacaoAberta(texto: string, cursor: number): CitacaoAberta | null {
  const antes = texto.slice(0, cursor);
  const m = /(^|\s)#([^\s#]{0,40})$/.exec(antes);
  if (!m) return null;
  const termo = m[2];
  // "#1", "#123": número de nota ou item, não cliente.
  if (/^\d{1,2}$/.test(termo)) return null;
  return { inicio: antes.length - termo.length - 1, termo };
}

export function sugerirClientes<T extends ClienteCitavel>(lista: T[], termo: string): T[] {
  return lista
    .filter((c) => correspondeBusca({ ...c, nomeFantasia: c.nomeFantasia ?? undefined }, termo))
    .slice(0, MAX_SUGESTOES);
}

export function aplicarCitacao(texto: string, c: CitacaoAberta, nome: string): { texto: string; cursor: number } {
  const fim = c.inicio + 1 + c.termo.length;
  const jaTemEspaco = texto[fim] === ' ';
  const inserido = `#${nome}${jaTemEspaco ? '' : ' '}`;
  return { texto: texto.slice(0, c.inicio) + inserido + texto.slice(fim), cursor: c.inicio + inserido.length + (jaTemEspaco ? 1 : 0) };
}

export function clienteAindaCitado(texto: string, nome: string): boolean {
  return texto.includes(`#${nome}`);
}
