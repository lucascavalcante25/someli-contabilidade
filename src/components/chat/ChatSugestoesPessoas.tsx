import { cn } from '@/lib/utils';
import type { ChatParticipante } from '@/lib/chatEstado';
import ChatAvatar from './ChatAvatar';

/** Lista que abre acima do campo ao digitar @ num grupo. */
export default function ChatSugestoesPessoas({ sugestoes, indice, onEscolher }: {
  sugestoes: ChatParticipante[];
  indice: number;
  onEscolher: (p: ChatParticipante) => void;
}) {
  return (
    <div className="absolute inset-x-2 bottom-full z-30 mb-1 overflow-hidden rounded-md border bg-popover text-popover-foreground shadow-lg">
      <p className="border-b px-3 py-1 text-[11px] text-muted-foreground">Mencionar</p>
      {sugestoes.length === 0 ? (
        <p className="px-3 py-2 text-sm text-muted-foreground">Ninguém com esse nome no grupo.</p>
      ) : (
        <ul role="listbox" aria-label="Pessoas" className="max-h-56 overflow-y-auto py-1">
          {sugestoes.map((p, i) => (
            <li
              key={p.usuarioId}
              role="option"
              aria-selected={i === indice}
              onMouseDown={(e) => {
                e.preventDefault();
                onEscolher(p);
              }}
              className={cn('flex cursor-pointer items-center gap-2 px-3 py-1.5 text-sm', i === indice && 'bg-accent text-accent-foreground')}
            >
              <ChatAvatar usuarioId={p.usuarioId} nome={p.nome} temFoto={p.temFoto} tamanho="sm" />
              <span className="truncate">{p.nome}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
