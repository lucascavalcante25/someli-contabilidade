import { Building2, ChevronRight, CornerUpLeft, Copy, Download, Forward, MoreVertical, Pencil, Pin, PinOff, Plus, RotateCw, Star, StarOff, Trash2 } from 'lucide-react';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { cn } from '@/lib/utils';
import { horaCurta, nomeExibido, partesComLinks, type ChatPreviaLink as Previa } from '@/lib/chat';
import { partesComMencoes } from '@/lib/chatMencoes';
import { REACOES_RAPIDAS } from '@/lib/chatEmojis';
import type { ChatMensagem } from '@/lib/chatEstado';
import ChatAnexoConteudo from './ChatAnexoConteudo';
import ChatChecks from './ChatChecks';
import ChatEmojiPicker from './ChatEmojiPicker';
import ChatPreviaLink from './ChatPreviaLink';

export interface AcoesMensagem {
  euId?: number;
  podeEditar: (m: ChatMensagem) => boolean;
  nomeDe: (usuarioId: number) => string;
  onResponder: (m: ChatMensagem) => void;
  onReagir: (m: ChatMensagem, emoji: string) => void;
  onEditar: (m: ChatMensagem) => void;
  onApagar: (m: ChatMensagem) => void;
  onEncaminhar: (m: ChatMensagem) => void;
  onCopiar: (m: ChatMensagem) => void;
  onIrPara: (mensagemId: number) => void;
  /** Foto e PDF abrem no visualizador. */
  onAbrirAnexo?: (m: ChatMensagem) => void;
  onBaixar?: (m: ChatMensagem) => void;
  /** Cartão do cliente: abre a ficha (a alçada é conferida lá). */
  onAbrirCliente?: (clienteId: number) => void;
  ehFavorita?: (m: ChatMensagem) => boolean;
  onFavoritar?: (m: ChatMensagem) => void;
  /** Id da mensagem fixada no topo da conversa. */
  fixadaId?: number | null;
  onFixar?: (m: ChatMensagem, fixar: boolean) => void;
  /** Nomes das pessoas mencionadas na mensagem, para destacar no texto. */
  nomesMencionados?: (m: ChatMensagem) => { id: number; nome: string }[];
  buscarPrevia?: (url: string) => Promise<Previa | null>;
}

interface Props {
  m: ChatMensagem;
  minha: boolean;
  mostrarNome: boolean;
  onTentarDeNovo: (m: ChatMensagem) => void;
  acoes?: AcoesMensagem;
  destacada?: boolean;
  /** Porcentagem do envio, quando é um anexo subindo. */
  progresso?: number;
}

function Texto({ texto, mencionados = [], euId }: { texto: string; mencionados?: { id: number; nome: string }[]; euId?: number }) {
  const nomes = mencionados.map((p) => p.nome);
  const meu = mencionados.find((p) => p.id === euId)?.nome;
  return (
    <p className="whitespace-pre-wrap break-words [overflow-wrap:anywhere]">
      {partesComLinks(texto).map((p, i) =>
        p.tipo === 'link' ? (
          <a key={i} href={p.href} target="_blank" rel="noopener noreferrer" className="text-primary underline underline-offset-2">
            {p.valor}
          </a>
        ) : (
          partesComMencoes(p.valor, nomes).map((q, j) =>
            q.tipo === 'mencao' ? (
              <span key={`${i}-${j}`} data-eu={q.valor === `@${meu}` ? 'true' : undefined}
                className={cn('font-semibold text-primary', q.valor === `@${meu}` && 'rounded bg-primary/15 px-0.5')}>
                {q.valor}
              </span>
            ) : (
              <span key={`${i}-${j}`}>{q.valor}</span>
            ),
          )
        ),
      )}
    </p>
  );
}

function primeiroLink(texto: string | null): string | null {
  if (!texto) return null;
  const link = partesComLinks(texto).find((p) => p.tipo === 'link');
  return link && link.tipo === 'link' ? link.href : null;
}

