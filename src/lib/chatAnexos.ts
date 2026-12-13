import { API_BASE_URL } from '@/lib/api';
import { apiFetch, getAuthToken } from '@/lib/http';
import { ChatHttpErro } from '@/lib/chat';
import type { ChatMensagem } from '@/lib/chatEstado';

export type CategoriaAnexo = 'IMAGEM' | 'AUDIO' | 'VIDEO' | 'ARQUIVO';

export interface ChatAnexo {
  id: number;
  nome: string;
  tipo: string;
  categoria: CategoriaAnexo;
  tamanho: number;
  largura: number | null;
  altura: number | null;
  duracaoSegundos: number | null;
  temMiniatura: boolean;
}

/** Mesmo limite padrão do backend (app.chat.anexos.tamanho-maximo-mb). O servidor confere de novo. */
export const TAMANHO_MAXIMO_MB = 25;
export const DURACAO_MAXIMA_AUDIO = 5 * 60;

/** Mesma lista do ChatArquivos no backend. */
const EXTENSOES: Record<string, CategoriaAnexo> = {
  jpg: 'IMAGEM', jpeg: 'IMAGEM', png: 'IMAGEM', gif: 'IMAGEM', webp: 'IMAGEM',
  webm: 'AUDIO', ogg: 'AUDIO', m4a: 'AUDIO', mp3: 'AUDIO', wav: 'AUDIO', aac: 'AUDIO',
  mp4: 'VIDEO', mov: 'VIDEO',
  pdf: 'ARQUIVO', xml: 'ARQUIVO', csv: 'ARQUIVO', txt: 'ARQUIVO', ofx: 'ARQUIVO', xls: 'ARQUIVO', xlsx: 'ARQUIVO',
  ods: 'ARQUIVO', doc: 'ARQUIVO', docx: 'ARQUIVO', odt: 'ARQUIVO', ppt: 'ARQUIVO', pptx: 'ARQUIVO', zip: 'ARQUIVO',
};

/** Valor do accept do campo de arquivo. */
export const ACEITOS = Object.keys(EXTENSOES).map((e) => `.${e}`).join(',');

export function categoriaDoArquivo(nome: string): CategoriaAnexo | null {
  const ponto = nome.lastIndexOf('.');
  if (ponto < 0) return null;
  return EXTENSOES[nome.slice(ponto + 1).toLowerCase()] ?? null;
}

/** Mensagem de erro para mostrar antes de enviar, ou null se pode enviar. */
export function validarArquivo(arquivo: File, maximoMb = TAMANHO_MAXIMO_MB): string | null {
  if (!categoriaDoArquivo(arquivo.name)) {
    return `"${arquivo.name}": tipo não permitido. Envie imagem, áudio, vídeo (MP4/MOV), PDF, planilha, documento, XML, CSV, TXT, OFX ou ZIP.`;
  }
  if (arquivo.size === 0) return `"${arquivo.name}" está vazio.`;
  if (arquivo.size > maximoMb * 1024 * 1024) return `"${arquivo.name}" passa de ${maximoMb} MB.`;
  return null;
}

