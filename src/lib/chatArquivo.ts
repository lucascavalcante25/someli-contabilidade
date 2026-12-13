import { API_BASE_URL } from '@/lib/api';
import { ChatHttpErro } from '@/lib/chat';
import { apiFetch } from '@/lib/http';

/** Arquivo do chat: só para quem tem CHAT_ARQUIVO_VER. O backend decide e audita cada consulta. */

export interface ArquivoConversa {
  id: number;
  tipo: 'DIRETA' | 'GRUPO' | string;
  nome: string;
  participantes: string[];
  ultimaMensagemEm: string | null;
  temHistorico: boolean;
}

export interface ArquivoVersao {
  acao: 'EDITADA' | 'APAGADA' | string;
  texto: string | null;
  usuarioNome: string;
  em: string;
}

export interface ArquivoAnexo {
  anexoId: number | null;
  historicoId: number | null;
  nome: string | null;
  tipo: string | null;
  tamanho: number | null;
  apagado: boolean;
}

export interface ArquivoMensagem {
  id: number;
  remetenteNome: string;
  tipo: string;
  texto: string | null;
  enviadaEm: string;
  editadaEm: string | null;
  apagadaEm: string | null;
  encaminhada: boolean;
  versoes: ArquivoVersao[];
  anexos: ArquivoAnexo[];
}

export interface ArquivoEvento {
  acao: 'CONVERSA_LIMPA' | 'CONVERSA_APAGADA' | string;
  usuarioNome: string;
  em: string;
  ateMensagemId: number | null;
}

export interface ArquivoDetalhe {
  conversa: ArquivoConversa;
  mensagens: ArquivoMensagem[];
  eventos: ArquivoEvento[];
  maisAntigas: boolean;
}

async function resposta(caminho: string): Promise<Response> {
  const res = await apiFetch(`${API_BASE_URL}${caminho}`, {}, { manterNo403: true });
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
  return res;
}

async function json<T>(caminho: string): Promise<T> {
  return (await (await resposta(caminho)).json()) as T;
}

export const chatArquivoApi = {
  conversas: (busca: string) => {
    const q = new URLSearchParams();
    if (busca.trim()) q.set('busca', busca.trim());
    const sufixo = q.toString() ? `?${q.toString()}` : '';
    return json<ArquivoConversa[]>(`/admin/chat/conversas${sufixo}`);
  },
  detalhe: (conversaId: number, antesDe?: number) =>
    json<ArquivoDetalhe>(`/admin/chat/conversas/${conversaId}${antesDe ? `?antesDe=${antesDe}` : ''}`),
  /** Download autenticado, salvo com o nome original. */
  baixar: async (a: ArquivoAnexo): Promise<void> => {
    const caminho = a.historicoId != null
      ? `/admin/chat/historico/${a.historicoId}/arquivo`
      : `/admin/chat/anexos/${a.anexoId}`;
    const blob = await (await resposta(caminho)).blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = a.nome ?? 'arquivo';
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  },
};

const ACOES: Record<string, string> = {
  CONVERSA_LIMPA: 'limpou a conversa para si',
  CONVERSA_APAGADA: 'apagou a conversa para si',
  EDITADA: 'Antes da edição',
  APAGADA: 'Texto apagado',
};

export function rotuloAcao(acao: string): string {
  return ACOES[acao] ?? acao;
}

export function tamanhoLegivel(bytes: number | null | undefined): string {
  if (bytes == null) return '';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
}
