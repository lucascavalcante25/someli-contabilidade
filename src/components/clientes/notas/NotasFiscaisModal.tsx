import { FileText, X } from 'lucide-react';
import ModalShell from '@/components/shared/ModalShell';
import NotasFiscaisPainel from '@/components/clientes/notas/NotasFiscaisPainel';

interface Props {
  clienteId: string;
  clienteNome: string;
  onClose: () => void;
}

/** Atalho da lista de clientes (coluna Ações): o mesmo painel da aba "Notas fiscais" da ficha. */
export default function NotasFiscaisModal({ clienteId, clienteNome, onClose }: Props) {
  return (
    <ModalShell onClose={onClose} maxWidth="4xl" fixedSize className="sm:h-[min(1000px,95vh)] sm:max-h-[95vh]">
      <NotasFiscaisPainel
        clienteId={clienteId}
        titulo={
          <>
            <h2 className="flex items-center gap-2 text-lg font-semibold">
              <FileText size={18} className="shrink-0 text-primary" /> Notas fiscais de serviço
            </h2>
            <p className="truncate text-sm text-primary">{clienteNome}</p>
          </>
        }
        extrasTopo={
          <button type="button" onClick={onClose} className="rounded p-1.5 text-muted-foreground hover:bg-muted" aria-label="Fechar">
            <X size={18} />
          </button>
        }
      />
    </ModalShell>
  );
}
