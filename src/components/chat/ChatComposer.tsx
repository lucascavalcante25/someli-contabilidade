import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Camera, Check, CornerUpLeft, Mic, Paperclip, Pencil, SendHorizontal, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import type { ChatClienteRef, ChatMensagem, ChatParticipante } from '@/lib/chatEstado';
import { aplicarMencao, mencaoAberta, mencoesNoTexto, sugerirPessoas, type MencaoAberta } from '@/lib/chatMencoes';
import ChatSugestoesPessoas from './ChatSugestoesPessoas';
import { chatApi } from '@/lib/chat';
import {
  aplicarCitacao, citacaoAberta, clienteAindaCitado, nomeDoCliente, sugerirClientes,
  type CitacaoAberta, type ClienteCitavel,
} from '@/lib/chatClientes';
import ChatSugestoesClientes from './ChatSugestoesClientes';
import { ACEITOS } from '@/lib/chatAnexos';
import ChatEmojiPicker from './ChatEmojiPicker';
import ChatGravadorAudio from './ChatGravadorAudio';

interface Props {
  desabilitado?: boolean;
  placeholder: string;
  respondendo: ChatMensagem | null;
  editando: ChatMensagem | null;
  euId?: number;
  onCancelar: () => void;
  onEnviar: (texto: string, cliente: ChatClienteRef | null, mencoes: number[]) => void;
  /** Só em grupo: quem pode ser mencionado com @. */
  participantes?: ChatParticipante[];
  onSalvarEdicao: (texto: string) => void;
  onDigitando: () => void;
  /** Arquivos escolhidos, colados ou fotografados: o pai mostra a prévia antes de enviar. */
  onAnexar: (arquivos: File[]) => void;
  onEnviarAudio: (arquivo: File, duracaoSegundos: number) => void;
  onErro: (mensagem: string) => void;
  /** Lista de clientes para o #; trocada nos testes. */
  buscarClientes?: () => Promise<ClienteCitavel[]>;
}

