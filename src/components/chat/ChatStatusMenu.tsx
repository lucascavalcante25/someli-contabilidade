import { useEffect, useState } from 'react';
import { toast } from 'sonner';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover';
import { Input } from '@/components/ui/input';
import { Button } from '@/components/ui/button';
import { Switch } from '@/components/ui/switch';
import { Label } from '@/components/ui/label';
import { classificarErroChat, ROTULO_STATUS, type StatusEscolhido } from '@/lib/chat';
import type { StatusVisivel } from '@/lib/chatEstado';
import { cn } from '@/lib/utils';
import ChatAvatar from './ChatAvatar';

const OPCOES: { valor: StatusEscolhido; cor: string; ajuda: string }[] = [
  { valor: 'DISPONIVEL', cor: 'bg-emerald-500', ajuda: 'Recebe tudo normalmente' },
  { valor: 'OCUPADO', cor: 'bg-red-500', ajuda: 'Sem avisos sonoros' },
  { valor: 'AUSENTE', cor: 'bg-amber-400', ajuda: 'Aparece como ausente' },
  { valor: 'INVISIVEL', cor: 'bg-muted-foreground/50', ajuda: 'Aparece offline para os outros' },
];

function bolinha(s: StatusEscolhido): StatusVisivel {
  return s === 'INVISIVEL' ? 'OFFLINE' : s;
}

/** Meu status, frase e preferências de privacidade. */
export default function ChatStatusMenu() {
  const { user } = useAuth();
  const { minhaPresenca, atualizarPresenca } = useChat();
  const [frase, setFrase] = useState('');
  const [salvando, setSalvando] = useState(false);

  useEffect(() => setFrase(minhaPresenca?.frase ?? ''), [minhaPresenca?.frase]);

  const salvar = async (p: Parameters<typeof atualizarPresenca>[0]) => {
    setSalvando(true);
    try {
      await atualizarPresenca(p);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    } finally {
      setSalvando(false);
    }
  };

  const status = minhaPresenca?.status ?? 'DISPONIVEL';

  return (
    <Popover>
      <PopoverTrigger asChild>
        <button
          type="button"
          className="flex min-w-0 flex-1 items-center gap-2 rounded-md p-1 text-left hover:bg-muted"
          aria-label="Meu status no chat"
          disabled={!minhaPresenca}
        >
          <ChatAvatar usuarioId={user?.id} nome={user?.nome} temFoto={!!user?.fotoUrl} status={bolinha(status)} tamanho="sm" />
          <span className="min-w-0">
            <span className="block truncate text-sm font-medium">{ROTULO_STATUS[status]}</span>
            <span className="block truncate text-xs text-muted-foreground">{minhaPresenca?.frase || 'Definir uma frase de status'}</span>
          </span>
        </button>
      </PopoverTrigger>
      <PopoverContent align="start" className="w-[min(18rem,calc(100vw-2rem))] space-y-3">
        <div className="space-y-1" role="radiogroup" aria-label="Status">
          {OPCOES.map((o) => (
            <button
              key={o.valor}
              type="button"
              role="radio"
              aria-checked={status === o.valor}
              disabled={salvando}
              onClick={() => void salvar({ status: o.valor })}
              className={cn('flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm hover:bg-muted', status === o.valor && 'bg-muted')}
            >
              <span className={cn('h-2.5 w-2.5 rounded-full', o.cor)} />
              <span className="flex-1">
                <span className="block font-medium">{ROTULO_STATUS[o.valor]}</span>
                <span className="block text-xs text-muted-foreground">{o.ajuda}</span>
              </span>
            </button>
          ))}
        </div>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            void salvar({ frase: frase.trim() || null });
          }}
          className="space-y-1"
        >
          <Label htmlFor="chat-frase" className="text-xs">Frase de status</Label>
          <Input
            id="chat-frase"
            value={frase}
            maxLength={140}
            placeholder="Ex.: Fechando a folha até as 16h"
            onChange={(e) => setFrase(e.target.value)}
            onBlur={() => frase.trim() !== (minhaPresenca?.frase ?? '') && void salvar({ frase: frase.trim() || null })}
          />
        </form>
        <div className="flex items-center justify-between gap-2">
          <Label htmlFor="chat-ocultar" className="text-xs leading-snug">
            Esconder meu “visto por último”
            <span className="block font-normal text-muted-foreground">Você também deixa de ver o dos outros.</span>
          </Label>
          <Switch
            id="chat-ocultar"
            checked={!!minhaPresenca?.ocultarVistoPorUltimo}
            disabled={salvando}
            onCheckedChange={(v) => void salvar({ ocultarVistoPorUltimo: v })}
          />
        </div>
        <div className="flex items-center justify-between gap-2">
          <Label htmlFor="chat-som" className="text-xs">Som de nova mensagem</Label>
          <Switch
            id="chat-som"
            checked={!!minhaPresenca?.somAtivo}
            disabled={salvando}
            onCheckedChange={(v) => void salvar({ somAtivo: v })}
          />
        </div>
        <ChatPermissaoAvisos />
      </PopoverContent>
    </Popover>
  );
}

/** Notificação do navegador quando a aba está em segundo plano. O pedido precisa sair de um clique. */
function ChatPermissaoAvisos() {
  const { permissaoAvisos, pedirPermissaoAvisos } = useChat();
  if (permissaoAvisos === 'indisponivel') return null;
  return (
    <div className="flex items-center justify-between gap-2 text-xs">
      <span className="leading-snug">
        Notificações na área de trabalho
        <span className="block text-muted-foreground">
          {permissaoAvisos === 'granted'
            ? 'Ativadas. Avisam quando o Someli está em outra aba.'
            : permissaoAvisos === 'denied'
              ? 'Bloqueadas no navegador. Libere no cadeado ao lado do endereço.'
              : 'Avisam quando o Someli está em outra aba.'}
        </span>
      </span>
      {permissaoAvisos === 'default' && (
        <Button type="button" size="sm" variant="outline" className="h-7 shrink-0" onClick={() => void pedirPermissaoAvisos()}>
          Ativar
        </Button>
      )}
    </div>
  );
}
