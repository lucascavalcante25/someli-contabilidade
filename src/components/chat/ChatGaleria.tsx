import { useEffect, useState } from 'react';
import { FileText, Download, Loader2, Play, RotateCw, WifiOff, Lock } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { classificarErroChat, type ErroChat } from '@/lib/chat';
import { baixarAnexo, formatarTamanho, galeria, urlDoAnexo, type ChatAnexo } from '@/lib/chatAnexos';
import ChatAudioPlayer from './ChatAudioPlayer';

interface Props {
  conversaId: number;
  aberto: boolean;
  onFechar: () => void;
  /** Foto ou PDF: abre no visualizador, com as fotos da galeria para passar com as setas. */
  onAbrir: (a: ChatAnexo, fotos: ChatAnexo[]) => void;
}

function Miniatura({ a, onAbrir }: { a: ChatAnexo; onAbrir: () => void }) {
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (a.categoria !== 'IMAGEM') return;
    let vivo = true;
    urlDoAnexo(a.id, a.temMiniatura).then((u) => vivo && setUrl(u)).catch(() => undefined);
    return () => {
      vivo = false;
    };
  }, [a]);
  return (
    <button type="button" onClick={onAbrir} aria-label={`Abrir ${a.nome}`}
      className="relative aspect-square overflow-hidden rounded-md bg-muted">
      {a.categoria === 'VIDEO' ? (
        <span className="flex h-full w-full items-center justify-center bg-black/80 text-white"><Play size={20} /></span>
      ) : url ? (
        <img src={url} alt={a.nome} className="h-full w-full object-cover" />
      ) : (
        <Skeleton className="h-full w-full" />
      )}
    </button>
  );
}

/** "Mídia e arquivos" da conversa: fotos e vídeos, áudios e documentos. */
export default function ChatGaleria({ conversaId, aberto, onFechar, onAbrir }: Props) {
  const [itens, setItens] = useState<ChatAnexo[] | null>(null);
  const [erro, setErro] = useState<ErroChat | null>(null);
  const [tentativa, setTentativa] = useState(0);
  const [video, setVideo] = useState<ChatAnexo | null>(null);
  const [videoUrl, setVideoUrl] = useState<string | null>(null);

  useEffect(() => {
    if (!aberto) return;
    let vivo = true;
    setItens(null);
    setErro(null);
    galeria(conversaId)
      .then((l) => vivo && setItens(l))
      .catch((e) => vivo && setErro(classificarErroChat(e)));
    return () => {
      vivo = false;
    };
  }, [aberto, conversaId, tentativa]);

  useEffect(() => {
    if (!video) {
      setVideoUrl(null);
      return;
    }
    let vivo = true;
    urlDoAnexo(video.id).then((u) => vivo && setVideoUrl(u)).catch(() => undefined);
    return () => {
      vivo = false;
    };
  }, [video]);

  const midia = (itens ?? []).filter((a) => a.categoria === 'IMAGEM' || a.categoria === 'VIDEO');
  const fotos = midia.filter((a) => a.categoria === 'IMAGEM');
  const audios = (itens ?? []).filter((a) => a.categoria === 'AUDIO');
  const arquivos = (itens ?? []).filter((a) => a.categoria === 'ARQUIVO');

  const vazio = (texto: string) => <p className="py-10 text-center text-sm text-muted-foreground">{texto}</p>;

  return (
    <Dialog open={aberto} onOpenChange={(a) => !a && onFechar()}>
      <DialogContent className="flex max-h-[90dvh] max-w-lg flex-col">
        <DialogHeader>
          <DialogTitle>Mídia e arquivos</DialogTitle>
          <DialogDescription>O que foi enviado nesta conversa, do mais novo para o mais antigo.</DialogDescription>
        </DialogHeader>

        {erro ? (
          <div className="flex flex-col items-center gap-2 py-8 text-center text-sm text-muted-foreground" role="alert">
            {erro.tipo === 'permissao' ? <Lock size={20} /> : <WifiOff size={20} />}
            <p>{erro.mensagem}</p>
            {erro.tipo !== 'permissao' && (
              <Button variant="outline" size="sm" onClick={() => setTentativa((t) => t + 1)}>
                <RotateCw size={14} className="mr-1" /> Tentar de novo
              </Button>
            )}
          </div>
        ) : !itens ? (
          <div className="grid grid-cols-3 gap-1.5" aria-label="Carregando">
            {Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} className="aspect-square" />)}
          </div>
        ) : (
          <Tabs defaultValue="midia" className="flex min-h-0 flex-1 flex-col">
            <TabsList className="grid w-full grid-cols-3">
              <TabsTrigger value="midia">Mídia ({midia.length})</TabsTrigger>
              <TabsTrigger value="audios">Áudios ({audios.length})</TabsTrigger>
              <TabsTrigger value="arquivos">Arquivos ({arquivos.length})</TabsTrigger>
            </TabsList>
            <TabsContent value="midia" className="min-h-0 flex-1 overflow-y-auto">
              {video && videoUrl ? (
                <div className="space-y-2">
                  <video src={videoUrl} controls autoPlay playsInline className="w-full rounded-md bg-black" aria-label={video.nome} />
                  <Button variant="outline" size="sm" onClick={() => setVideo(null)}>Voltar para a galeria</Button>
                </div>
              ) : video ? (
                <div className="flex justify-center py-10"><Loader2 className="animate-spin" aria-label="Carregando vídeo" /></div>
              ) : midia.length === 0 ? (
                vazio('Nenhuma foto ou vídeo nesta conversa.')
              ) : (
                <div className="grid grid-cols-3 gap-1.5">
                  {midia.map((a) => (
                    <Miniatura key={a.id} a={a} onAbrir={() => (a.categoria === 'VIDEO' ? setVideo(a) : onAbrir(a, fotos))} />
                  ))}
                </div>
              )}
            </TabsContent>
            <TabsContent value="audios" className="min-h-0 flex-1 space-y-2 overflow-y-auto">
              {audios.length === 0
                ? vazio('Nenhum áudio nesta conversa.')
                : audios.map((a) => (
                  <div key={a.id} className="rounded-md bg-muted px-2">
                    <ChatAudioPlayer anexoId={a.id} duracaoSegundos={a.duracaoSegundos} />
                  </div>
                ))}
            </TabsContent>
            <TabsContent value="arquivos" className="min-h-0 flex-1 overflow-y-auto">
              {arquivos.length === 0 ? vazio('Nenhum arquivo nesta conversa.') : (
                <ul className="divide-y">
                  {arquivos.map((a) => (
                    <li key={a.id} className="flex items-center gap-2 py-2">
                      <button type="button" className="flex min-w-0 flex-1 items-center gap-2 text-left"
                        onClick={() => (a.tipo === 'application/pdf' ? onAbrir(a, []) : void baixarAnexo(a))}>
                        <FileText size={22} className="shrink-0 text-primary" />
                        <span className="min-w-0">
                          <span className="block truncate text-sm">{a.nome}</span>
                          <span className="text-xs text-muted-foreground">{formatarTamanho(a.tamanho)}</span>
                        </span>
                      </button>
                      <Button variant="ghost" size="icon" onClick={() => void baixarAnexo(a)} aria-label={`Baixar ${a.nome}`}>
                        <Download size={16} />
                      </Button>
                    </li>
                  ))}
                </ul>
              )}
            </TabsContent>
          </Tabs>
        )}
      </DialogContent>
    </Dialog>
  );
}
