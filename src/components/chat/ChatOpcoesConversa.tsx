import { toast } from 'sonner';
import { Archive, ArchiveRestore, Bell, BellOff, MoreVertical, Pin, PinOff } from 'lucide-react';
import { Button } from '@/components/ui/button';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuSub,
  DropdownMenuSubContent,
  DropdownMenuSubTrigger,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { classificarErroChat, type OpcaoSilenciar } from '@/lib/chat';
import { estaSilenciada } from '@/lib/chatAvisos';
import type { ChatConversa } from '@/lib/chatEstado';
import { cn } from '@/lib/utils';

type Preferencias = { silenciar?: OpcaoSilenciar; fixada?: boolean; arquivada?: boolean };

const OPCOES_SILENCIAR: { valor: OpcaoSilenciar; rotulo: string }[] = [
  { valor: 'OITO_HORAS', rotulo: 'Por 8 horas' },
  { valor: 'UMA_SEMANA', rotulo: 'Por 1 semana' },
  { valor: 'SEMPRE', rotulo: 'Sempre' },
];

const SUCESSO: Record<string, string> = {
  fixada: 'Conversa fixada no topo',
  desfixada: 'Conversa desafixada',
  arquivada: 'Conversa arquivada',
  desarquivada: 'Conversa de volta à lista',
  silenciada: 'Conversa silenciada',
  som: 'Avisos reativados',
};

/** Fixar, silenciar e arquivar uma conversa (só para quem escolhe). */
export default function ChatOpcoesConversa({ c, titulo, onPreferencias, className, alinhamento = 'end' }: {
  c: ChatConversa;
  titulo: string;
  onPreferencias: (conversaId: number, p: Preferencias) => Promise<void>;
  className?: string;
  alinhamento?: 'start' | 'end';
}) {
  const silenciada = estaSilenciada(c);

  const mudar = async (p: Preferencias, chave: keyof typeof SUCESSO) => {
    try {
      await onPreferencias(c.id, p);
      toast.success(SUCESSO[chave]);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    }
  };

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" className={cn('h-8 w-8 shrink-0', className)} aria-label={`Opções da conversa ${titulo}`}
          onClick={(e) => e.stopPropagation()}>
          <MoreVertical size={16} />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align={alinhamento} className="w-52" onClick={(e) => e.stopPropagation()}>
        <DropdownMenuItem onSelect={() => void mudar({ fixada: !c.fixada }, c.fixada ? 'desfixada' : 'fixada')}>
          {c.fixada ? <PinOff size={14} className="mr-2" /> : <Pin size={14} className="mr-2" />}
          {c.fixada ? 'Desafixar conversa' : 'Fixar conversa'}
        </DropdownMenuItem>
        {silenciada ? (
          <DropdownMenuItem onSelect={() => void mudar({ silenciar: 'NAO' }, 'som')}>
            <Bell size={14} className="mr-2" /> Reativar avisos
          </DropdownMenuItem>
        ) : (
          <DropdownMenuSub>
            <DropdownMenuSubTrigger><BellOff size={14} className="mr-2" /> Silenciar</DropdownMenuSubTrigger>
            <DropdownMenuSubContent>
              {OPCOES_SILENCIAR.map((o) => (
                <DropdownMenuItem key={o.valor} onSelect={() => void mudar({ silenciar: o.valor }, 'silenciada')}>
                  {o.rotulo}
                </DropdownMenuItem>
              ))}
            </DropdownMenuSubContent>
          </DropdownMenuSub>
        )}
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={() => void mudar({ arquivada: !c.arquivada }, c.arquivada ? 'desarquivada' : 'arquivada')}>
          {c.arquivada ? <ArchiveRestore size={14} className="mr-2" /> : <Archive size={14} className="mr-2" />}
          {c.arquivada ? 'Desarquivar' : 'Arquivar conversa'}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
