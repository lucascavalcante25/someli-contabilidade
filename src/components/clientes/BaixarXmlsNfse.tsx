import { useState } from 'react';
import { Download, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import { baixarXmlsNfse, competenciaAnterior, competenciaValida } from '@/lib/nfseXmlExport';

interface Props {
  /** Sem cliente: todos os clientes da alçada, uma pasta por cliente. */
  clienteId?: string;
  className?: string;
}

const hoje = new Date();
const MES_ATUAL = competenciaAnterior(new Date(hoje.getFullYear(), hoje.getMonth() + 1, 1));

/** Mês + botão para baixar o ZIP dos XMLs de NFS-e (para importar no sistema contábil). */
export default function BaixarXmlsNfse({ clienteId, className }: Props) {
  const [competencia, setCompetencia] = useState(competenciaAnterior);
  const [baixando, setBaixando] = useState(false);

  const baixar = async () => {
    setBaixando(true);
    try {
      const r = await baixarXmlsNfse({ clienteId, competencia });
      if (r === 'vazio') toast.info('Nenhum XML de NFS-e nesta competência.');
      else toast.success('Download dos XMLs iniciado');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : 'Não foi possível baixar os XMLs.');
    } finally {
      setBaixando(false);
    }
  };

  return (
    <div className={cn('flex min-w-0 flex-col gap-2 sm:flex-row sm:items-center', className)}>
      <label className="flex min-w-0 items-center gap-2 text-sm">
        <span className="shrink-0 text-muted-foreground">Competência</span>
        <input
          type="month"
          value={competencia}
          max={MES_ATUAL}
          disabled={baixando}
          onChange={(e) => setCompetencia(e.target.value)}
          aria-label="Competência dos XMLs"
          className="min-w-0 rounded-md border border-input bg-background px-2 py-1.5 text-sm outline-none focus:ring-2 focus:ring-ring/20"
        />
      </label>
      <Button
        size="sm"
        variant="outline"
        onClick={() => void baixar()}
        disabled={baixando || !competenciaValida(competencia)}
        title="ZIP com as pastas prestadas, tomadas, outras e canceladas"
      >
        {baixando ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />}
        {baixando ? 'Gerando ZIP…' : clienteId ? 'Baixar XMLs de NFS-e' : 'XMLs de NFS-e (todos os clientes)'}
      </Button>
    </div>
  );
}
