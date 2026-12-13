import { ArrowLeft, Images, Info } from 'lucide-react';
import { Button } from '@/components/ui/button';
import type { OpcaoSilenciar } from '@/lib/chat';
import { tituloConversa, type ChatConversa, type ChatParticipante, type StatusVisivel } from '@/lib/chatEstado';
import ChatAvatar from './ChatAvatar';
import ChatOpcoesConversa from './ChatOpcoesConversa';

export default function ChatConversaCabecalho({
  conversa, euId, outro, status, linhaStatus, digitando, onVoltar, onInfo, onGaleria, onPreferencias, onLimpar,
}: {
  conversa: ChatConversa | undefined;
  euId?: number;
  outro?: ChatParticipante;
  status?: StatusVisivel;
  linhaStatus: string;
  digitando: boolean;
  onVoltar: () => void;
  onInfo: () => void;
  onGaleria: () => void;
  onPreferencias: (conversaId: number, p: { silenciar?: OpcaoSilenciar; fixada?: boolean; arquivada?: boolean }) => Promise<void>;
  onLimpar: (conversaId: number, apagar: boolean) => Promise<void>;
}) {
  const ehGrupo = conversa?.tipo === 'GRUPO';
  return (
    <header className="flex items-center gap-1 border-b px-2 py-2">
      <Button variant="ghost" size="icon" onClick={onVoltar} aria-label="Voltar para as conversas" className="h-9 w-9 shrink-0">
        <ArrowLeft size={18} />
      </Button>
      {conversa && (
        <>
          <ChatAvatar
            usuarioId={ehGrupo ? conversa.id : outro?.usuarioId}
            nome={tituloConversa(conversa, euId)}
            temFoto={ehGrupo ? false : outro?.temFoto}
            status={ehGrupo || outro?.inativo ? undefined : status}
            tamanho="sm"
          />
          <button
            type="button"
            disabled={!ehGrupo}
            onClick={onInfo}
            className="ml-1 min-w-0 flex-1 text-left disabled:cursor-default"
            aria-label={ehGrupo ? 'Ver participantes do grupo' : undefined}
          >
            <p className="truncate text-sm font-semibold">{tituloConversa(conversa, euId)}</p>
            <p className={`truncate text-xs ${digitando ? 'text-primary' : 'text-muted-foreground'}`}>{linhaStatus}</p>
          </button>
          <Button variant="ghost" size="icon" className="h-9 w-9 shrink-0" onClick={onGaleria} aria-label="Mídia e arquivos">
            <Images size={18} />
          </Button>
          {ehGrupo && (
            <Button variant="ghost" size="icon" className="h-9 w-9 shrink-0" onClick={onInfo} aria-label="Informações do grupo">
              <Info size={18} />
            </Button>
          )}
          <ChatOpcoesConversa c={conversa} titulo={tituloConversa(conversa, euId)} onPreferencias={onPreferencias} onLimpar={onLimpar} className="h-9 w-9" />
        </>
      )}
    </header>
  );
}