/** Campo de mensagem: Enter envia, Shift+Enter quebra linha, Esc cancela resposta ou edição. */
export default function ChatComposer({
  desabilitado, placeholder, respondendo, editando, euId, onCancelar, onEnviar, onSalvarEdicao, onDigitando,
  onAnexar, onEnviarAudio, onErro, buscarClientes = chatApi.clientesParaCitar, participantes,
}: Props) {
  const [texto, setTexto] = useState('');
  const [citacao, setCitacao] = useState<CitacaoAberta | null>(null);
  const [clientes, setClientes] = useState<ClienteCitavel[] | null>(null);
  const [erroClientes, setErroClientes] = useState(false);
  const [indice, setIndice] = useState(0);
  const [citado, setCitado] = useState<ChatClienteRef | null>(null);
  const [mencao, setMencao] = useState<MencaoAberta | null>(null);
  const [mencionados, setMencionados] = useState<ChatParticipante[]>([]);
  const carregandoClientesRef = useRef(false);
  const [gravando, setGravando] = useState(false);
  const arquivosRef = useRef<HTMLInputElement>(null);
  const cameraRef = useRef<HTMLInputElement>(null);

  const escolhidos = (lista: FileList | null) => {
    const arquivos = lista ? Array.from(lista) : [];
    if (arquivos.length) onAnexar(arquivos);
  };
  const campoRef = useRef<HTMLTextAreaElement>(null);

  useEffect(() => {
    if (editando) setTexto(editando.texto ?? '');
    if (editando || respondendo) campoRef.current?.focus();
  }, [editando, respondendo]);

  useLayoutEffect(() => {
    const el = campoRef.current;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 120)}px`;
  }, [texto]);

  const carregarClientes = () => {
    if (clientes || carregandoClientesRef.current) return;
    carregandoClientesRef.current = true;
    setErroClientes(false);
    buscarClientes()
      .then(setClientes)
      .catch(() => setErroClientes(true))
      .finally(() => {
        carregandoClientesRef.current = false;
      });
  };

  const sugestoesPessoas = mencao && participantes ? sugerirPessoas(participantes, mencao.termo, euId) : [];
  const listaPessoas = !!mencao && !!participantes && !editando;
  const sugestoes = citacao && clientes ? sugerirClientes(clientes, citacao.termo) : [];
  const listaClientes = !!citacao && !editando;
  const listaAberta = listaClientes || listaPessoas;
  const qtdSugestoes = listaPessoas ? sugestoesPessoas.length : sugestoes.length;

  const escolherPessoa = (p: ChatParticipante) => {
    if (!mencao) return;
    const r = aplicarMencao(texto, mencao, p.nome);
    setTexto(r.texto);
    setMencionados((atual) => (atual.some((x) => x.usuarioId === p.usuarioId) ? atual : [...atual, p]));
    setMencao(null);
    requestAnimationFrame(() => {
      campoRef.current?.focus();
      campoRef.current?.setSelectionRange(r.cursor, r.cursor);
    });
  };

  const escolherCliente = (c: ClienteCitavel) => {
    if (!citacao) return;
    const nome = nomeDoCliente(c);
    const r = aplicarCitacao(texto, citacao, nome);
    setTexto(r.texto);
    setCitado({ id: c.id, nome });
    setCitacao(null);
    requestAnimationFrame(() => {
      campoRef.current?.focus();
      campoRef.current?.setSelectionRange(r.cursor, r.cursor);
    });
  };

  const mandar = () => {
    const limpo = texto.trim();
    if (!limpo) return;
    setTexto('');
    setCitacao(null);
    setMencao(null);
    if (editando) onSalvarEdicao(limpo);
    else onEnviar(limpo, citado && clienteAindaCitado(limpo, citado.nome) ? citado : null, mencoesNoTexto(limpo, mencionados));
    setCitado(null);
    setMencionados([]);
    campoRef.current?.focus();
  };

  const cancelar = () => {
    if (editando) setTexto('');
    onCancelar();
  };

  const inserirEmoji = (e: string) => {
    const el = campoRef.current;
    const ini = el?.selectionStart ?? texto.length;
    const fim = el?.selectionEnd ?? texto.length;
    const novo = texto.slice(0, ini) + e + texto.slice(fim);
    setTexto(novo);
    requestAnimationFrame(() => {
      el?.focus();
      el?.setSelectionRange(ini + e.length, ini + e.length);
    });
  };

  const barra = editando ?? respondendo;

  return (
    <div className="relative border-t pb-[max(0.5rem,env(safe-area-inset-bottom))]">
      {listaPessoas && (
        <ChatSugestoesPessoas sugestoes={sugestoesPessoas} indice={Math.min(indice, Math.max(sugestoesPessoas.length - 1, 0))}
          onEscolher={escolherPessoa} />
      )}
      {listaClientes && !listaPessoas && (
        <ChatSugestoesClientes
          carregando={!clientes && !erroClientes}
          erro={erroClientes}
          sugestoes={sugestoes}
          indice={Math.min(indice, Math.max(sugestoes.length - 1, 0))}
          semClientes={clientes?.length === 0}
          onEscolher={escolherCliente}
        />
      )}
      {barra && (
        <div className="flex items-center gap-2 border-b bg-muted/40 px-3 py-1.5 text-xs">
          {editando ? <Pencil size={14} className="shrink-0 text-primary" /> : <CornerUpLeft size={14} className="shrink-0 text-primary" />}
          <div className="min-w-0 flex-1">
            <p className="font-semibold text-primary">
              {editando ? 'Editando mensagem' : `Respondendo a ${barra.remetenteId === euId ? 'você' : barra.remetenteNome}`}
            </p>
            {!editando && <p className="truncate text-muted-foreground">{barra.texto}</p>}
          </div>
          <Button type="button" variant="ghost" size="icon" className="h-7 w-7" onClick={cancelar} aria-label={editando ? 'Cancelar edição' : 'Cancelar resposta'}>
            <X size={14} />
          </Button>
        </div>
      )}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          mandar();
        }}
        className="flex items-end gap-1 px-2 pt-2"
      >
        <input ref={arquivosRef} type="file" multiple accept={ACEITOS} className="sr-only" tabIndex={-1}
          aria-label="Escolher arquivos" onChange={(e) => { escolhidos(e.target.files); e.target.value = ''; }} />
        <input ref={cameraRef} type="file" accept="image/*" capture="environment" className="sr-only" tabIndex={-1}
          aria-label="Tirar foto" onChange={(e) => { escolhidos(e.target.files); e.target.value = ''; }} />
        {gravando ? (
          <ChatGravadorAudio
            onFechar={() => setGravando(false)}
            onErro={onErro}
            onEnviar={(arquivo, duracao) => {
              setGravando(false);
              onEnviarAudio(arquivo, duracao);
            }}
          />
        ) : (
          <>
        <ChatEmojiPicker onEscolher={inserirEmoji} disabled={desabilitado} />
        {!editando && (
          <>
            <Button type="button" variant="ghost" size="icon" className="h-10 w-10 shrink-0 text-muted-foreground"
              disabled={desabilitado} onClick={() => arquivosRef.current?.click()} aria-label="Anexar arquivo">
              <Paperclip size={18} />
            </Button>
            <Button type="button" variant="ghost" size="icon" className="h-10 w-10 shrink-0 text-muted-foreground md:hidden"
              disabled={desabilitado} onClick={() => cameraRef.current?.click()} aria-label="Câmera">
              <Camera size={18} />
            </Button>
          </>
        )}
        <textarea
          ref={campoRef}
          value={texto}
          rows={1}
          maxLength={4000}
          disabled={desabilitado}
          placeholder={placeholder}
          aria-label="Escrever mensagem"
          aria-autocomplete="list"
          aria-expanded={listaAberta}
          onChange={(e) => {
            setTexto(e.target.value);
            const aberta = editando ? null : citacaoAberta(e.target.value, e.target.selectionStart ?? e.target.value.length);
            setCitacao(aberta);
            if (aberta) {
              setIndice(0);
              carregarClientes();
            }
            const m = editando || !participantes ? null : mencaoAberta(e.target.value, e.target.selectionStart ?? e.target.value.length);
            setMencao(m);
            if (m) setIndice(0);
            if (e.target.value.trim() && !editando) onDigitando();
          }}
          onPaste={(e) => {
            const arquivos = Array.from(e.clipboardData?.files ?? []);
            if (arquivos.length && !editando) {
              e.preventDefault();
              onAnexar(arquivos);
            }
          }}
          onKeyDown={(e) => {
            if (listaAberta) {
              if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
                e.preventDefault();
                const n = qtdSugestoes;
                if (n) setIndice((i) => (Math.min(i, n - 1) + (e.key === 'ArrowDown' ? 1 : n - 1)) % n);
                return;
              }
              if ((e.key === 'Enter' || e.key === 'Tab') && qtdSugestoes) {
                e.preventDefault();
                if (listaPessoas) escolherPessoa(sugestoesPessoas[Math.min(indice, qtdSugestoes - 1)]);
                else escolherCliente(sugestoes[Math.min(indice, qtdSugestoes - 1)]);
                return;
              }
              if (e.key === 'Escape') {
                e.preventDefault();
                setCitacao(null);
                setMencao(null);
                return;
              }
            }
            if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
              e.preventDefault();
              mandar();
            } else if (e.key === 'Escape' && barra) {
              e.preventDefault();
              cancelar();
            }
          }}
          className="min-h-[40px] min-w-0 flex-1 resize-none rounded-md border border-input bg-background px-3 py-2 text-base ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:opacity-60 md:text-sm"
        />
        {!texto.trim() && !editando ? (
          <Button type="button" size="icon" className="h-10 w-10 shrink-0" disabled={desabilitado}
            onClick={() => setGravando(true)} aria-label="Gravar áudio">
            <Mic size={18} />
          </Button>
        ) : (
          <Button type="submit" size="icon" className="h-10 w-10 shrink-0" disabled={!texto.trim() || desabilitado} aria-label={editando ? 'Salvar edição' : 'Enviar'}>
            {editando ? <Check size={18} /> : <SendHorizontal size={18} />}
          </Button>
        )}
          </>
        )}
      </form>
    </div>
  );
}
