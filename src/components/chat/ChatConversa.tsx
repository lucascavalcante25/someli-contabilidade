import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { toast } from 'sonner';
import { ArrowDown, ArrowLeft, ArrowUp, Loader2, Lock, RotateCw, SendHorizontal, WifiOff } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { agruparPorData, classificarErroChat, textoPresenca, type ErroChat } from '@/lib/chat';
import { outroParticipante, tituloConversa, type ChatMensagem } from '@/lib/chatEstado';
import ChatAvatar from './ChatAvatar';
import ChatMensagemBolha from './ChatMensagemBolha';

interface Props {
  conversaId: number;
  onVoltar: () => void;
}

export default function ChatConversa({ conversaId, onVoltar }: Props) {
  const { user } = useAuth();
  const { estado, carregarMensagens, carregarAntigas, enviar, tentarDeNovo, marcarLida, avisarDigitando } = useChat();
  const conversa = estado.conversas[conversaId];
  const mensagens = useMemo(() => estado.mensagens[conversaId] ?? [], [estado.mensagens, conversaId]);
  const temMais = estado.temMais[conversaId] ?? false;
  const carregado = estado.mensagens[conversaId] !== undefined;

  const [erro, setErro] = useState<ErroChat | null>(null);
  const [carregandoAntigas, setCarregandoAntigas] = useState(false);
  const [texto, setTexto] = useState('');
  const [longeDoFim, setLongeDoFim] = useState(false);
  /** Primeira não lida no momento em que a conversa foi aberta (o contador zera logo depois). */
  const [primeiraNaoLida, setPrimeiraNaoLida] = useState<number | null>(conversa?.primeiraNaoLidaId ?? null);
  const [naoLidaVisivel, setNaoLidaVisivel] = useState(false);

  const listaRef = useRef<HTMLDivElement>(null);
  const campoRef = useRef<HTMLTextAreaElement>(null);
  const alturaAntesRef = useRef<number | null>(null);
  const grudadoNoFimRef = useRef(true);
  const estadoTemMaisRef = useRef(temMais);
  estadoTemMaisRef.current = temMais;

  const outro = conversa ? outroParticipante(conversa, user?.id) : undefined;
  const presenca = outro ? estado.presencas[outro.usuarioId] : undefined;
  const digitando = estado.digitando[conversaId];

  const carregar = useCallback(async () => {
    setErro(null);
    try {
      await carregarMensagens(conversaId);
    } catch (e) {
      setErro(classificarErroChat(e));
    }
  }, [carregarMensagens, conversaId]);

  useEffect(() => {
    setPrimeiraNaoLida(estado.conversas[conversaId]?.primeiraNaoLidaId ?? null);
    grudadoNoFimRef.current = true;
    void carregar();
    campoRef.current?.focus();
    // Só ao trocar de conversa.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [conversaId]);

  // Com a conversa na tela, o que chegou conta como lido.
  useEffect(() => {
    if (carregado) marcarLida(conversaId);
  }, [carregado, mensagens.length, conversaId, marcarLida]);

  // Mantém a posição ao carregar páginas antigas; desce ao fim quando chega mensagem e já estava no fim.
  useLayoutEffect(() => {
    const el = listaRef.current;
    if (!el) return;
    if (alturaAntesRef.current !== null) {
      el.scrollTop = el.scrollHeight - alturaAntesRef.current;
      alturaAntesRef.current = null;
      return;
    }
    if (grudadoNoFimRef.current) el.scrollTop = el.scrollHeight;
  }, [mensagens]);

  /** A primeira não lida está na tela (ou abaixo dela)? Se ainda nem foi carregada, não está. */
  const conferirNaoLida = useCallback(() => {
    const el = listaRef.current;
    if (!el || !primeiraNaoLida) return;
    const alvo = el.querySelector<HTMLElement>(`[data-mensagem-id="${primeiraNaoLida}"]`);
    setNaoLidaVisivel(!!alvo && alvo.offsetTop >= el.scrollTop - 20);
  }, [primeiraNaoLida]);

  useEffect(() => {
    if (carregado) conferirNaoLida();
  }, [carregado, mensagens, conferirNaoLida]);

  const aoRolar = async () => {
    const el = listaRef.current;
    if (!el) return;
    const distanciaDoFim = el.scrollHeight - el.scrollTop - el.clientHeight;
    grudadoNoFimRef.current = distanciaDoFim < 60;
    setLongeDoFim(distanciaDoFim > 300);
    conferirNaoLida();
    if (el.scrollTop < 80 && temMais && !carregandoAntigas) {
      setCarregandoAntigas(true);
      alturaAntesRef.current = el.scrollHeight;
      try {
        await carregarAntigas(conversaId);
      } catch (e) {
        alturaAntesRef.current = null;
        toast.error(classificarErroChat(e).mensagem);
      } finally {
        setCarregandoAntigas(false);
      }
    }
  };

  const irParaNaoLida = async () => {
    const achar = () => listaRef.current?.querySelector(`[data-mensagem-id="${primeiraNaoLida}"]`);
    // Se a primeira não lida é mais antiga que a página carregada, busca páginas até ela (no máximo 10).
    for (let i = 0; i < 10 && !achar() && (estadoTemMaisRef.current ?? false); i++) {
      alturaAntesRef.current = listaRef.current?.scrollHeight ?? null;
      try {
        await carregarAntigas(conversaId);
      } catch (e) {
        alturaAntesRef.current = null;
        toast.error(classificarErroChat(e).mensagem);
        return;
      }
      await new Promise((r) => requestAnimationFrame(() => r(null)));
    }
    achar()?.scrollIntoView({ block: 'center' });
    setNaoLidaVisivel(true);
  };

  const irParaFim = () => {
    const el = listaRef.current;
    if (el) el.scrollTo({ top: el.scrollHeight, behavior: 'smooth' });
  };

  const avisarErroEnvio = (e: unknown) => {
    const err = classificarErroChat(e);
    toast.error(err.tipo === 'rede' ? 'Sem conexão: a mensagem não foi enviada. Toque nela para tentar de novo.' : err.mensagem);
  };

  const mandar = () => {
    const limpo = texto.trim();
    if (!limpo) return;
    setTexto('');
    grudadoNoFimRef.current = true;
    enviar(conversaId, limpo).catch(avisarErroEnvio);
    campoRef.current?.focus();
  };

  const repetir = (m: ChatMensagem) => {
    tentarDeNovo(m).catch(avisarErroEnvio);
  };

  // Campo cresce até 5 linhas.
  useLayoutEffect(() => {
    const el = campoRef.current;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 120)}px`;
  }, [texto]);

  const grupos = useMemo(() => agruparPorData(mensagens), [mensagens]);
  const ehGrupo = conversa?.tipo === 'GRUPO';
  const linhaStatus = digitando
    ? ehGrupo ? `${digitando.nome} está digitando…` : 'digitando…'
    : outro?.inativo
      ? 'Usuário inativo'
      : ehGrupo
        ? `${conversa?.participantes.length ?? 0} participantes`
        : textoPresenca(presenca);

  const mostrarBotaoNaoLida = primeiraNaoLida !== null && !naoLidaVisivel;

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <header className="flex items-center gap-2 border-b px-2 py-2">
        <Button variant="ghost" size="icon" onClick={onVoltar} aria-label="Voltar para as conversas" className="h-9 w-9 shrink-0">
          <ArrowLeft size={18} />
        </Button>
        {conversa && (
          <>
            <ChatAvatar
              usuarioId={outro?.usuarioId}
              nome={tituloConversa(conversa, user?.id)}
              temFoto={outro?.temFoto}
              status={outro?.inativo ? undefined : presenca?.status}
              tamanho="sm"
            />
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-semibold">{tituloConversa(conversa, user?.id)}</p>
              <p className={`truncate text-xs ${digitando ? 'text-primary' : 'text-muted-foreground'}`}>{linhaStatus}</p>
            </div>
          </>
        )}
      </header>

      <div className="relative min-h-0 flex-1">
        <div ref={listaRef} onScroll={() => void aoRolar()} className="h-full space-y-1 overflow-y-auto overflow-x-hidden px-3 py-2">
          {erro && !carregado ? (
            <div className="flex h-full flex-col items-center justify-center gap-2 text-center">
              {erro.tipo === 'permissao' ? <Lock className="text-muted-foreground" /> : <WifiOff className="text-muted-foreground" />}
              <p className="text-sm">{erro.mensagem}</p>
              {erro.tipo !== 'permissao' && (
                <Button size="sm" variant="outline" onClick={() => void carregar()}>
                  <RotateCw size={14} className="mr-1" /> Tentar de novo
                </Button>
              )}
            </div>
          ) : !carregado ? (
            <div className="space-y-3 py-2" aria-label="Carregando mensagens">
              <Skeleton className="h-10 w-2/3" />
              <Skeleton className="ml-auto h-10 w-1/2" />
              <Skeleton className="h-10 w-3/5" />
            </div>
          ) : mensagens.length === 0 ? (
            <p className="flex h-full items-center justify-center text-center text-sm text-muted-foreground">
              Nenhuma mensagem ainda. Diga oi!
            </p>
          ) : (
            <>
              {carregandoAntigas && (
                <div className="flex justify-center py-1"><Loader2 size={16} className="animate-spin text-muted-foreground" /></div>
              )}
              {!temMais && !carregandoAntigas && (
                <p className="py-1 text-center text-[11px] text-muted-foreground">Início da conversa</p>
              )}
              {grupos.map((g) => (
                <section key={g.chave} className="space-y-1">
                  <div className="sticky top-0 z-10 flex justify-center py-1">
                    <span className="rounded-full bg-background/90 px-2.5 py-0.5 text-[11px] font-medium text-muted-foreground shadow-sm ring-1 ring-border">
                      {g.rotulo}
                    </span>
                  </div>
                  {g.itens.map((m, i) => (
                    <div key={m.idEnvio ?? m.id} data-mensagem-id={m.id}>
                      {m.id === primeiraNaoLida && (
                        <p className="my-1 text-center text-[11px] font-medium text-primary">Mensagens não lidas</p>
                      )}
                      <ChatMensagemBolha
                        m={m}
                        minha={m.remetenteId === user?.id}
                        mostrarNome={ehGrupo && (i === 0 || g.itens[i - 1].remetenteId !== m.remetenteId)}
                        onTentarDeNovo={repetir}
                      />
                    </div>
                  ))}
                </section>
              ))}
            </>
          )}
        </div>
        {mostrarBotaoNaoLida && (
          <Button size="sm" variant="secondary" onClick={() => void irParaNaoLida()} className="absolute left-1/2 top-9 z-20 -translate-x-1/2 shadow">
            <ArrowUp size={14} className="mr-1" /> Primeira não lida
          </Button>
        )}
        {longeDoFim && (
          <Button size="icon" variant="secondary" onClick={irParaFim} aria-label="Ir para a última mensagem" className="absolute bottom-2 right-3 z-20 h-9 w-9 rounded-full shadow">
            <ArrowDown size={16} />
          </Button>
        )}
      </div>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          mandar();
        }}
        className="flex items-end gap-2 border-t p-2 pb-[max(0.5rem,env(safe-area-inset-bottom))]"
      >
        <textarea
          ref={campoRef}
          value={texto}
          rows={1}
          maxLength={4000}
          disabled={outro?.inativo}
          placeholder={outro?.inativo ? 'Este usuário está inativo' : 'Mensagem (Enter envia, Shift+Enter quebra linha)'}
          aria-label="Escrever mensagem"
          onChange={(e) => {
            setTexto(e.target.value);
            if (e.target.value.trim()) avisarDigitando(conversaId);
          }}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
              e.preventDefault();
              mandar();
            }
          }}
          className="min-h-[40px] flex-1 resize-none rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:opacity-60"
        />
        <Button type="submit" size="icon" className="h-10 w-10 shrink-0" disabled={!texto.trim()} aria-label="Enviar">
          <SendHorizontal size={18} />
        </Button>
      </form>
    </div>
  );
}
