import { ShieldCheck } from 'lucide-react';
import { useState } from 'react';
import ArquivoConversaDetalhe from '@/components/chatArquivo/ArquivoConversaDetalhe';
import ArquivoListaConversas from '@/components/chatArquivo/ArquivoListaConversas';
import { cn } from '@/lib/utils';

/**
 * Arquivo do chat (só administrador): todas as conversas da equipe, com o que foi limpo, apagado ou editado.
 * Somente leitura; o backend registra cada conversa aberta e cada arquivo baixado na auditoria.
 */
export default function ChatArquivo() {
  const [selecionada, setSelecionada] = useState<number | null>(null);

  return (
    <div className="page-shell space-y-4">
      <div>
        <h1 className="text-xl font-semibold">Arquivo do chat</h1>
        <p className="mt-1 flex items-start gap-1.5 text-sm text-muted-foreground">
          <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0" />
          Tudo o que a equipe limpou, apagou ou editou no chat fica guardado aqui. Somente leitura; cada conversa
          aberta e cada arquivo baixado ficam registrados na auditoria.
        </p>
      </div>
      <div className="grid h-[calc(100dvh-14rem)] min-h-[420px] overflow-hidden rounded-lg border bg-card md:grid-cols-[320px_1fr]">
        <div className={cn('min-h-0 min-w-0 md:border-r', selecionada != null && 'hidden md:block')}>
          <ArquivoListaConversas selecionada={selecionada} onSelecionar={setSelecionada} />
        </div>
        <div className={cn('min-h-0 min-w-0', selecionada == null && 'hidden md:block')}>
          {selecionada == null ? (
            <p className="p-6 text-sm text-muted-foreground">Escolha uma conversa para ver o histórico completo.</p>
          ) : (
            <ArquivoConversaDetalhe key={selecionada} conversaId={selecionada} onVoltar={() => setSelecionada(null)} />
          )}
        </div>
      </div>
    </div>
  );
}
