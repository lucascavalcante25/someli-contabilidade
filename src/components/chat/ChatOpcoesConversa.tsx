import { useState } from 'react';
import { toast } from 'sonner';
import { Archive, ArchiveRestore, Bell, BellOff, Eraser, MoreVertical, Pin, PinOff, Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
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

const CONFIRMAR = {
  limpar: {
    titulo: 'Limpar esta conversa?',
    texto: 'As mensagens somem só para você; a conversa continua na sua lista. Os outros participantes continuam vendo tudo, e o histórico fica guardado no arquivo do escritório.',
    botao: 'Limpar',
    sucesso: 'Conversa limpa',
  },
  apagar: {
    titulo: 'Apagar esta conversa?',
    texto: 'A conversa e as mensagens somem só para você. Se chegar mensagem nova, ela volta para a lista. Os outros participantes continuam vendo tudo, e o histórico fica guardado no arquivo do escritório.',
    botao: 'Apagar',
    sucesso: 'Conversa apagada',
  },
} as const;

/** Fixar, silenciar, arquivar, limpar e apagar uma conversa (só para quem escolhe). */
export default function ChatOpcoesConversa({ c, titulo, onPreferencias, onLimpar, className, alinhamento = 'end' }: {
  c: ChatConversa;
  titulo: string;
  onPreferencias: (conversaId: number, p: Preferencias) => Promise<void>;
  onLimpar?: (conversaId: number, apagar: boolean) => Promise<void>;
  className?: string;
  alinhamento?: 'start' | 'end';
}) {
  const silenciada = estaSilenciada(c);
  const [confirmar, setConfirmar] = useState<keyof typeof CONFIRMAR | null>(null);

  const limpar = async (acao: keyof typeof CONFIRMAR) => {
    if (!onLimpar) return;
    try {
      await onLimpar(c.id, acao === 'apagar');
      toast.success(CONFIRMAR[acao].sucesso);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    }
  };

  const mudar = async (p: Preferencias, chave: keyof typeof SUCESSO) => {
    try {
      await onPreferencias(c.id, p);
      toast.success(SUCESSO[chave]);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    }
  };

  return (
    <>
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
        {onLimpar && (
          <>
            <DropdownMenuSeparator />
            <DropdownMenuItem onSelect={() => setConfirmar('limpar')}>
              <Eraser size={14} className="mr-2" /> Limpar conversa
            </DropdownMenuItem>
            <DropdownMenuItem className="text-destructive focus:text-destructive" onSelect={() => setConfirmar('apagar')}>
              <Trash2 size={14} className="mr-2" /> Apagar conversa
            </DropdownMenuItem>
          </>
        )}
      </DropdownMenuContent>
    </DropdownMenu>

    <AlertDialog open={confirmar !== null} onOpenChange={(aberto) => { if (!aberto) setConfirmar(null); }}>
      {confirmar && (
        <AlertDialogContent onClick={(e) => e.stopPropagation()}>
          <AlertDialogHeader>
            <AlertDialogTitle>{CONFIRMAR[confirmar].titulo}</AlertDialogTitle>
            <AlertDialogDescription>{CONFIRMAR[confirmar].texto}</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              className={confirmar === 'apagar' ? 'bg-destructive text-destructive-foreground hover:bg-destructive/90' : undefined}
              onClick={() => void limpar(confirmar)}
            >
              {CONFIRMAR[confirmar].botao}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      )}
    </AlertDialog>
    </>
  );
}
