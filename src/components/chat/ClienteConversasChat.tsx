import { useCallback, useEffect, useState } from 'react';
import { Lock, MessageCircle, RotateCw, WifiOff } from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { chatApi, classificarErroChat, horaDaLista, type ErroChat } from '@/lib/chat';
import { previaMensagem, tituloConversa, type ChatMensagem } from '@/lib/chatEstado';

/**
 * "Conversas" na ficha do cliente: mensagens do chat que citam o cliente (# ou documento da aba Docs),
 * só das conversas de quem está vendo. O backend confere a alçada; aqui só se mostra o resultado.
 */
interface Props {
  clienteId: number;
  /** Chamado antes de abrir o chat: a ficha aberta como janela fecha, senão cobre o chat. */
  onAbrirChat?: () => void;
}

export default function ClienteConversasChat({ clienteId, onAbrirChat }: Props) {
  const { user } = useAuth();
  const { habilitado, irParaMensagem, estado } = useChat();
  const [lista, setLista] = useState<ChatMensagem[] | null>(null);
  const [erro, setErro] = useState<ErroChat | null>(null);

  const carregar = useCallback(() => {
    setLista(null);
    setErro(null);
    chatApi.conversasDoCliente(clienteId)
      .then(setLista)
      .catch((e) => setErro(classificarErroChat(e)));
  }, [clienteId]);

  useEffect(() => {
    if (habilitado) carregar();
  }, [habilitado, carregar]);

  if (!habilitado) return null;

  return (
    <Card>
      <CardHeader className="pb-2">
        <CardTitle className="flex items-center gap-2 text-base">
          <MessageCircle size={16} className="text-primary" /> Conversas
        </CardTitle>
      </CardHeader>
      <CardContent>
        {erro ? (
          <div className="flex flex-col items-start gap-2 text-sm text-muted-foreground" role="alert">
            <p className="flex items-center gap-2">
              {erro.tipo === 'permissao' ? <Lock size={14} /> : <WifiOff size={14} />} {erro.mensagem}
            </p>
            {erro.tipo !== 'permissao' && (
              <Button variant="outline" size="sm" onClick={carregar}><RotateCw size={14} className="mr-1" /> Tentar de novo</Button>
            )}
          </div>
        ) : !lista ? (
          <div className="space-y-2" aria-label="Carregando conversas">
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : lista.length === 0 ? (
          <p className="text-sm text-muted-foreground">
            Ninguém citou este cliente no chat ainda. Para citar, digite # e o nome do cliente numa conversa.
          </p>
        ) : (
          <ul className="divide-y">
            {lista.map((m) => {
              const conversa = estado.conversas[m.conversaId];
              const titulo = conversa ? tituloConversa(conversa, user?.id) : 'Conversa';
              // "Você: …" ou "Bruno: …", como na lista de conversas.
              const previa = previaMensagem(m, user?.id, true);
              return (
                <li key={m.id}>
                  <button
                    type="button"
                    onClick={() => {
                      onAbrirChat?.();
                      void irParaMensagem(m.conversaId, m.id);
                    }}
                    className="flex w-full items-start gap-2 py-2 text-left hover:bg-muted/50"
                    aria-label={`${titulo}: ${previa}. Abrir no chat`}
                  >
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-medium">{titulo}</span>
                      <span className="block truncate text-xs text-muted-foreground">{previa}</span>
                    </span>
                    <span className="shrink-0 text-[11px] text-muted-foreground">{horaDaLista(m.enviadaEm)}</span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}
