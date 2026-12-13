import { useQuery } from '@tanstack/react-query';
import { History, Loader2, Search, Users, WifiOff } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { classificarErroChat, horaDaLista } from '@/lib/chat';
import { chatArquivoApi } from '@/lib/chatArquivo';
import { cn } from '@/lib/utils';

interface Props {
  selecionada: number | null;
  onSelecionar: (id: number) => void;
}

export default function ArquivoListaConversas({ selecionada, onSelecionar }: Props) {
  const [texto, setTexto] = useState('');
  const [busca, setBusca] = useState('');

  useEffect(() => {
    const t = setTimeout(() => setBusca(texto), 300);
    return () => clearTimeout(t);
  }, [texto]);

  const consulta = useQuery({
    queryKey: ['arquivo-chat', 'conversas', busca],
    queryFn: () => chatArquivoApi.conversas(busca),
  });

  return (
    <div className="flex h-full min-w-0 flex-col">
      <div className="border-b p-3">
        <div className="relative">
          <Search className="pointer-events-none absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
          <Input value={texto} onChange={(e) => setTexto(e.target.value)} placeholder="Buscar por pessoa ou grupo"
            className="pl-8 text-base md:text-sm" aria-label="Buscar conversa" />
        </div>
      </div>
      <div className="flex-1 overflow-y-auto">
        {consulta.isPending && (
          <p className="flex items-center gap-2 p-4 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" /> Carregando conversas…
          </p>
        )}
        {consulta.isError && (() => {
          const erro = classificarErroChat(consulta.error);
          return (
            <div className="p-4 text-sm">
              <p className="flex items-center gap-2 text-destructive">
                {erro.tipo === 'rede' && <WifiOff className="h-4 w-4" />}
                {erro.mensagem}
              </p>
              {erro.tipo !== 'permissao' && (
                <Button variant="outline" size="sm" className="mt-3" onClick={() => consulta.refetch()}>
                  Tentar de novo
                </Button>
              )}
            </div>
          );
        })()}
        {consulta.isSuccess && consulta.data.length === 0 && (
          <p className="p-4 text-sm text-muted-foreground">
            {busca ? 'Nenhuma conversa encontrada.' : 'Ainda não há conversas no chat.'}
          </p>
        )}
        {consulta.isSuccess && (
          <ul>
            {consulta.data.map((c) => (
              <li key={c.id}>
                <button type="button" onClick={() => onSelecionar(c.id)}
                  className={cn('flex w-full min-w-0 items-start gap-2 border-b px-3 py-2.5 text-left hover:bg-muted/60',
                    selecionada === c.id && 'bg-muted')}>
                  {c.tipo === 'GRUPO'
                    ? <Users className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" />
                    : <span className="mt-0.5 h-4 w-4 shrink-0" />}
                  <span className="min-w-0 flex-1">
                    <span className="flex items-baseline gap-2">
                      <span className="truncate text-sm font-medium">{c.nome}</span>
                      <span className="ml-auto shrink-0 text-[11px] text-muted-foreground">
                        {horaDaLista(c.ultimaMensagemEm)}
                      </span>
                    </span>
                    <span className="block truncate text-xs text-muted-foreground">{c.participantes.join(', ')}</span>
                    {c.temHistorico && (
                      <span className="mt-0.5 inline-flex items-center gap-1 text-[11px] text-amber-700 dark:text-amber-300">
                        <History className="h-3 w-3" /> Tem itens apagados ou editados
                      </span>
                    )}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
