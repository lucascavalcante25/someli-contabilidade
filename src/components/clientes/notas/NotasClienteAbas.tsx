import { useState } from 'react';
import NotasFiscaisPainel from '@/components/clientes/notas/NotasFiscaisPainel';
import NfeEntradaPainel from '@/components/clientes/notas/NfeEntradaPainel';
import { useAuth } from '@/contexts/AuthContext';
import { Permissoes } from '@/lib/permissions';
import { cn } from '@/lib/utils';

type Aba = 'nfse' | 'nfe';

/** Aba "Notas" da ficha: NFS-e (Portal Nacional) e NF-e de entrada (SEFAZ). */
export default function NotasClienteAbas({ clienteId }: { clienteId: string }) {
  const { can } = useAuth();
  const [aba, setAba] = useState<Aba>('nfse');
  return (
    <div className="space-y-3">
      <div className="inline-flex rounded-md border p-0.5 text-xs" role="tablist" aria-label="Tipo de nota">
        {(
          [
            ['nfse', 'NFS-e'],
            ['nfe', 'NF-e de entrada'],
          ] as const
        ).map(([v, rotulo]) => (
          <button
            key={v}
            type="button"
            role="tab"
            aria-selected={aba === v}
            onClick={() => setAba(v)}
            className={cn(
              'rounded px-3 py-1.5',
              aba === v ? 'bg-primary text-primary-foreground' : 'text-muted-foreground hover:bg-muted',
            )}
          >
            {rotulo}
          </button>
        ))}
      </div>
      {aba === 'nfse' ? (
        <NotasFiscaisPainel clienteId={clienteId} />
      ) : (
        <NfeEntradaPainel clienteId={clienteId} podeEditar={can(Permissoes.CLIENTES_EDITAR)} />
      )}
    </div>
  );
}
