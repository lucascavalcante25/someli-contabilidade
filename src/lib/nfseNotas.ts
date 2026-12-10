import { API_BASE_URL } from '@/lib/api';
import { apiFetch } from '@/lib/http';
import { ErroNfse, requisicao } from '@/lib/nfseAdn';

/** NFS-e do cliente por competência: lista, leitura do XML (visualização) e download de uma nota. */

export type PapelNfse = 'PRESTADA' | 'TOMADA' | 'CANCELADA' | 'OUTRA';
export type FiltroPapel = PapelNfse | 'TODAS';

export interface NfseNota {
  id: number;
  numero: string | null;
  dataEmissao: string | null;
  valorTotal: number | null;
  papel: PapelNfse;
  cnpjContraparte: string | null;
  chaveAcesso: string | null;
  temXml: boolean;
}

export interface NfseCompetencia {
  competencia: string;
  prestadas: number;
  tomadas: number;
  canceladas: number;
  outras: number;
  valorPrestadas: number;
  valorTomadas: number;
}

export const ROTULO_PAPEL: Record<FiltroPapel, string> = {
  TODAS: 'Todas',
  PRESTADA: 'Prestadas',
  TOMADA: 'Tomadas',
  CANCELADA: 'Canceladas',
  OUTRA: 'Outras',
};

const base = (clienteId: string) => `${API_BASE_URL}/clientes/${encodeURIComponent(clienteId)}/nfse`;

export function carregarCompetencias(clienteId: string) {
  return requisicao<NfseCompetencia[]>(`${base(clienteId)}/competencias`);
}

export function carregarNotas(clienteId: string, competencia: string) {
  return requisicao<NfseNota[]>(`${base(clienteId)}/notas?competencia=${encodeURIComponent(competencia)}`);
}

async function buscarArquivo(
  clienteId: string,
  notaId: number,
  formato: 'xml' | 'pdf',
  download: boolean,
): Promise<Response> {
  let response: Response;
  try {
    response = await apiFetch(`${base(clienteId)}/notas/${notaId}/${formato}${download ? '?download=true' : ''}`);
  } catch {
    throw new ErroNfse('Sem conexão com o servidor. Verifique a internet e tente de novo.', 'rede');
  }
  if (!response.ok) {
    const corpo: unknown = await response.json().catch(() => null);
    const mensagem =
      corpo && typeof corpo === 'object' && 'message' in corpo && typeof corpo.message === 'string'
        ? corpo.message
        : `Erro ${response.status} ao abrir a nota`;
    throw new ErroNfse(mensagem, 'servidor');
  }
  return response;
}

/** Só para ver na tela: não vai ao audit_log como download. */
export async function carregarXmlNota(clienteId: string, notaId: number): Promise<string> {
  return (await buscarArquivo(clienteId, notaId, 'xml', false)).text();
}

/**
 * DANFSe para mostrar no sistema. geradoPeloSistema: o Portal Nacional não entregou o PDF oficial
 * e o backend montou o documento a partir do XML.
 */
export async function carregarPdfNota(
  clienteId: string,
  notaId: number,
): Promise<{ blob: Blob; geradoPeloSistema: boolean }> {
  const response = await buscarArquivo(clienteId, notaId, 'pdf', false);
  const bruto = await response.blob();
  const blob = bruto.type === 'application/pdf' ? bruto : new Blob([await bruto.arrayBuffer()], { type: 'application/pdf' });
  return { blob, geradoPeloSistema: response.headers.get('X-Danfse-Origem') === 'SISTEMA' };
}

function nomeArquivo(nota: Pick<NfseNota, 'id' | 'chaveAcesso' | 'numero'>, ext: 'xml' | 'pdf') {
  const numero = nota.numero ? `${nota.numero}_` : '';
  return `NFSe_${numero}${nota.chaveAcesso ?? nota.id}.${ext}`;
}

export async function baixarArquivoNota(
  clienteId: string,
  nota: Pick<NfseNota, 'id' | 'chaveAcesso' | 'numero'>,
  formato: 'xml' | 'pdf',
  salvar: (blob: Blob, nome: string) => void,
): Promise<void> {
  const response = await buscarArquivo(clienteId, nota.id, formato, true);
  salvar(await response.blob(), nomeArquivo(nota, formato));
}

export function formatarDocumento(doc: string | null | undefined): string {
  const d = (doc ?? '').replace(/\D/g, '');
  if (d.length === 14) return d.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');
  if (d.length === 11) return d.replace(/^(\d{3})(\d{3})(\d{3})(\d{2})$/, '$1.$2.$3-$4');
  return d || '—';
}

export function formatarMoeda(valor: number | null | undefined): string {
  if (valor == null) return '—';
  return valor.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
}

export function anosDasCompetencias(lista: Pick<NfseCompetencia, 'competencia'>[], anoAtual: number): number[] {
  const anos = new Set<number>([anoAtual]);
  for (const c of lista) anos.add(Number(c.competencia.slice(0, 4)));
  return [...anos].filter(Number.isFinite).sort((a, b) => b - a);
}

export function contarPorPapel(notas: Pick<NfseNota, 'papel'>[]): Record<FiltroPapel, number> {
  const r: Record<FiltroPapel, number> = { TODAS: notas.length, PRESTADA: 0, TOMADA: 0, CANCELADA: 0, OUTRA: 0 };
  for (const n of notas) r[n.papel] += 1;
  return r;
}

export interface LinhaResumo {
  competencia: string;
  prestadas: number;
  tomadas: number;
  canceladas: number;
  valorPrestadas: number;
  valorTomadas: number;
}

/** Os 12 meses do ano (zerados onde não há notas) e o total do ano; canceladas fora dos valores. */
export function resumoDoAno(lista: NfseCompetencia[], ano: number): { meses: LinhaResumo[]; total: LinhaResumo } {
  const porMes = new Map(lista.map((c) => [c.competencia, c]));
  const meses = Array.from({ length: 12 }, (_, i) => {
    const competencia = `${ano}-${String(i + 1).padStart(2, '0')}`;
    const c = porMes.get(competencia);
    return {
      competencia,
      prestadas: c?.prestadas ?? 0,
      tomadas: c?.tomadas ?? 0,
      canceladas: c?.canceladas ?? 0,
      valorPrestadas: c?.valorPrestadas ?? 0,
      valorTomadas: c?.valorTomadas ?? 0,
    };
  });
  const total = meses.reduce(
    (t, m) => ({
      competencia: String(ano),
      prestadas: t.prestadas + m.prestadas,
      tomadas: t.tomadas + m.tomadas,
      canceladas: t.canceladas + m.canceladas,
      valorPrestadas: t.valorPrestadas + m.valorPrestadas,
      valorTomadas: t.valorTomadas + m.valorTomadas,
    }),
    { competencia: String(ano), prestadas: 0, tomadas: 0, canceladas: 0, valorPrestadas: 0, valorTomadas: 0 },
  );
  return { meses, total };
}