export function formatarTamanho(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toLocaleString('pt-BR', { maximumFractionDigits: 1 })} KB`;
  return `${(kb / 1024).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} MB`;
}

export function formatarDuracao(segundos: number): string {
  const s = Number.isFinite(segundos) && segundos > 0 ? Math.floor(segundos) : 0;
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}

/** Formatos de gravação em ordem de preferência: webm no Chrome/Android, mp4 no Safari/iPhone. */
const FORMATOS_AUDIO = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus'];

export function escolherFormatoAudio(suporta: (tipo: string) => boolean): string {
  return FORMATOS_AUDIO.find((t) => suporta(t)) ?? '';
}

export function nomeDoAudio(mime: string): string {
  if (mime.startsWith('audio/mp4') || mime.startsWith('audio/aac')) return 'audio.m4a';
  if (mime.startsWith('audio/ogg')) return 'audio.ogg';
  return 'audio.webm';
}

export function rotuloAnexo(a: ChatAnexo | null): string {
  if (!a) return '📎 Arquivo não disponível';
  switch (a.categoria) {
    case 'IMAGEM':
      return '📷 Foto';
    case 'AUDIO':
      return `🎤 Áudio${a.duracaoSegundos ? ` (${formatarDuracao(a.duracaoSegundos)})` : ''}`;
    case 'VIDEO':
      return '🎬 Vídeo';
    default:
      return `📄 ${a.nome}`;
  }
}

// ------------------------------------------------------------------ servidor

export interface OpcoesEnvio {
  idEnvio: string;
  legenda?: string;
  respostaAId?: number | null;
  duracaoSegundos?: number | null;
  /** 0 a 100. */
  aoProgredir?: (porcento: number) => void;
}

/** Envio com barra de progresso (fetch não informa o progresso do upload). */
export function enviarAnexo(conversaId: number, arquivo: File, op: OpcoesEnvio): Promise<ChatMensagem> {
  const form = new FormData();
  form.append('arquivo', arquivo, arquivo.name);
  form.append('idEnvio', op.idEnvio);
  if (op.legenda?.trim()) form.append('legenda', op.legenda.trim());
  if (op.respostaAId) form.append('respostaAId', String(op.respostaAId));
  if (op.duracaoSegundos != null) form.append('duracaoSegundos', String(Math.round(op.duracaoSegundos)));

  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_BASE_URL}/chat/conversas/${conversaId}/anexos`);
    const token = getAuthToken();
    if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable) op.aoProgredir?.(Math.min(99, Math.round((e.loaded / e.total) * 100)));
    };
    xhr.onload = () => {
      let corpo: unknown = null;
      try {
        corpo = JSON.parse(xhr.responseText);
      } catch {
        /* corpo vazio */
      }
      if (xhr.status >= 200 && xhr.status < 300) {
        op.aoProgredir?.(100);
        resolve(corpo as ChatMensagem);
        return;
      }
      const msg = corpo && typeof corpo === 'object' && 'message' in corpo ? String((corpo as { message: unknown }).message ?? '') : '';
      // 413 vem do nginx, antes da API.
      reject(new ChatHttpErro(xhr.status, xhr.status === 413 ? `O arquivo passa de ${TAMANHO_MAXIMO_MB} MB.` : msg));
    };
    // Sem status: falha de rede (classificarErroChat trata como "rede").
    xhr.onerror = () => reject(new Error('rede'));
    xhr.send(form);
  });
}

export async function galeria(conversaId: number): Promise<ChatAnexo[]> {
  const res = await apiFetch(`${API_BASE_URL}/chat/conversas/${conversaId}/anexos`, {}, { manterNo403: true });
  if (!res.ok) {
    let msg = '';
    try {
      msg = (await res.json())?.message ?? '';
    } catch {
      /* corpo vazio */
    }
    throw new ChatHttpErro(res.status, msg);
  }
  return (await res.json()) as ChatAnexo[];
}

/**
 * O download é autenticado: busca com o token e guarda o blob em memória (os mais recentes),
 * para a mesma imagem não ser baixada de novo ao rolar a conversa.
 */
const LIMITE_CACHE = 80;
const cache = new Map<string, Promise<string>>();

export function urlDoAnexo(id: number, miniatura = false): Promise<string> {
  const chave = `${id}:${miniatura ? 'm' : 'o'}`;
  const existente = cache.get(chave);
  if (existente) {
    cache.delete(chave);
    cache.set(chave, existente);
    return existente;
  }
  const p = apiFetch(`${API_BASE_URL}/chat/anexos/${id}${miniatura ? '?miniatura=true' : ''}`, {}, { manterNo403: true })
    .then(async (res) => {
      if (!res.ok) {
        let msg = '';
        try {
          msg = (await res.json())?.message ?? '';
        } catch {
          /* corpo vazio */
        }
        throw new ChatHttpErro(res.status, msg);
      }
      return URL.createObjectURL(await res.blob());
    })
    .catch((e) => {
      cache.delete(chave);
      throw e;
    });
  cache.set(chave, p);
  while (cache.size > LIMITE_CACHE) {
    const [antiga, url] = cache.entries().next().value as [string, Promise<string>];
    cache.delete(antiga);
    void url.then((u) => URL.revokeObjectURL(u)).catch(() => undefined);
  }
  return p;
}

/** Baixa o arquivo com o nome original. */
export async function baixarAnexo(a: ChatAnexo): Promise<void> {
  const url = await urlDoAnexo(a.id);
  const link = document.createElement('a');
  link.href = url;
  link.download = a.nome;
  document.body.appendChild(link);
  link.click();
  link.remove();
}
