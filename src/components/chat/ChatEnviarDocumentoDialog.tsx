import { useMemo, useState } from 'react';
import { toast } from 'sonner';
import { FileText, Loader2, Search } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { chatApi, classificarErroChat, gerarIdEnvio } from '@/lib/chat';
import { tituloConversa } from '@/lib/chatEstado';
import { cn } from '@/lib/utils';

export interface DocumentoParaChat {
  id: number;
  nomeArquivo: string;
  descricao?: string;
}

interface Props {
  /** null fecha. */
  documento: DocumentoParaChat | null;
  onFechar: () => void;
  /** Chamado antes de abrir o chat pelo aviso: a ficha aberta como janela fecha, senão cobre o chat. */
  onAbrirChat?: () => void;
}

/**
 * "Enviar no chat" da aba Docs: escolhe uma conversa e manda uma cópia do arquivo, ligada ao cliente.
 * O servidor confere a alçada sobre o cliente e se o tipo do arquivo é aceito no chat.
 */
export default function ChatEnviarDocumentoDialog({ documento, onFechar, onAbrirChat }: Props) {
  const { user } = useAuth();
  const { estado, abrirConversa } = useChat();
  const [escolhida, setEscolhida] = useState<number | null>(null);
  const [busca, setBusca] = useState('');
  const [legenda, setLegenda] = useState('');
  const [enviando, setEnviando] = useState(false);

  const conversas = useMemo(() => {
    const t = busca.trim().toLowerCase();
    return estado.ordem
      .map((id) => estado.conversas[id])
      .filter((c) => c && (!t || tituloConversa(c, user?.id).toLowerCase().includes(t)));
  }, [estado.ordem, estado.conversas, busca, user?.id]);

  const fechar = () => {
    setEscolhida(null);
    setBusca('');
    setLegenda('');
    onFechar();
  };

  const mandar = async () => {
    if (!documento || !escolhida) return;
    setEnviando(true);
    try {
      await chatApi.enviarDocumento(escolhida, documento.id, gerarIdEnvio(), legenda.trim());
      const conversa = estado.conversas[escolhida];
      const destino = escolhida;
      toast.success(`Documento enviado${conversa ? ` para ${tituloConversa(conversa, user?.id)}` : ''}`, {
        action: {
          label: 'Abrir',
          onClick: () => {
            onAbrirChat?.();
            abrirConversa(destino);
          },
        },
      });
      fechar();
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <Dialog open={!!documento} onOpenChange={(a) => !a && fechar()}>
      <DialogContent className="flex max-h-[90dvh] max-w-md flex-col">
        <DialogHeader>
          <DialogTitle>Enviar no chat</DialogTitle>
          <DialogDescription>Vai uma cópia do arquivo, ligada a este cliente.</DialogDescription>
        </DialogHeader>
        {documento && (
          <p className="flex items-center gap-2 rounded-md bg-muted px-3 py-2 text-sm">
            <FileText size={16} className="shrink-0 text-primary" />
            <span className="truncate">{documento.nomeArquivo}</span>
          </p>
        )}
        <div className="relative">
          <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-muted-foreground" />
          <Input value={busca} onChange={(e) => setBusca(e.target.value)} placeholder="Buscar conversa" className="pl-8" />
        </div>
        <div role="radiogroup" aria-label="Conversa" className="min-h-0 flex-1 space-y-1 overflow-y-auto">
          {conversas.length === 0 ? (
            <p className="py-4 text-center text-sm text-muted-foreground">
              {busca ? 'Nenhuma conversa encontrada.' : 'Você ainda não tem conversas no chat.'}
            </p>
          ) : (
            conversas.map((c) => {
              const titulo = tituloConversa(c, user?.id);
              return (
                <button
                  key={c.id}
                  type="button"
                  role="radio"
                  aria-checked={escolhida === c.id}
                  aria-label={titulo}
                  onClick={() => setEscolhida(c.id)}
                  className={cn(
                    'flex w-full items-center gap-2 rounded-md border px-3 py-2 text-left text-sm',
                    escolhida === c.id ? 'border-primary bg-primary/10' : 'border-transparent hover:bg-muted',
                  )}
                >
                  <span className="truncate">{titulo}</span>
                </button>
              );
            })
          )}
        </div>
        <div className="space-y-1">
          <Label htmlFor="chat-doc-legenda">Legenda</Label>
          <Textarea id="chat-doc-legenda" rows={2} maxLength={4000} value={legenda} placeholder="Opcional"
            onChange={(e) => setLegenda(e.target.value)} className="min-h-[60px]" />
        </div>
        <DialogFooter className="gap-2">
          <Button variant="outline" onClick={fechar}>Cancelar</Button>
          <Button onClick={() => void mandar()} disabled={!escolhida || enviando}>
            {enviando && <Loader2 size={14} className="mr-1 animate-spin" />} Enviar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
