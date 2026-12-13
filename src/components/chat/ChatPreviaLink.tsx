import { useEffect, useState } from 'react';
import { Globe } from 'lucide-react';
import type { ChatPreviaLink as Previa } from '@/lib/chat';

/** Cartão do link, só com texto: nenhuma imagem de terceiros é carregada no navegador. */
export default function ChatPreviaLink({ url, mensagemId, buscar }: {
  url: string;
  mensagemId: number;
  buscar: (url: string) => Promise<Previa | null>;
}) {
  const [previa, setPrevia] = useState<Previa | null>(null);

  useEffect(() => {
    let ativo = true;
    buscar(url).then((p) => ativo && setPrevia(p)).catch(() => undefined);
    return () => {
      ativo = false;
    };
  }, [url, buscar]);

  if (!previa) return null;
  return (
    <a href={url} target="_blank" rel="noopener noreferrer" data-testid={`previa-link-${mensagemId}`}
      className="mt-1 block rounded-md border-l-4 border-primary/60 bg-background/70 px-2 py-1.5 text-xs hover:bg-background">
      <span className="flex items-center gap-1 text-[11px] text-muted-foreground"><Globe size={11} /> {previa.site}</span>
      <span className="line-clamp-2 font-semibold text-foreground">{previa.titulo}</span>
      {previa.descricao && <span className="line-clamp-2 text-muted-foreground">{previa.descricao}</span>}
    </a>
  );
}
