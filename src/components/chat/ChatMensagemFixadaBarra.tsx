import { Pin, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import type { ChatResposta } from '@/lib/chatEstado';

/** Mensagem fixada no topo da conversa: toque leva até ela; o X desafixa para todos. */
export default function ChatMensagemFixadaBarra({ fixada, euId, onIr, onDesafixar }: {
  fixada: ChatResposta;
  euId?: number;
  onIr: () => void;
  onDesafixar: () => void;
}) {
  return (
    <div className="flex items-center gap-1 border-b bg-muted/40 pl-3 pr-1">
      <Pin size={14} className="shrink-0 text-primary" />
      <button type="button" onClick={onIr} className="min-w-0 flex-1 py-1.5 text-left text-xs" aria-label={`Ir para a mensagem fixada: ${fixada.texto ?? ''}`}>
        <span className="block font-semibold text-primary">Mensagem fixada</span>
        <span className="block truncate text-muted-foreground">
          {fixada.remetenteId === euId ? 'Você' : fixada.remetenteNome.split(' ')[0]}: {fixada.texto || 'Mensagem'}
        </span>
      </button>
      <Button variant="ghost" size="icon" className="h-8 w-8 shrink-0" onClick={onDesafixar} aria-label="Desafixar mensagem">
        <X size={14} />
      </Button>
    </div>
  );
}
