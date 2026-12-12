import { Check, CheckCheck, Clock, AlertCircle } from 'lucide-react';
import type { ChatMensagem } from '@/lib/chatEstado';

/** ✓ cinza enviada, ✓✓ cinza entregue, ✓✓ azul lida; relógio enviando; alerta falhou. */
export default function ChatChecks({ m }: { m: ChatMensagem }) {
  if (m.estadoLocal === 'enviando') {
    return <Clock size={13} className="text-muted-foreground" aria-label="Enviando" />;
  }
  if (m.estadoLocal === 'falhou') {
    return <AlertCircle size={13} className="text-destructive" aria-label="Não enviada" />;
  }
  if (m.status === 'LIDA') return <CheckCheck size={15} className="text-sky-500" aria-label="Visualizada" />;
  if (m.status === 'ENTREGUE') return <CheckCheck size={15} className="text-muted-foreground" aria-label="Entregue" />;
  return <Check size={15} className="text-muted-foreground" aria-label="Enviada" />;
}
