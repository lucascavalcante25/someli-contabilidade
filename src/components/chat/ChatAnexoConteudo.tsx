import { useEffect, useState } from 'react';
import { Download, FileText, ImageOff, Loader2, Play, RotateCw } from 'lucide-react';
import { formatarTamanho, urlDoAnexo, type ChatAnexo } from '@/lib/chatAnexos';
import type { ChatMensagem } from '@/lib/chatEstado';
import ChatAudioPlayer from './ChatAudioPlayer';

interface Props {
  m: ChatMensagem;
  minha: boolean;
  progresso?: number;
  onAbrir?: (m: ChatMensagem) => void;
  onBaixar?: (m: ChatMensagem) => void;
}

/** Endereço do arquivo: o local enquanto sobe, senão baixado com o token (miniatura quando houver). */
function useUrl(a: ChatAnexo, urlLocal: string | undefined, miniatura: boolean, ativo = true) {
  const [url, setUrl] = useState<string | undefined>(urlLocal);
  const [erro, setErro] = useState(false);
  const [tentativa, setTentativa] = useState(0);
  useEffect(() => {
    if (urlLocal || !ativo || a.id <= 0) return;
    let vivo = true;
    setErro(false);
    urlDoAnexo(a.id, miniatura)
      .then((u) => vivo && setUrl(u))
      .catch(() => vivo && setErro(true));
    return () => {
      vivo = false;
    };
  }, [a.id, miniatura, urlLocal, ativo, tentativa]);
  return { url: urlLocal ?? url, erro, tentarDeNovo: () => setTentativa((t) => t + 1) };
}

function Imagem({ m, a, onAbrir }: { m: ChatMensagem; a: ChatAnexo; onAbrir?: (m: ChatMensagem) => void }) {
  const { url, erro, tentarDeNovo } = useUrl(a, m.urlLocal, a.temMiniatura);
  // Reserva o espaço da foto antes de ela chegar, para a conversa não pular ao carregar.
  const proporcao = a.largura && a.altura ? `${a.largura} / ${a.altura}` : '4 / 3';
  return (
    <button
      type="button"
      onClick={() => onAbrir?.(m)}
      aria-label={`Abrir ${a.nome}`}
      className="relative block w-[240px] max-w-full overflow-hidden rounded-lg bg-muted"
      style={{ aspectRatio: proporcao, maxHeight: 320 }}
    >
      {url ? (
        <img src={url} alt={a.nome} className="h-full w-full object-cover" />
      ) : erro ? (
        <span className="flex h-full w-full flex-col items-center justify-center gap-1 text-xs text-muted-foreground">
          <ImageOff size={18} /> Não foi possível carregar
          <span role="button" tabIndex={0} onClick={(e) => { e.stopPropagation(); tentarDeNovo(); }}
            onKeyDown={(e) => { if (e.key === 'Enter') { e.stopPropagation(); tentarDeNovo(); } }}
            className="inline-flex items-center gap-1 font-medium text-primary">
            <RotateCw size={12} /> Tentar de novo
          </span>
        </span>
      ) : (
        <span className="flex h-full w-full items-center justify-center" aria-label="Carregando foto">
          <Loader2 size={18} className="animate-spin text-muted-foreground" />
        </span>
      )}
    </button>
  );
}

function Video({ m, a }: { m: ChatMensagem; a: ChatAnexo }) {
  // O vídeo só é baixado quando a pessoa pede para ver (pode ter vários MB).
  const [ativo, setAtivo] = useState(!!m.urlLocal);
  const { url, erro, tentarDeNovo } = useUrl(a, m.urlLocal, false, ativo);
  if (ativo && url) {
    return <video src={url} controls playsInline className="w-[260px] max-w-full rounded-lg bg-black" aria-label={a.nome} />;
  }
  return (
    <button
      type="button"
      onClick={() => (erro ? tentarDeNovo() : setAtivo(true))}
      aria-label={`Ver o vídeo ${a.nome}`}
      className="flex aspect-video w-[260px] max-w-full items-center justify-center gap-2 rounded-lg bg-black/80 text-sm text-white"
    >
      {ativo && !erro ? <Loader2 size={20} className="animate-spin" /> : <Play size={22} />}
      <span>{erro ? 'Não carregou. Tentar de novo' : `Vídeo · ${formatarTamanho(a.tamanho)}`}</span>
    </button>
  );
}

function Arquivo({ m, a, onAbrir, onBaixar }: { m: ChatMensagem; a: ChatAnexo; onAbrir?: (m: ChatMensagem) => void;
  onBaixar?: (m: ChatMensagem) => void }) {
  const pdf = a.tipo === 'application/pdf' || a.nome.toLowerCase().endsWith('.pdf');
  const extensao = a.nome.includes('.') ? a.nome.split('.').pop()!.toUpperCase() : '';
  const confirmado = m.id > 0 && a.id > 0;
  return (
    <div className="flex w-[260px] max-w-full items-center gap-2 rounded-lg bg-background/70 p-2">
      <button
        type="button"
        disabled={!confirmado || !pdf}
        onClick={() => onAbrir?.(m)}
        className="flex min-w-0 flex-1 items-center gap-2 text-left disabled:cursor-default"
        aria-label={pdf ? `Abrir ${a.nome}` : a.nome}
      >
        <FileText size={28} className="shrink-0 text-primary" />
        <span className="min-w-0">
          <span className="block truncate text-sm font-medium">{a.nome}</span>
          <span className="block text-[11px] text-muted-foreground">{[extensao, formatarTamanho(a.tamanho)].filter(Boolean).join(' · ')}</span>
        </span>
      </button>
      {confirmado && (
        <button
          type="button"
          onClick={() => onBaixar?.(m)}
          aria-label={`Baixar ${a.nome}`}
          className="shrink-0 rounded-full p-1.5 text-primary hover:bg-muted"
        >
          <Download size={16} />
        </button>
      )}
    </div>
  );
}

export default function ChatAnexoConteudo({ m, minha, progresso, onAbrir, onBaixar }: Props) {
  const a = m.anexo;
  if (!a) {
    return <p className="text-xs italic text-muted-foreground">📎 Arquivo não disponível (apagado pelo tempo de guarda)</p>;
  }
  return (
    <div className="relative">
      {a.categoria === 'IMAGEM' && <Imagem m={m} a={a} onAbrir={onAbrir} />}
      {a.categoria === 'VIDEO' && <Video m={m} a={a} />}
      {a.categoria === 'AUDIO' && (
        <ChatAudioPlayer anexoId={a.id} urlLocal={m.urlLocal} duracaoSegundos={a.duracaoSegundos} minha={minha} />
      )}
      {a.categoria === 'ARQUIVO' && <Arquivo m={m} a={a} onAbrir={onAbrir} onBaixar={onBaixar} />}
      {m.estadoLocal === 'enviando' && (
        <p className="mt-1 flex items-center gap-1 text-[11px] text-muted-foreground" role="status">
          <Loader2 size={11} className="animate-spin" /> Enviando {progresso ?? 0}%
        </p>
      )}
    </div>
  );
}
