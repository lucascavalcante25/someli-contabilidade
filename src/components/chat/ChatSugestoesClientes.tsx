import { Building2, Loader2 } from 'lucide-react';
import { cn } from '@/lib/utils';
import { nomeDoCliente, type ClienteCitavel } from '@/lib/chatClientes';

interface Props {
  carregando: boolean;
  erro: boolean;
  sugestoes: ClienteCitavel[];
  indice: number;
  /** Nenhum cliente na alçada de quem escreve (lista vazia mesmo sem filtro). */
  semClientes?: boolean;
  onEscolher: (c: ClienteCitavel) => void;
}

/** Lista que abre acima do campo ao digitar #. Só aparecem os clientes na alçada de quem escreve. */
export default function ChatSugestoesClientes({ carregando, erro, sugestoes, indice, semClientes, onEscolher }: Props) {
  return (
    <div className="absolute inset-x-2 bottom-full z-30 mb-1 overflow-hidden rounded-md border bg-popover text-popover-foreground shadow-lg">
      <p className="border-b px-3 py-1 text-[11px] text-muted-foreground">Citar cliente</p>
      {carregando ? (
        <p className="flex items-center gap-2 px-3 py-2 text-sm text-muted-foreground"><Loader2 size={14} className="animate-spin" /> Carregando clientes…</p>
      ) : erro ? (
        <p className="px-3 py-2 text-sm text-destructive">Não foi possível carregar os clientes. Tente de novo.</p>
      ) : sugestoes.length === 0 ? (
        <p className="px-3 py-2 text-sm text-muted-foreground">
          {semClientes ? 'Você não tem clientes na sua alçada para citar.' : 'Nenhum cliente encontrado.'}
        </p>
      ) : (
        <ul role="listbox" aria-label="Clientes" className="max-h-56 overflow-y-auto py-1">
          {sugestoes.map((c, i) => (
            <li
              key={c.id}
              role="option"
              aria-selected={i === indice}
              // mouseDown: escolhe antes de o campo perder o foco.
              onMouseDown={(e) => {
                e.preventDefault();
                onEscolher(c);
              }}
              className={cn('flex cursor-pointer items-center gap-2 px-3 py-1.5 text-sm', i === indice && 'bg-accent text-accent-foreground')}
            >
              <Building2 size={14} className={cn('shrink-0', i === indice ? 'text-accent-foreground' : 'text-primary')} />
              <span className="min-w-0">
                <span className="block truncate font-medium">{nomeDoCliente(c)}</span>
                {c.nomeFantasia?.trim() && (
                  <span className={cn('block truncate text-[11px]', i === indice ? 'text-accent-foreground/85' : 'text-muted-foreground')}>
                    {c.razaoSocial}
                  </span>
                )}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
