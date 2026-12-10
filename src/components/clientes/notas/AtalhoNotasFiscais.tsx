import { useState } from 'react';
import { AnimatePresence } from 'framer-motion';
import { Receipt } from 'lucide-react';
import { Button } from '@/components/ui/button';
import NotasFiscaisModal from '@/components/clientes/notas/NotasFiscaisModal';

interface Props {
  clienteId: string;
  clienteNome: string;
  /** XMLs de NFS-e guardados, que não aparecem mais na lista geral de Docs. */
  quantidade: number;
  onFechar?: () => void;
}

/** Na aba Docs: os XMLs de NFS-e ficam no modal de notas, organizados por mês. */
export default function AtalhoNotasFiscais({ clienteId, clienteNome, quantidade, onFechar }: Props) {
  const [aberto, setAberto] = useState(false);
  return (
    <>
      <div className="card-surface flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex min-w-0 items-start gap-2">
          <Receipt size={16} className="mt-0.5 shrink-0 text-primary" />
          <div className="min-w-0">
            <p className="text-sm font-semibold">Notas fiscais de serviço</p>
            <p className="text-xs text-muted-foreground">
              {quantidade > 0
                ? `${quantidade} XML(s) de NFS-e organizados por ano, mês, prestadas e tomadas. Abra, baixe uma, as selecionadas ou a competência inteira.`
                : 'Abra para ver o certificado e buscar as notas no Portal Nacional.'}
            </p>
          </div>
        </div>
        <Button size="sm" onClick={() => setAberto(true)} className="shrink-0">
          <Receipt size={14} /> Abrir notas fiscais
        </Button>
      </div>
      <AnimatePresence>
        {aberto && (
          <NotasFiscaisModal
            clienteId={clienteId}
            clienteNome={clienteNome}
            onClose={() => {
              setAberto(false);
              onFechar?.();
            }}
          />
        )}
      </AnimatePresence>
    </>
  );
}
