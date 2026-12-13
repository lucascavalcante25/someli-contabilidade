import { AtSign, BellOff, Pin } from 'lucide-react';
import { useChat } from '@/contexts/ChatContext';
import { horaDaLista } from '@/lib/chat';
import { estaSilenciada } from '@/lib/chatAvisos';
import { outroParticipante, previaMensagem, tituloConversa, type ChatConversa } from '@/lib/chatEstado';
import { cn } from '@/lib/utils';
import ChatAvatar from './ChatAvatar';
import ChatChecks from './ChatChecks';
import ChatOpcoesConversa from './ChatOpcoesConversa';

export default function ChatItemConversa({ c, euId, onAbrir }: { c: ChatConversa; euId?: number; onAbrir: () => void }) {
  const { estado, preferencias, limparConversa } = useChat();
  const ehGrupo = c.tipo === 'GRUPO';
  const outro = ehGrupo ? undefined : outroParticipante(c, euId);
  const presenca = outro ? estado.presencas[outro.usuarioId] : undefined;
  const u = c.ultimaMensagem;
  const digitando = estado.digitando[c.id];
  const silenciada = estaSilenciada(c);
  const mencionado = c.naoLidas > 0 && !!u && euId != null && (u.mencoes ?? []).includes(euId);
  const titulo = tituloConversa(c, euId);
  const previa = digitando
    ? ehGrupo ? `${digitando.nome.split(' ')[0]} está digitando…` : 'digitando…'
    : !u
      ? 'Sem mensagens'
      : previaMensagem(u, euId, ehGrupo);
  return (
    <li className="group relative flex items-center hover:bg-muted">
      <button type="button" onClick={onAbrir} className="flex min-w-0 flex-1 items-center gap-3 py-2 pl-3 pr-9 text-left">
        <ChatAvatar
          usuarioId={ehGrupo ? c.id : outro?.usuarioId}
          nome={titulo}
          temFoto={outro?.temFoto}
          status={outro?.inativo ? undefined : presenca?.status}
        />
        <span className="min-w-0 flex-1">
          <span className="flex items-baseline gap-2">
            <span className={cn('flex-1 truncate text-sm', c.naoLidas > 0 ? 'font-semibold' : 'font-medium')}>{titulo}</span>
            <span className={cn('shrink-0 text-[11px]', c.naoLidas > 0 && !silenciada ? 'text-primary' : 'text-muted-foreground')}>
              {horaDaLista(c.ultimaMensagemEm)}
            </span>
          </span>
          <span className="flex items-center gap-1">
            {u && u.remetenteId === euId && u.tipo !== 'SISTEMA' && !digitando && <ChatChecks m={u} />}
            <span className={cn('flex-1 truncate text-xs', digitando ? 'text-primary' : 'text-muted-foreground')}>{previa}</span>
            {silenciada && <BellOff size={13} className="shrink-0 text-muted-foreground" aria-label="Silenciada" />}
            {c.fixada && <Pin size={13} className="shrink-0 text-muted-foreground" aria-label="Fixada" />}
            {mencionado && (
              <span className="flex h-5 w-5 items-center justify-center rounded-full bg-primary text-primary-foreground" aria-label="Mencionaram você">
                <AtSign size={12} />
              </span>
            )}
            {c.naoLidas > 0 && (
              <span className={cn('flex h-5 min-w-5 items-center justify-center rounded-full px-1.5 text-[11px] font-semibold',
                silenciada ? 'bg-muted-foreground/60 text-background' : 'bg-primary text-primary-foreground')}>
                {c.naoLidas > 99 ? '99+' : c.naoLidas}
                <span className="sr-only"> não lidas</span>
              </span>
            )}
          </span>
        </span>
      </button>
      <ChatOpcoesConversa c={c} titulo={titulo} onPreferencias={preferencias} onLimpar={limparConversa}
        className="absolute right-1 top-1/2 -translate-y-1/2 opacity-100 md:opacity-0 md:focus-visible:opacity-100 md:group-hover:opacity-100 data-[state=open]:opacity-100" />
    </li>
  );
}