export default function ChatMensagemBolha({ m, minha, mostrarNome, onTentarDeNovo, acoes, destacada, progresso }: Props) {
  if (m.tipo === 'SISTEMA') {
    return (
      <p className="mx-auto my-1 max-w-[90%] rounded-md bg-muted/60 px-2 py-1 text-center text-[11px] text-muted-foreground">
        {m.texto}
      </p>
    );
  }

  const confirmada = m.id > 0 && !m.estadoLocal;
  const comAcoes = !!acoes && confirmada && !m.apagada;
  const favorita = !!acoes?.ehFavorita?.(m);
  const fixada = acoes?.fixadaId === m.id;
  const link = !m.apagada && m.tipo !== 'ANEXO' && confirmada ? primeiroLink(m.texto) : null;

  return (
    <div className={cn('group flex w-full items-start gap-1', minha ? 'flex-row-reverse' : 'flex-row')}>
      <div
        className={cn(
          'max-w-[85%] rounded-2xl px-3 py-1.5 text-sm shadow-sm transition-shadow',
          minha ? 'rounded-br-md bg-primary/10 text-foreground' : 'rounded-bl-md bg-muted text-foreground',
          destacada && 'ring-2 ring-primary',
        )}
      >
        {mostrarNome && !minha && (
          <p className="text-xs font-semibold text-primary">{nomeExibido(m.remetenteNome, m.remetenteInativo)}</p>
        )}
        {m.encaminhada && !m.apagada && (
          <p className="flex items-center gap-1 text-[11px] italic text-muted-foreground">
            <Forward size={11} /> Encaminhada
          </p>
        )}
        {m.respostaA && !m.apagada && (
          <button
            type="button"
            onClick={() => acoes?.onIrPara(m.respostaA!.id)}
            className="mb-1 block w-full rounded-md border-l-4 border-primary/60 bg-background/60 px-2 py-1 text-left text-xs hover:bg-background"
            aria-label={`Ver a mensagem respondida de ${m.respostaA.remetenteNome}`}
          >
            <span className="block font-semibold text-primary">
              {m.respostaA.remetenteId === acoes?.euId ? 'Você' : m.respostaA.remetenteNome}
            </span>
            <span className="line-clamp-2 text-muted-foreground">
              {m.respostaA.apagada ? 'Mensagem apagada' : m.respostaA.texto}
            </span>
          </button>
        )}
        {!m.apagada && m.tipo === 'ANEXO' && (
          <div className={cn(m.texto && 'mb-1')}>
            <ChatAnexoConteudo m={m} minha={minha} progresso={progresso} onAbrir={acoes?.onAbrirAnexo} onBaixar={acoes?.onBaixar} />
          </div>
        )}
        {m.apagada ? (
          <p className="italic text-muted-foreground">Mensagem apagada</p>
        ) : (
          m.texto && <Texto texto={m.texto} mencionados={m.mencoes?.length ? acoes?.nomesMencionados?.(m) : undefined} euId={acoes?.euId} />
        )}
        {link && acoes?.buscarPrevia && <ChatPreviaLink url={link} mensagemId={m.id} buscar={acoes.buscarPrevia} />}
        {m.cliente && !m.apagada && (
          <button
            type="button"
            onClick={() => acoes?.onAbrirCliente?.(m.cliente!.id)}
            aria-label={`Abrir a ficha de ${m.cliente.nome}`}
            className="mt-1 flex w-full items-center gap-2 rounded-md border bg-background/70 px-2 py-1.5 text-left text-xs hover:bg-background"
          >
            <Building2 size={16} className="shrink-0 text-primary" />
            <span className="min-w-0 flex-1">
              <span className="block truncate font-semibold">{m.cliente.nome}</span>
              <span className="block text-[11px] text-muted-foreground">Cliente · abrir ficha</span>
            </span>
            <ChevronRight size={14} className="shrink-0 text-muted-foreground" />
          </button>
        )}
        <div className="mt-0.5 flex items-center justify-end gap-1 text-[11px] text-muted-foreground">
          {fixada && <Pin size={11} aria-label="Fixada no topo" />}
          {favorita && <Star size={11} className="fill-amber-400 text-amber-500" aria-label="Favorita" />}
          {m.editadaEm && !m.apagada && <span>editada</span>}
          <span>{m.estadoLocal === 'enviando' ? 'enviando…' : horaCurta(m.enviadaEm)}</span>
          {minha && <ChatChecks m={m} />}
        </div>
        {m.reacoes.length > 0 && (
          <div className="mt-1 flex flex-wrap gap-1">
            {m.reacoes.map((r) => {
              const eu = r.usuarioIds.includes(acoes?.euId ?? -1);
              const nomes = r.usuarioIds.map((id) => (id === acoes?.euId ? 'Você' : acoes?.nomeDe(id) ?? '')).join(', ');
              return (
                <button
                  key={r.emoji}
                  type="button"
                  disabled={!comAcoes}
                  onClick={() => acoes?.onReagir(m, r.emoji)}
                  title={nomes}
                  aria-label={`${r.emoji} de ${nomes}${eu ? '. Toque para tirar a sua' : ''}`}
                  className={cn(
                    'flex items-center gap-0.5 rounded-full border px-1.5 text-xs leading-5',
                    eu ? 'border-primary bg-primary/10' : 'border-border bg-background',
                  )}
                >
                  <span>{r.emoji}</span>
                  {r.usuarioIds.length > 1 && <span className="text-muted-foreground">{r.usuarioIds.length}</span>}
                </button>
              );
            })}
          </div>
        )}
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

      {comAcoes && acoes && (
        <div className="flex shrink-0 items-center opacity-0 transition-opacity focus-within:opacity-100 group-hover:opacity-100 [@media(hover:none)]:opacity-100">
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button type="button" className="rounded-full p-1 text-muted-foreground hover:bg-muted" aria-label="Ações da mensagem">
                <MoreVertical size={15} />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align={minha ? 'end' : 'start'} className="w-52">
              <div className="flex items-center justify-between px-1 py-1" aria-label="Reagir">
                {REACOES_RAPIDAS.map((e) => (
                  <DropdownMenuItem key={e} onSelect={() => acoes.onReagir(m, e)} className="cursor-pointer p-1 text-lg" aria-label={`Reagir com ${e}`}>
                    {e}
                  </DropdownMenuItem>
                ))}
              </div>
              <DropdownMenuSeparator />
              <DropdownMenuItem onSelect={() => acoes.onResponder(m)}><CornerUpLeft size={14} className="mr-2" /> Responder</DropdownMenuItem>
              {m.texto && (
                <DropdownMenuItem onSelect={() => acoes.onCopiar(m)}><Copy size={14} className="mr-2" /> Copiar texto</DropdownMenuItem>
              )}
              {m.anexo && acoes.onBaixar && (
                <DropdownMenuItem onSelect={() => acoes.onBaixar?.(m)}><Download size={14} className="mr-2" /> Baixar</DropdownMenuItem>
              )}
              <DropdownMenuItem onSelect={() => acoes.onEncaminhar(m)}><Forward size={14} className="mr-2" /> Encaminhar</DropdownMenuItem>
              {acoes.onFavoritar && (
                <DropdownMenuItem onSelect={() => acoes.onFavoritar?.(m)}>
                  {favorita ? <StarOff size={14} className="mr-2" /> : <Star size={14} className="mr-2" />}
                  {favorita ? 'Tirar das favoritas' : 'Favoritar'}
                </DropdownMenuItem>
              )}
              {acoes.onFixar && (
                <DropdownMenuItem onSelect={() => acoes.onFixar?.(m, !fixada)}>
                  {fixada ? <PinOff size={14} className="mr-2" /> : <Pin size={14} className="mr-2" />}
                  {fixada ? 'Desafixar' : 'Fixar no topo'}
                </DropdownMenuItem>
              )}
              {minha && acoes.podeEditar(m) && (
                <DropdownMenuItem onSelect={() => acoes.onEditar(m)}><Pencil size={14} className="mr-2" /> Editar</DropdownMenuItem>
              )}
              {minha && (
                <DropdownMenuItem onSelect={() => acoes.onApagar(m)} className="text-destructive focus:text-destructive">
                  <Trash2 size={14} className="mr-2" /> Apagar para todos
                </DropdownMenuItem>
              )}
            </DropdownMenuContent>
          </DropdownMenu>
          <ChatEmojiPicker
            rotulo="Reagir com outro emoji"
            onEscolher={(e) => acoes.onReagir(m, e)}
            gatilho={
              <button type="button" className="rounded-full p-1 text-muted-foreground hover:bg-muted" aria-label="Reagir com outro emoji">
                <Plus size={15} />
              </button>
            }
          />
        </div>
      )}
    </div>
  );
}
