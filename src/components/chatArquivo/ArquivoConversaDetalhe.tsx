import { useInfiniteQuery } from '@tanstack/react-query';
import { ArrowLeft, Download, Eraser, Loader2, Paperclip, Pencil, Trash2, WifiOff } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Button } from '@/components/ui/button';
import { agruparPorData, classificarErroChat, horaCurta, rotuloData } from '@/lib/chat';
import {
  chatArquivoApi,
  rotuloAcao,
  tamanhoLegivel,
  type ArquivoAnexo,
  type ArquivoDetalhe,
  type ArquivoMensagem,
} from '@/lib/chatArquivo';

interface Props {
  conversaId: number;
  onVoltar: () => void;
}

/** Histórico completo de uma conversa, só leitura, com o que foi editado ou apagado em destaque. */
export default function ArquivoConversaDetalhe({ conversaId, onVoltar }: Props) {
  const consulta = useInfiniteQuery({
    queryKey: ['arquivo-chat', 'detalhe', conversaId],
    queryFn: ({ pageParam }) => chatArquivoApi.detalhe(conversaId, pageParam),
    initialPageParam: undefined as number | undefined,
    getNextPageParam: (ultima: ArquivoDetalhe) =>
      ultima.maisAntigas && ultima.mensagens.length > 0 ? ultima.mensagens[0].id : undefined,
  });
  const rolagem = useRef<HTMLDivElement>(null);
  const carregou = consulta.isSuccess;

  // Abre no fim, como no chat: as mensagens mais novas ficam à vista.
  useEffect(() => {
    if (carregou && rolagem.current) rolagem.current.scrollTop = rolagem.current.scrollHeight;
  }, [carregou]);

  if (consulta.isPending) {
    return (
      <div className="flex items-center gap-2 p-6 text-sm text-muted-foreground">
        <Loader2 className="h-4 w-4 animate-spin" /> Carregando conversa…
      </div>
    );
  }

  if (consulta.isError) {
    const erro = classificarErroChat(consulta.error);
    return (
      <div className="p-6 text-sm">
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
  }

  const paginas = consulta.data.pages;
  const conversa = paginas[0].conversa;
  // Páginas chegam da mais nova para a mais antiga; cada uma já vem em ordem crescente.
  const mensagens = [...paginas].reverse().flatMap((p) => p.mensagens);
  const eventos = paginas[0].eventos;

  return (
    <div className="flex h-full min-w-0 flex-col">
      <div className="flex items-center gap-2 border-b px-3 py-3">
        <Button variant="ghost" size="icon" className="md:hidden" onClick={onVoltar} aria-label="Voltar para a lista">
          <ArrowLeft className="h-4 w-4" />
        </Button>
        <div className="min-w-0">
          <h2 className="truncate font-semibold">{conversa.nome}</h2>
          <p className="truncate text-xs text-muted-foreground">{conversa.participantes.join(', ')}</p>
        </div>
      </div>

      {eventos.length > 0 && (
        <ul className="space-y-1 border-b bg-amber-50 px-4 py-2 text-xs text-amber-900 dark:bg-amber-950/40 dark:text-amber-200">
          {eventos.map((e, i) => (
            <li key={`${e.em}-${i}`} className="flex items-start gap-1.5">
              <Eraser className="mt-0.5 h-3.5 w-3.5 shrink-0" />
              <span>
                {e.usuarioNome} {rotuloAcao(e.acao)} · {rotuloData(e.em)}, {horaCurta(e.em)}
              </span>
            </li>
          ))}
        </ul>
      )}

      <div ref={rolagem} className="flex-1 space-y-4 overflow-y-auto px-3 py-4">
        {consulta.hasNextPage && (
          <div className="text-center">
            <Button variant="outline" size="sm" disabled={consulta.isFetchingNextPage}
              onClick={() => consulta.fetchNextPage()}>
              {consulta.isFetchingNextPage && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
              Carregar mensagens anteriores
            </Button>
          </div>
        )}
        {mensagens.length === 0 && (
          <p className="text-center text-sm text-muted-foreground">Nenhuma mensagem nesta conversa.</p>
        )}
        {agruparPorData(mensagens).map((g) => (
          <section key={g.chave} className="space-y-2">
            <p className="text-center text-xs font-medium text-muted-foreground">{g.rotulo}</p>
            {g.itens.map((m) => <MensagemArquivo key={m.id} m={m} />)}
          </section>
        ))}
      </div>
    </div>
  );
}

function MensagemArquivo({ m }: { m: ArquivoMensagem }) {
  const apagada = m.apagadaEm != null;
  return (
    <article className={`rounded-lg border px-3 py-2 text-sm ${apagada ? 'border-destructive/40 bg-destructive/5' : 'bg-card'}`}>
      <header className="mb-1 flex flex-wrap items-baseline gap-x-2 text-xs text-muted-foreground">
        <span className="font-medium text-foreground">{m.remetenteNome}</span>
        <span>{horaCurta(m.enviadaEm)}</span>
        {m.encaminhada && <span>· Encaminhada</span>}
        {m.editadaEm && <span>· Editada</span>}
        {apagada && (
          <span className="inline-flex items-center gap-1 font-medium text-destructive">
            <Trash2 className="h-3 w-3" /> Apagada para todos às {horaCurta(m.apagadaEm as string)}
          </span>
        )}
      </header>
      {m.texto && <p className="whitespace-pre-wrap break-words">{m.texto}</p>}
      {m.versoes.filter((v) => v.texto != null && v.texto !== '').map((v, i) => (
        <div key={`${v.em}-${i}`} className="mt-2 rounded border-l-2 border-amber-500 bg-amber-50 px-2 py-1 dark:bg-amber-950/40">
          <p className="flex items-center gap-1 text-[11px] font-medium text-amber-800 dark:text-amber-200">
            {v.acao === 'EDITADA' ? <Pencil className="h-3 w-3" /> : <Trash2 className="h-3 w-3" />}
            {rotuloAcao(v.acao)} ({horaCurta(v.em)})
          </p>
          <p className="whitespace-pre-wrap break-words">{v.texto}</p>
        </div>
      ))}
      {m.anexos.map((a, i) => <AnexoArquivo key={`${a.anexoId ?? a.historicoId}-${i}`} a={a} />)}
    </article>
  );
}

function AnexoArquivo({ a }: { a: ArquivoAnexo }) {
  const [estado, setEstado] = useState<'parado' | 'baixando' | 'erro'>('parado');
  const nome = a.nome ?? 'arquivo';
  const baixar = async () => {
    setEstado('baixando');
    try {
      await chatArquivoApi.baixar(a);
      setEstado('parado');
    } catch {
      setEstado('erro');
    }
  };
  return (
    <div className="mt-2 flex min-w-0 items-center gap-2 rounded border bg-muted/40 px-2 py-1.5">
      <Paperclip className="h-4 w-4 shrink-0 text-muted-foreground" />
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm">{nome}</p>
        <p className="text-[11px] text-muted-foreground">
          {tamanhoLegivel(a.tamanho)}{a.apagado ? ' · arquivo apagado, guardado no arquivo' : ''}
          {estado === 'erro' && <span className="text-destructive"> · não foi possível baixar</span>}
        </p>
      </div>
      <Button variant="ghost" size="icon" onClick={baixar} disabled={estado === 'baixando'} aria-label={`Baixar ${nome}`}>
        {estado === 'baixando' ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
      </Button>
    </div>
  );
}
