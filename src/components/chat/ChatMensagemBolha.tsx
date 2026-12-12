import { RotateCw } from 'lucide-react';
import { cn } from '@/lib/utils';
import { horaCurta, nomeExibido, partesComLinks } from '@/lib/chat';
import type { ChatMensagem } from '@/lib/chatEstado';
import ChatChecks from './ChatChecks';

interface Props {
  m: ChatMensagem;
  minha: boolean;
  mostrarNome: boolean;
  onTentarDeNovo: (m: ChatMensagem) => void;
}

export default function ChatMensagemBolha({ m, minha, mostrarNome, onTentarDeNovo }: Props) {
  return (
    <div className={cn('flex w-full', minha ? 'justify-end' : 'justify-start')}>
      <div
        className={cn(
          'max-w-[85%] rounded-2xl px-3 py-1.5 text-sm shadow-sm',
          minha ? 'rounded-br-md bg-primary/10 text-foreground' : 'rounded-bl-md bg-muted text-foreground',
        )}
      >
        {mostrarNome && !minha && (
          <p className="text-xs font-semibold text-primary">{nomeExibido(m.remetenteNome, m.remetenteInativo)}</p>
        )}
        {m.apagada ? (
          <p className="italic text-muted-foreground">Mensagem apagada</p>
        ) : (
          <p className="whitespace-pre-wrap break-words [overflow-wrap:anywhere]">
            {partesComLinks(m.texto ?? '').map((p, i) =>
              p.tipo === 'link' ? (
                <a key={i} href={p.href} target="_blank" rel="noopener noreferrer" className="text-primary underline underline-offset-2">
                  {p.valor}
                </a>
              ) : (
                <span key={i}>{p.valor}</span>
              ),
            )}
          </p>
        )}
        <div className="mt-0.5 flex items-center justify-end gap-1 text-[11px] text-muted-foreground">
          {m.editadaEm && !m.apagada && <span>editada</span>}
          <span>{m.estadoLocal === 'enviando' ? 'enviando…' : horaCurta(m.enviadaEm)}</span>
          {minha && <ChatChecks m={m} />}
        </div>
        {m.estadoLocal === 'falhou' && (
          <button
            type="button"
            onClick={() => onTentarDeNovo(m)}
            className="mt-1 inline-flex items-center gap-1 text-xs font-medium text-destructive hover:underline"
          >
            <RotateCw size={12} /> Não enviada. Tentar de novo
          </button>
        )}
      </div>
    </div>
  );
}
