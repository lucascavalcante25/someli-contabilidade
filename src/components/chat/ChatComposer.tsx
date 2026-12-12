import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Check, CornerUpLeft, Pencil, SendHorizontal, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import type { ChatMensagem } from '@/lib/chatEstado';
import ChatEmojiPicker from './ChatEmojiPicker';

interface Props {
  desabilitado?: boolean;
  placeholder: string;
  respondendo: ChatMensagem | null;
  editando: ChatMensagem | null;
  euId?: number;
  onCancelar: () => void;
  onEnviar: (texto: string) => void;
  onSalvarEdicao: (texto: string) => void;
  onDigitando: () => void;
}

/** Campo de mensagem: Enter envia, Shift+Enter quebra linha, Esc cancela resposta ou edição. */
export default function ChatComposer({
  desabilitado, placeholder, respondendo, editando, euId, onCancelar, onEnviar, onSalvarEdicao, onDigitando,
}: Props) {
  const [texto, setTexto] = useState('');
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

  const mandar = () => {
    const limpo = texto.trim();
    if (!limpo) return;
    setTexto('');
    if (editando) onSalvarEdicao(limpo);
    else onEnviar(limpo);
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
    <div className="border-t pb-[max(0.5rem,env(safe-area-inset-bottom))]">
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
        <ChatEmojiPicker onEscolher={inserirEmoji} disabled={desabilitado} />
        <textarea
          ref={campoRef}
          value={texto}
          rows={1}
          maxLength={4000}
          disabled={desabilitado}
          placeholder={placeholder}
          aria-label="Escrever mensagem"
          onChange={(e) => {
            setTexto(e.target.value);
            if (e.target.value.trim() && !editando) onDigitando();
          }}
          onKeyDown={(e) => {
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
        <Button type="submit" size="icon" className="h-10 w-10 shrink-0" disabled={!texto.trim() || desabilitado} aria-label={editando ? 'Salvar edição' : 'Enviar'}>
          {editando ? <Check size={18} /> : <SendHorizontal size={18} />}
        </Button>
      </form>
    </div>
  );
}
