import { API_BASE_URL } from '@/lib/api';
import { requisicao, type NfseSyncResultado, type TomSituacao } from '@/lib/nfseAdn';

/** NF-e de entrada do cliente buscadas na SEFAZ: só o resumo, sem ciência da operação. */

export interface NfeEntradaStatus {
  /** Job de hora em hora ligado no servidor. */
  agendamentoLigado: boolean;
  temCertificado: boolean;
  ativo: boolean;
  ultimaConsulta: string | null;
  proximaConsulta: string | null;
  ultimoStatus: string | null;
  ultimaMensagem: string | null;
}

export interface NfeEntrada {
  id: number;
  chave: string;
  numero: string | null;
  serie: string | null;
  cnpjEmitente: string | null;
  nomeEmitente: string | null;
  dataEmissao: string | null;
  valorTotal: number | null;
  situacao: 'AUTORIZADA' | 'CANCELADA' | 'DENEGADA';
}

const base = (clienteId: string) => `${API_BASE_URL}/clientes/${encodeURIComponent(clienteId)}/nfe-entrada`;

export function carregarStatusEntrada(clienteId: string) {
  return requisicao<NfeEntradaStatus>(base(clienteId));
}

export function carregarNotasEntrada(clienteId: string, competencia: string) {
  return requisicao<NfeEntrada[]>(`${base(clienteId)}/notas?competencia=${encodeURIComponent(competencia)}`);
}

export function alterarBuscaEntrada(clienteId: string, ativo: boolean) {
  return requisicao<NfeEntradaStatus>(`${base(clienteId)}/ativo`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ativo }),
  });
}

export function buscarEntradaAgora(clienteId: string) {
  return requisicao<NfseSyncResultado>(`${base(clienteId)}/sincronizar`, { method: 'POST' });
}

export function situacaoEntrada(s: NfeEntradaStatus): { rotulo: string; tom: TomSituacao } {
  if (!s.temCertificado) return { rotulo: 'Sem certificado', tom: 'neutro' };
  if (!s.ativo) return { rotulo: 'Busca pausada', tom: 'neutro' };
  switch (s.ultimoStatus) {
    case 'EM_DIA':
      return { rotulo: 'Em dia', tom: 'ok' };
    case 'LIMITE':
      return { rotulo: 'Aguardando a SEFAZ', tom: 'alerta' };
    case 'ERRO':
    case 'SEM_CERTIFICADO':
      return { rotulo: 'Erro na última busca', tom: 'erro' };
    default:
      return { rotulo: 'Aguardando primeira busca', tom: 'neutro' };
  }
}

export function totaisEntrada(notas: NfeEntrada[]): { quantidade: number; valor: number; canceladas: number } {
  let valor = 0;
  let canceladas = 0;
  for (const n of notas) {
    if (n.situacao === 'AUTORIZADA') valor += n.valorTotal ?? 0;
    else canceladas += 1;
  }
  return { quantidade: notas.length, valor: Math.round(valor * 100) / 100, canceladas };
}

function deslocar(competencia: string, meses: number): string {
  const [ano, mes] = competencia.split('-').map(Number);
  const d = new Date(ano, mes - 1 + meses, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

export const mesAnterior = (competencia: string) => deslocar(competencia, -1);
export const mesSeguinte = (competencia: string) => deslocar(competencia, 1);

export function competenciaAtual(hoje: Date = new Date()): string {
  return `${hoje.getFullYear()}-${String(hoje.getMonth() + 1).padStart(2, '0')}`;
}

export function rotuloMes(competencia: string): string {
  const [ano, mes] = competencia.split('-').map(Number);
  return new Date(ano, mes - 1, 1).toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' });
}
