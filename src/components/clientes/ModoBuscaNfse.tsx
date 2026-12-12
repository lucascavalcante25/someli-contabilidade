import { useId, useState } from 'react';
import { Link } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import { Switch } from '@/components/ui/switch';
import { alterarModoBusca, formatarData, type NfseAdnStatus } from '@/lib/nfseAdn';

interface Props {
  clienteId: string;
  status: NfseAdnStatus;
  /** Permissão "Gerenciar certificado A1". */
  podeAlterar: boolean;
  onAlterado: (status: NfseAdnStatus) => void;
}

/** Escolhe se a busca usa o A1 do cliente ou o certificado do escritório (procuração eletrônica). */
export default function ModoBuscaNfse({ clienteId, status, podeAlterar, onAlterado }: Props) {
  const id = useId();
  const [salvando, setSalvando] = useState(false);
  const procuracao = status.modoBusca === 'PROCURACAO';
  const esc = status.certificadoEscritorio;
  // Sem certificado do escritório só dá para desligar (voltar ao A1 do cliente).
  const desabilitado = !podeAlterar || salvando || (!procuracao && !esc);

  const alternar = async (ligar: boolean) => {
    setSalvando(true);
    try {
      const novo = await alterarModoBusca(clienteId, ligar ? 'PROCURACAO' : 'CERTIFICADO_CLIENTE');
      onAlterado(novo);
      toast.success(ligar ? 'Busca por procuração ligada' : 'Busca volta a usar o certificado do cliente');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : 'Não foi possível trocar o modo de busca.');
    } finally {
      setSalvando(false);
    }
  };

  return (
    <div className="space-y-1.5 rounded-md bg-muted/50 p-3">
      <div className="flex items-center gap-3">
        <Switch id={id} checked={procuracao} disabled={desabilitado} onCheckedChange={(v) => void alternar(v)} />
        <label htmlFor={id} className="min-w-0 flex-1 text-sm font-medium">
          Usar procuração (certificado do escritório)
        </label>
        {salvando && <Loader2 size={14} className="shrink-0 animate-spin text-muted-foreground" />}
      </div>
      {esc ? (
        <p className="text-xs text-muted-foreground">
          {procuracao ? 'Buscando com' : 'Certificado do escritório:'} {esc.titular || '—'} (
          {esc.tipo === 'E_CPF' ? 'e-CPF' : 'e-CNPJ'}), válido até {formatarData(esc.validoAte)}. O cliente precisa dar
          procuração de NFS-e para esse titular no Portal de Serviços da Receita Federal.
        </p>
      ) : (
        <p className="text-xs text-muted-foreground">
          Para clientes sem certificado próprio: cadastre o certificado do escritório em{' '}
          <Link to="/configuracoes" className="font-medium text-primary underline-offset-2 hover:underline">
            Configurações
          </Link>
          .
        </p>
      )}
    </div>
  );
}
