import { useCallback, useEffect, useState } from 'react';
import { toast } from 'sonner';
import { Loader2, Lock, RotateCw, Star, WifiOff } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { chatApi, classificarErroChat, horaDaLista, type ErroChat } from '@/lib/chat';
import { previaMensagem, tituloConversa, type ChatMensagem } from '@/lib/chatEstado';

/** Mensagens marcadas com estrela (só quem marcou vê). */
export default function ChatFavoritasDialog({ aberto, onFechar, buscar = chatApi.favoritas }: {
  aberto: boolean;
  onFechar: () => void;
  buscar?: () => Promise<ChatMensagem[]>;
}) {
  const { user } = useAuth();
  const { estado, irParaMensagem, favoritar } = useChat();
  const [lista, setLista] = useState<ChatMensagem[] | null>(null);
  const [erro, setErro] = useState<ErroChat | null>(null);

  const carregar = useCallback(async () => {
    setLista(null);
    setErro(null);
    try {
      setLista(await buscar());
    } catch (e) {
      setErro(classificarErroChat(e));
    }
  }, [buscar]);

  useEffect(() => {
    if (aberto) void carregar();
  }, [aberto, carregar]);

  const abrir = async (m: ChatMensagem) => {
    try {
      onFechar();
      await irParaMensagem(m.conversaId, m.id);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    }
  };

  const tirar = async (m: ChatMensagem) => {
    try {
      await favoritar(m);
      setLista((atual) => atual?.filter((x) => x.id !== m.id) ?? null);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    }
  };

  return (
    <Dialog open={aberto} onOpenChange={(v) => !v && onFechar()}>
      <DialogContent className="max-h-[85dvh] max-w-md overflow-y-auto">
        <DialogHeader>
          <DialogTitle>Mensagens favoritas</DialogTitle>
          <DialogDescription>Só você vê as mensagens que marcou com estrela.</DialogDescription>
        </DialogHeader>
        {erro ? (
          <div className="flex flex-col items-center gap-2 py-6 text-center text-sm">
            {erro.tipo === 'permissao' ? <Lock className="text-muted-foreground" /> : <WifiOff className="text-muted-foreground" />}
            <p>{erro.mensagem}</p>
            {erro.tipo !== 'permissao' && (
              <Button size="sm" variant="outline" onClick={() => void carregar()}><RotateCw size={14} className="mr-1" /> Tentar de novo</Button>
            )}
          </div>
        ) : !lista ? (
          <div className="flex justify-center py-8" aria-label="Carregando favoritas"><Loader2 className="animate-spin text-muted-foreground" /></div>
        ) : lista.length === 0 ? (
          <div className="flex flex-col items-center gap-2 py-8 text-center text-sm text-muted-foreground">
            <Star />
            Nenhuma mensagem favorita. No menu de uma mensagem, toque em “Favoritar”.
          </div>
        ) : (
          <ul className="-mx-2">
            {lista.map((m) => {
              const c = estado.conversas[m.conversaId];
              const titulo = c ? tituloConversa(c, user?.id) : 'Conversa';
              const previa = previaMensagem(m, user?.id, c?.tipo === 'GRUPO');
              return (
                <li key={m.id} className="flex items-start gap-1 rounded-md hover:bg-muted">
                  <button type="button" onClick={() => void abrir(m)} className="min-w-0 flex-1 px-2 py-2 text-left"
                    aria-label={`${titulo}: ${previa}. Abrir no chat`}>
                    <span className="flex items-baseline gap-2">
                      <span className="flex-1 truncate text-xs font-medium">{titulo}</span>
                      <span className="shrink-0 text-[11px] text-muted-foreground">{horaDaLista(m.enviadaEm)}</span>
                    </span>
                    <span className="line-clamp-2 text-sm">{previa}</span>
                  </button>
                  <Button variant="ghost" size="icon" className="mt-1 h-8 w-8 shrink-0" onClick={() => void tirar(m)}
                    aria-label="Tirar das favoritas">
                    <Star size={15} className="fill-amber-400 text-amber-500" />
                  </Button>
                </li>
              );
            })}
          </ul>
        )}
      </DialogContent>
    </Dialog>
  );
}
