import { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight, Download, ExternalLink, Loader2, X } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { baixarAnexo, urlDoAnexo, type ChatAnexo } from '@/lib/chatAnexos';
import { classificarErroChat } from '@/lib/chat';

interface Props {
  /** Anexo aberto; null fecha. */
  anexo: ChatAnexo | null;
  /** Fotos da conversa, na ordem em que aparecem, para passar com as setas. */
  fotos: ChatAnexo[];
  onTrocar: (a: ChatAnexo | null) => void;
}

/** Foto em tela cheia (com setas entre as fotos da conversa) ou PDF, com botão de baixar. */
export default function ChatVisualizador({ anexo, fotos, onTrocar }: Props) {
  const [url, setUrl] = useState<string | null>(null);
  const [erro, setErro] = useState<string | null>(null);

  useEffect(() => {
    if (!anexo) return;
    let vivo = true;
    setUrl(null);
    setErro(null);
    urlDoAnexo(anexo.id)
      .then((u) => vivo && setUrl(u))
      .catch((e) => vivo && setErro(classificarErroChat(e).mensagem));
    return () => {
      vivo = false;
    };
  }, [anexo]);

  const indice = anexo ? fotos.findIndex((f) => f.id === anexo.id) : -1;
  const anterior = indice > 0 ? fotos[indice - 1] : null;
  const proxima = indice >= 0 && indice < fotos.length - 1 ? fotos[indice + 1] : null;

  useEffect(() => {
    if (!anexo || anexo.categoria !== 'IMAGEM') return;
    const tecla = (e: KeyboardEvent) => {
      if (e.key === 'ArrowLeft' && anterior) onTrocar(anterior);
      if (e.key === 'ArrowRight' && proxima) onTrocar(proxima);
    };
    window.addEventListener('keydown', tecla);
    return () => window.removeEventListener('keydown', tecla);
  }, [anexo, anterior, proxima, onTrocar]);

  const pdf = anexo?.tipo === 'application/pdf';

  return (
    <Dialog open={!!anexo} onOpenChange={(a) => !a && onTrocar(null)}>
      <DialogContent
        className="flex h-[100dvh] max-h-[100dvh] w-screen max-w-none flex-col gap-0 border-0 bg-black/95 p-0 text-white sm:rounded-none [&>button]:hidden"
      >
        <div className="flex items-center gap-2 px-3 pb-2 pt-[max(0.5rem,env(safe-area-inset-top))]">
          <DialogTitle className="min-w-0 flex-1 truncate text-sm font-medium text-white">{anexo?.nome}</DialogTitle>
          <DialogDescription className="sr-only">
            {pdf ? 'Documento PDF enviado no chat' : 'Foto enviada no chat. Use as setas para ver as outras fotos da conversa.'}
          </DialogDescription>
          {pdf && url && (
            <Button asChild variant="ghost" size="icon" className="text-white hover:bg-white/10 hover:text-white">
              <a href={url} target="_blank" rel="noopener noreferrer" aria-label="Abrir em outra aba"><ExternalLink size={18} /></a>
            </Button>
          )}
          {anexo && (
            <Button variant="ghost" size="icon" className="text-white hover:bg-white/10 hover:text-white"
              onClick={() => void baixarAnexo(anexo)} aria-label={`Baixar ${anexo.nome}`}>
              <Download size={18} />
            </Button>
          )}
          <Button variant="ghost" size="icon" className="text-white hover:bg-white/10 hover:text-white"
            onClick={() => onTrocar(null)} aria-label="Fechar">
            <X size={20} />
          </Button>
        </div>

        <div className="relative flex min-h-0 flex-1 items-center justify-center pb-[env(safe-area-inset-bottom)]">
          {erro ? (
            <p className="px-6 text-center text-sm text-white/80">{erro}</p>
          ) : !url ? (
            <Loader2 size={28} className="animate-spin text-white/70" aria-label="Carregando" />
          ) : pdf ? (
            <iframe src={url} title={anexo?.nome ?? 'PDF'} className="h-full w-full bg-white" />
          ) : (
            <img src={url} alt={anexo?.nome ?? ''} className="max-h-full max-w-full object-contain" />
          )}
          {anterior && (
            <button type="button" onClick={() => onTrocar(anterior)} aria-label="Foto anterior"
              className="absolute left-2 top-1/2 -translate-y-1/2 rounded-full bg-white/15 p-2 hover:bg-white/25">
              <ChevronLeft size={22} />
            </button>
          )}
          {proxima && (
            <button type="button" onClick={() => onTrocar(proxima)} aria-label="Próxima foto"
              className="absolute right-2 top-1/2 -translate-y-1/2 rounded-full bg-white/15 p-2 hover:bg-white/25">
              <ChevronRight size={22} />
            </button>
          )}
        </div>
        {fotos.length > 1 && indice >= 0 && (
          <p className="pb-[max(0.5rem,env(safe-area-inset-bottom))] text-center text-xs text-white/70">
            {indice + 1} de {fotos.length}
          </p>
        )}
      </DialogContent>
    </Dialog>
  );
}
