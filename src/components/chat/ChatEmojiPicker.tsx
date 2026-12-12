import { useState } from 'react';
import { Smile } from 'lucide-react';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover';
import { Button } from '@/components/ui/button';
import { CATEGORIAS_EMOJI } from '@/lib/chatEmojis';
import { cn } from '@/lib/utils';

interface Props {
  onEscolher: (emoji: string) => void;
  rotulo?: string;
  /** Botão próprio (por exemplo, o "+" das reações). Sem ele, mostra o rosto sorridente. */
  gatilho?: React.ReactNode;
  disabled?: boolean;
}

/** Seletor de emojis por categoria, com lista própria (sem biblioteca externa). */
export default function ChatEmojiPicker({ onEscolher, rotulo = 'Inserir emoji', gatilho, disabled }: Props) {
  const [aberto, setAberto] = useState(false);
  const [categoria, setCategoria] = useState(0);
  return (
    <Popover open={aberto} onOpenChange={setAberto}>
      <PopoverTrigger asChild disabled={disabled}>
        {gatilho ?? (
          <Button type="button" variant="ghost" size="icon" className="h-10 w-10 shrink-0" aria-label={rotulo}>
            <Smile size={18} />
          </Button>
        )}
      </PopoverTrigger>
      <PopoverContent align="start" side="top" className="w-[min(18rem,calc(100vw-1.5rem))] p-2">
        <div role="tablist" aria-label="Categorias de emoji" className="mb-2 flex gap-1 overflow-x-auto">
          {CATEGORIAS_EMOJI.map((c, i) => (
            <button
              key={c.nome}
              type="button"
              role="tab"
              aria-selected={i === categoria}
              onClick={() => setCategoria(i)}
              className={cn(
                'shrink-0 rounded-md px-2 py-1 text-xs',
                i === categoria ? 'bg-primary/10 font-semibold text-primary' : 'text-muted-foreground hover:bg-muted',
              )}
            >
              {c.nome}
            </button>
          ))}
        </div>
        <div className="grid max-h-48 grid-cols-8 gap-0.5 overflow-y-auto">
          {CATEGORIAS_EMOJI[categoria].emojis.map((e) => (
            <button
              key={e}
              type="button"
              onClick={() => {
                onEscolher(e);
                setAberto(false);
              }}
              className="rounded-md p-1 text-xl leading-none hover:bg-muted"
              aria-label={`Emoji ${e}`}
            >
              {e}
            </button>
          ))}
        </div>
      </PopoverContent>
    </Popover>
  );
}
