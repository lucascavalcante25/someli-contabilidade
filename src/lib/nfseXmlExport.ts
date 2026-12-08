import { API_BASE_URL } from '@/lib/api';
import { apiFetch } from '@/lib/http';
import { ErroNfse } from '@/lib/nfseAdn';

/** ZIP dos XMLs de NFS-e de uma competência (prestadas, tomadas, outras, canceladas). */

export interface FiltroXmlsNfse {
  /** Sem cliente: todos os clientes da alçada do usuário, uma pasta por cliente. */
  clienteId?: string;
  competencia: string;
}

export type ResultadoDownload = 'baixado' | 'vazio';

/** O fechamento é sempre do mês anterior. */
export function competenciaAnterior(hoje: Date = new Date()): string {
  const d = new Date(hoje.getFullYear(), hoje.getMonth() - 1, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

export function competenciaValida(competencia: string): boolean {
  return /^\d{4}-(0[1-9]|1[0-2])$/.test(competencia);
}

function salvarNoNavegador(blob: Blob, nome: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = nome;
  a.click();
  URL.revokeObjectURL(url);
}

export async function baixarXmlsNfse(
  { clienteId, competencia }: FiltroXmlsNfse,
  salvar: (blob: Blob, nome: string) => void = salvarNoNavegador,
): Promise<ResultadoDownload> {
  if (!competenciaValida(competencia)) {
    throw new ErroNfse('Escolha o mês da competência.', 'servidor');
  }
  const rota = clienteId ? `/clientes/${encodeURIComponent(clienteId)}/nfse-xml/zip` : '/nfse-xml/zip';
  let response: Response;
  try {
    response = await apiFetch(`${API_BASE_URL}${rota}?competencia=${competencia}`);
  } catch {
    throw new ErroNfse('Sem conexão com o servidor. Verifique a internet e tente de novo.', 'rede');
  }
  if (response.status === 204) return 'vazio';
  if (!response.ok) {
    const corpo: unknown = await response.json().catch(() => null);
    const mensagem =
      corpo && typeof corpo === 'object' && 'message' in corpo && typeof corpo.message === 'string'
        ? corpo.message
        : `Erro ${response.status} ao baixar os XMLs`;
    throw new ErroNfse(mensagem, 'servidor');
  }
  const nome = clienteId ? `nfse-cliente-${clienteId}-${competencia}.zip` : `nfse-${competencia}-clientes.zip`;
  salvar(await response.blob(), nome);
  return 'baixado';
}
