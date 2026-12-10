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

async function buscarXml(clienteId: string, notaId: number, download: boolean): Promise<Response> {
  let response: Response;
  try {
    response = await apiFetch(`${base(clienteId)}/notas/${notaId}/xml${download ? '?download=true' : ''}`);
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
  return (await buscarXml(clienteId, notaId, false)).text();
}

export async function baixarXmlNota(
  clienteId: string,
  nota: Pick<NfseNota, 'id' | 'chaveAcesso' | 'numero'>,
  salvar: (blob: Blob, nome: string) => void,
): Promise<void> {
  const response = await buscarXml(clienteId, nota.id, true);
  const nome = `NFSe_${nota.chaveAcesso ?? nota.numero ?? nota.id}.xml`;
  salvar(await response.blob(), nome);
}

// ---- Leitura do XML da NFS-e nacional ----

export interface Pessoa {
  documento: string | null;
  nome: string | null;
}

export interface NfseLida {
  numero: string | null;
  chave: string | null;
  emissao: string | null;
  competencia: string | null;
  municipio: string | null;
  prestador: Pessoa;
  tomador: Pessoa;
  servico: string | null;
  codigoServico: string | null;
  descricao: string | null;
  valorServico: number | null;
  baseCalculo: number | null;
  aliquota: number | null;
  iss: number | null;
  issRetido: boolean;
  retencoes: number | null;
  valorLiquido: number | null;
}

function primeiro(raiz: Element | Document | null | undefined, nome: string): Element | null {
  if (!raiz) return null;
  return raiz.getElementsByTagNameNS('*', nome)[0] ?? null;
}

function texto(raiz: Element | Document | null | undefined, nome: string): string | null {
  const t = primeiro(raiz, nome)?.textContent?.trim();
  return t ? t : null;
}

function numero(raiz: Element | Document | null | undefined, nome: string): number | null {
  const t = texto(raiz, nome);
  if (t == null) return null;
  const n = Number(t);
  return Number.isFinite(n) ? n : null;
}

function pessoa(el: Element | null): Pessoa {
  return { documento: texto(el, 'CNPJ') ?? texto(el, 'CPF'), nome: texto(el, 'xNome') };
}

/** Campos da NFS-e para mostrar como nota. Texto só via textContent: nada do XML vira HTML. */
export function lerNfse(xml: string): NfseLida | null {
  const doc = new DOMParser().parseFromString(xml, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length > 0) return null;
  const inf = primeiro(doc, 'infNFSe');
  if (!inf) return null;
  const dps = primeiro(inf, 'infDPS');
  const emit = primeiro(inf, 'emit');
  const valoresNota = Array.from(inf.children).find((c) => c.localName === 'valores') ?? null;
  const valoresDps = primeiro(dps, 'valores');
  return {
    numero: texto(inf, 'nNFSe'),
    chave: inf.getAttribute('Id')?.replace(/^NFS/, '') || null,
    emissao: texto(dps, 'dhEmi') ?? texto(inf, 'dhProc'),
    competencia: texto(dps, 'dCompet'),
    municipio: texto(inf, 'xLocEmi'),
    prestador: emit ? pessoa(emit) : pessoa(primeiro(dps, 'prest')),
    tomador: pessoa(primeiro(dps, 'toma')),
    servico: texto(inf, 'xTribNac'),
    codigoServico: texto(dps, 'cTribNac'),
    descricao: texto(dps, 'xDescServ'),
    valorServico: numero(valoresDps, 'vServ'),
    baseCalculo: numero(valoresNota, 'vBC'),
    aliquota: numero(valoresNota, 'pAliqAplic') ?? numero(valoresDps, 'pAliq'),
    iss: numero(valoresNota, 'vISSQN'),
    issRetido: texto(valoresDps, 'tpRetISSQN') === '2',
    retencoes: numero(valoresNota, 'vTotalRet'),
    valorLiquido: numero(valoresNota, 'vLiq'),
  };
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
