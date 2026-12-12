import { useMemo, useState } from 'react';
import { toast } from 'sonner';
import { Loader2, Search } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Checkbox } from '@/components/ui/checkbox';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { classificarErroChat } from '@/lib/chat';
import { tituloConversa, type ChatMensagem } from '@/lib/chatEstado';

const MAXIMO = 5;

export default function ChatEncaminharDialog({ mensagem, onFechar }: { mensagem: ChatMensagem | null; onFechar: () => void }) {
  const { user } = useAuth();
  const { estado, encaminhar } = useChat();
  const [ids, setIds] = useState<number[]>([]);
  const [busca, setBusca] = useState('');
  const [enviando, setEnviando] = useState(false);

  const conversas = useMemo(() => {
    const t = busca.trim().toLowerCase();
    return estado.ordem
      .map((id) => estado.conversas[id])
      .filter((c) => c && (!t || tituloConversa(c, user?.id).toLowerCase().includes(t)));
  }, [estado.ordem, estado.conversas, busca, user?.id]);

  const fechar = () => {
    setIds([]);
    setBusca('');
    onFechar();
  };

  const mandar = async () => {
    if (!mensagem) return;
    setEnviando(true);
    try {
      await encaminhar(mensagem, ids);
      toast.success(ids.length === 1 ? 'Mensagem encaminhada' : `Mensagem encaminhada para ${ids.length} conversas`);
      fechar();
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <Dialog open={!!mensagem} onOpenChange={(a) => !a && fechar()}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>Encaminhar mensagem</DialogTitle>
          <DialogDescription>Escolha até {MAXIMO} conversas.</DialogDescription>
        </DialogHeader>
        {mensagem?.texto && (
          <p className="line-clamp-3 rounded-md bg-muted px-3 py-2 text-sm text-muted-foreground">{mensagem.texto}</p>
        )}
        <div className="relative">
          <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-muted-foreground" />
          <Input value={busca} onChange={(e) => setBusca(e.target.value)} placeholder="Buscar conversa" className="h-9 pl-8" aria-label="Buscar conversa" />
        </div>
        <ul className="max-h-64 overflow-y-auto rounded-md border">
          {conversas.length === 0 ? (
            <li className="p-4 text-center text-sm text-muted-foreground">Nenhuma conversa encontrada.</li>
          ) : (
            conversas.map((c) => {
              const marcada = ids.includes(c.id);
              const bloqueada = !marcada && ids.length >= MAXIMO;
              return (
                <li key={c.id}>
                  <label className={`flex items-center gap-3 px-3 py-2 ${bloqueada ? 'opacity-50' : 'cursor-pointer hover:bg-muted'}`}>
                    <Checkbox
                      checked={marcada}
                      disabled={bloqueada}
                      onCheckedChange={() => setIds(marcada ? ids.filter((x) => x !== c.id) : [...ids, c.id])}
                      aria-label={`Encaminhar para ${tituloConversa(c, user?.id)}`}
                    />
                    <span className="min-w-0 flex-1 truncate text-sm">{tituloConversa(c, user?.id)}</span>
                  </label>
                </li>
              );
            })
          )}
        </ul>
        <DialogFooter>
          <Button variant="outline" onClick={fechar}>Cancelar</Button>
          <Button onClick={() => void mandar()} disabled={enviando || ids.length === 0}>
            {enviando && <Loader2 size={14} className="mr-1 animate-spin" />} Encaminhar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
