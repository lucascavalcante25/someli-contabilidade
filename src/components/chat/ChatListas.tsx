import { useMemo, useState } from 'react';
import { toast } from 'sonner';
import { Search, WifiOff, Lock, RotateCw, MessageSquarePlus } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { Input } from '@/components/ui/input';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs';
import { classificarErroChat, horaDaLista, textoPresenca } from '@/lib/chat';
import { outroParticipante, tituloConversa, type ChatConversa } from '@/lib/chatEstado';
import { cn } from '@/lib/utils';
import ChatAvatar from './ChatAvatar';
import ChatChecks from './ChatChecks';

function normalizar(s: string) {
  return s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

export default function ChatListas() {
  const { user } = useAuth();
  const { estado, usuarios, carregando, erro, recarregar, abrirConversa, conversarCom } = useChat();
  const [busca, setBusca] = useState('');
  const [aba, setAba] = useState('conversas');
  const termo = normalizar(busca.trim());

  const conversas = useMemo(() => {
    const lista = estado.ordem.map((id) => estado.conversas[id]).filter(Boolean);
    if (!termo) return lista;
    return lista.filter((c) => normalizar(tituloConversa(c, user?.id)).includes(termo));
  }, [estado.ordem, estado.conversas, termo, user?.id]);

  const pessoas = useMemo(
    () => (termo ? usuarios.filter((u) => normalizar(u.nome).includes(termo)) : usuarios),
    [usuarios, termo],
  );

  const abrirCom = async (usuarioId: number) => {
    try {
      await conversarCom(usuarioId);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    }
  };

  if (erro && estado.ordem.length === 0 && usuarios.length === 0) {
    return (
      <div className="flex flex-1 flex-col items-center justify-center gap-3 p-6 text-center">
        {erro.tipo === 'permissao' ? <Lock className="text-muted-foreground" /> : <WifiOff className="text-muted-foreground" />}
        <p className="text-sm font-medium">{erro.tipo === 'permissao' ? 'Sem acesso ao chat' : 'Não foi possível carregar o chat'}</p>
        <p className="text-xs text-muted-foreground">{erro.mensagem}</p>
        {erro.tipo !== 'permissao' && (
          <Button size="sm" variant="outline" onClick={() => void recarregar()}>
            <RotateCw size={14} className="mr-1" /> Tentar de novo
          </Button>
        )}
      </div>
    );
  }

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <div className="px-3 pb-2">
        <div className="relative">
          <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={busca}
            onChange={(e) => setBusca(e.target.value)}
            placeholder="Buscar por nome"
            className="h-9 pl-8"
            aria-label="Buscar conversas e pessoas"
          />
        </div>
      </div>
      <Tabs value={aba} onValueChange={setAba} className="flex min-h-0 flex-1 flex-col">
        <TabsList className="mx-3 grid grid-cols-2">
          <TabsTrigger value="conversas">Conversas</TabsTrigger>
          <TabsTrigger value="pessoas">Pessoas</TabsTrigger>
        </TabsList>

        <TabsContent value="conversas" className="mt-2 min-h-0 flex-1 overflow-y-auto">
          {carregando && estado.ordem.length === 0 ? (
            <ListaCarregando />
          ) : conversas.length === 0 ? (
            <div className="flex flex-col items-center gap-2 p-6 text-center text-sm text-muted-foreground">
              <MessageSquarePlus />
              {termo ? 'Nenhuma conversa com esse nome.' : 'Nenhuma conversa ainda.'}
              {!termo && (
                <Button size="sm" variant="outline" onClick={() => setAba('pessoas')}>Começar uma conversa</Button>
              )}
            </div>
          ) : (
            <ul>
              {conversas.map((c) => (
                <ItemConversa key={c.id} c={c} euId={user?.id} onAbrir={() => abrirConversa(c.id)} />
              ))}
            </ul>
          )}
        </TabsContent>

        <TabsContent value="pessoas" className="mt-2 min-h-0 flex-1 overflow-y-auto">
          {carregando && usuarios.length === 0 ? (
            <ListaCarregando />
          ) : pessoas.length === 0 ? (
            <p className="p-6 text-center text-sm text-muted-foreground">
              {termo ? 'Ninguém com esse nome.' : 'Nenhum outro usuário ativo.'}
            </p>
          ) : (
            <ul>
              {pessoas.map((u) => {
                const p = estado.presencas[u.id] ?? u.presenca;
                return (
                  <li key={u.id}>
                    <button
                      type="button"
                      onClick={() => void abrirCom(u.id)}
                      className="flex w-full items-center gap-3 px-3 py-2 text-left hover:bg-muted"
                    >
                      <ChatAvatar usuarioId={u.id} nome={u.nome} temFoto={u.temFoto} status={p.status} />
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-medium">{u.nome}</span>
                        <span className="block truncate text-xs text-muted-foreground">{p.frase || textoPresenca(p)}</span>
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </TabsContent>
      </Tabs>
    </div>
  );
}

function ItemConversa({ c, euId, onAbrir }: { c: ChatConversa; euId?: number; onAbrir: () => void }) {
  const { estado } = useChat();
  const outro = outroParticipante(c, euId);
  const presenca = outro ? estado.presencas[outro.usuarioId] : undefined;
  const u = c.ultimaMensagem;
  const digitando = estado.digitando[c.id];
  const previa = digitando
    ? 'digitando…'
    : !u
      ? 'Sem mensagens'
      : u.apagada
        ? 'Mensagem apagada'
        : `${u.remetenteId === euId ? 'Você: ' : ''}${u.texto ?? ''}`;
  return (
    <li>
      <button type="button" onClick={onAbrir} className="flex w-full items-center gap-3 px-3 py-2 text-left hover:bg-muted">
        <ChatAvatar
          usuarioId={outro?.usuarioId}
          nome={tituloConversa(c, euId)}
          temFoto={outro?.temFoto}
          status={outro?.inativo ? undefined : presenca?.status}
        />
        <span className="min-w-0 flex-1">
          <span className="flex items-baseline gap-2">
            <span className={cn('flex-1 truncate text-sm', c.naoLidas > 0 ? 'font-semibold' : 'font-medium')}>
              {tituloConversa(c, euId)}
            </span>
            <span className={cn('shrink-0 text-[11px]', c.naoLidas > 0 ? 'text-primary' : 'text-muted-foreground')}>
              {horaDaLista(c.ultimaMensagemEm)}
            </span>
          </span>
          <span className="flex items-center gap-1">
            {u && u.remetenteId === euId && !digitando && <ChatChecks m={u} />}
            <span className={cn('flex-1 truncate text-xs', digitando ? 'text-primary' : 'text-muted-foreground')}>{previa}</span>
            {c.naoLidas > 0 && (
              <span className="flex h-5 min-w-5 items-center justify-center rounded-full bg-primary px-1.5 text-[11px] font-semibold text-primary-foreground">
                {c.naoLidas > 99 ? '99+' : c.naoLidas}
                <span className="sr-only"> não lidas</span>
              </span>
            )}
          </span>
        </span>
      </button>
    </li>
  );
}

function ListaCarregando() {
  return (
    <div className="space-y-3 p-3" aria-label="Carregando">
      {[0, 1, 2, 3].map((i) => (
        <div key={i} className="flex items-center gap-3">
          <Skeleton className="h-10 w-10 rounded-full" />
          <div className="flex-1 space-y-1.5">
            <Skeleton className="h-3 w-2/3" />
            <Skeleton className="h-3 w-1/2" />
          </div>
        </div>
      ))}
    </div>
  );
}
