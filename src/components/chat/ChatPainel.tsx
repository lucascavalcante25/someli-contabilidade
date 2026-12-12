import { MessageCircle, PanelRightClose, WifiOff, X } from 'lucide-react';
import { useChat } from '@/contexts/ChatContext';
import { Button } from '@/components/ui/button';
import HintTooltip from '@/components/shared/HintTooltip';
import { useIsMobile, useMediaQuery } from '@/hooks/useMediaQuery';
import { cn } from '@/lib/utils';
import ChatListas from './ChatListas';
import ChatConversa from './ChatConversa';
import ChatStatusMenu from './ChatStatusMenu';

export const CHAT_RECOLHIDO = 56;
export const CHAT_ABERTO = 360;

/** Espaço que o chat ocupa à direita do conteúdo (no celular ele abre por cima, em tela cheia). */
// eslint-disable-next-line react-refresh/only-export-components
export function useMargemDoChat(): number {
  const { habilitado, painelAberto } = useChat();
  const isMobile = useIsMobile();
  const telaLarga = useMediaQuery('(min-width: 1280px)');
  if (!habilitado || isMobile) return 0;
  return painelAberto && telaLarga ? CHAT_ABERTO : CHAT_RECOLHIDO;
}

function Contador({ n, className }: { n: number; className?: string }) {
  if (n <= 0) return null;
  return (
    <span className={cn('flex h-4 min-w-4 items-center justify-center rounded-full bg-destructive px-1 text-[10px] font-semibold text-destructive-foreground', className)}>
      {n > 99 ? '99+' : n}
    </span>
  );
}

export default function ChatPainel() {
  const { habilitado, painelAberto, setPainelAberto, conversaAbertaId, fecharConversa, naoLidas, conexao } = useChat();
  const isMobile = useIsMobile();

  if (!habilitado) return null;

  const conteudo = (
    <>
      {conversaAbertaId ? (
        <ChatConversa conversaId={conversaAbertaId} onVoltar={fecharConversa} />
      ) : (
        <>
          <div className="flex items-center gap-1 px-2 py-2">
            <ChatStatusMenu />
            <HintTooltip content={isMobile ? 'Fechar o chat' : 'Recolher o chat'}>
              <Button variant="ghost" size="icon" className="h-9 w-9 shrink-0" onClick={() => setPainelAberto(false)}
                aria-label={isMobile ? 'Fechar o chat' : 'Recolher o chat'}>
                {isMobile ? <X size={18} /> : <PanelRightClose size={18} />}
              </Button>
            </HintTooltip>
          </div>
          <ChatListas />
        </>
      )}
      {conexao !== 'conectado' && (
        <div role="status" className="flex items-center gap-2 border-t bg-amber-50 px-3 py-1.5 text-xs text-amber-900 dark:bg-amber-950/40 dark:text-amber-200">
          <WifiOff size={13} /> {conexao === 'conectando' ? 'Conectando ao chat…' : 'Sem conexão em tempo real. Tentando reconectar…'}
        </div>
      )}
    </>
  );

  if (isMobile) {
    if (!painelAberto) return null;
    return (
      <div role="dialog" aria-label="Chat" className="fixed inset-0 z-50 flex flex-col bg-background pt-[env(safe-area-inset-top)]">
        {conteudo}
      </div>
    );
  }

  if (!painelAberto) {
    return (
      <aside aria-label="Chat" className="fixed right-0 top-0 z-30 flex h-screen flex-col items-center gap-2 border-l bg-background py-3" style={{ width: CHAT_RECOLHIDO }}>
        <HintTooltip content={naoLidas ? `Chat: ${naoLidas} não lida(s)` : 'Abrir o chat'}>
          <button
            type="button"
            onClick={() => setPainelAberto(true)}
            className="relative rounded-md p-2 text-muted-foreground hover:bg-muted hover:text-foreground"
            aria-label={naoLidas ? `Abrir o chat, ${naoLidas} mensagens não lidas` : 'Abrir o chat'}
          >
            <MessageCircle size={22} />
            <Contador n={naoLidas} className="absolute -right-0.5 -top-0.5" />
          </button>
        </HintTooltip>
        <span
          className={cn('h-2 w-2 rounded-full', conexao === 'conectado' ? 'bg-emerald-500' : 'bg-amber-400')}
          title={conexao === 'conectado' ? 'Conectado' : 'Reconectando'}
        />
      </aside>
    );
  }

  return (
    <aside aria-label="Chat" className="fixed right-0 top-0 z-30 flex h-screen flex-col border-l bg-background shadow-lg xl:shadow-none" style={{ width: CHAT_ABERTO }}>
      {conteudo}
    </aside>
  );
}

/** Botão do chat no cabeçalho (só no celular, onde a barra lateral não aparece). */
export function BotaoChatMobile() {
  const { habilitado, naoLidas, setPainelAberto } = useChat();
  if (!habilitado) return null;
  return (
    <button
      type="button"
      onClick={() => setPainelAberto(true)}
      className="relative rounded-md p-2 text-sidebar-foreground hover:bg-sidebar-accent/50 hover:text-sidebar-primary"
      aria-label={naoLidas ? `Abrir o chat, ${naoLidas} mensagens não lidas` : 'Abrir o chat'}
    >
      <MessageCircle size={18} />
      <Contador n={naoLidas} className="absolute -right-0.5 -top-0.5" />
    </button>
  );
}
