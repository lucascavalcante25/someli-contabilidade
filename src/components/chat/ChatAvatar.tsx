import { useEffect, useState } from 'react';
import { cn } from '@/lib/utils';
import { corDoUsuario, iniciais } from '@/lib/chat';
import { aoMudarFoto, fotoDoUsuario } from '@/lib/fotoUsuario';
import type { StatusVisivel } from '@/lib/chatEstado';

const COR_STATUS: Record<StatusVisivel, string> = {
  DISPONIVEL: 'bg-emerald-500',
  OCUPADO: 'bg-red-500',
  AUSENTE: 'bg-amber-400',
  OFFLINE: 'bg-muted-foreground/50',
};

const ROTULO_BOLINHA: Record<StatusVisivel, string> = {
  DISPONIVEL: 'Disponível',
  OCUPADO: 'Ocupado',
  AUSENTE: 'Ausente',
  OFFLINE: 'Offline',
};

interface Props {
  usuarioId?: number;
  nome?: string | null;
  temFoto?: boolean;
  status?: StatusVisivel;
  tamanho?: 'sm' | 'md' | 'lg';
  className?: string;
}

const TAMANHOS = { sm: 'h-8 w-8 text-xs', md: 'h-10 w-10 text-sm', lg: 'h-12 w-12 text-base' };

/** Foto do usuário ou iniciais com cor fixa, com bolinha de status opcional. */
export default function ChatAvatar({ usuarioId, nome, temFoto = true, status, tamanho = 'md', className }: Props) {
  const [url, setUrl] = useState<string | null>(null);
  const [versao, setVersao] = useState(0);

  useEffect(() => aoMudarFoto((id) => id === usuarioId && setVersao((v) => v + 1)), [usuarioId]);

  useEffect(() => {
    let ativo = true;
    setUrl(null);
    if (usuarioId && temFoto) {
      void fotoDoUsuario(usuarioId).then((u) => ativo && setUrl(u));
    }
    return () => {
      ativo = false;
    };
  }, [usuarioId, temFoto, versao]);

  return (
    <span className={cn('relative inline-flex shrink-0', className)}>
      <span
        className={cn('inline-flex items-center justify-center overflow-hidden rounded-full font-semibold text-white', TAMANHOS[tamanho])}
        style={url ? undefined : { backgroundColor: corDoUsuario(usuarioId) }}
        aria-hidden={!nome}
      >
        {url ? <img src={url} alt="" className="h-full w-full object-cover" /> : iniciais(nome)}
      </span>
      {status && (
        <span
          className={cn(
            'absolute bottom-0 right-0 block rounded-full ring-2 ring-background',
            tamanho === 'sm' ? 'h-2.5 w-2.5' : 'h-3 w-3',
            COR_STATUS[status],
          )}
          title={ROTULO_BOLINHA[status]}
        >
          <span className="sr-only">{ROTULO_BOLINHA[status]}</span>
        </span>
      )}
    </span>
  );
}
