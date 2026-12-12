import { useCallback, useEffect, useState } from 'react';
import { KeyRound, Loader2, ShieldCheck, Trash2, WifiOff } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import EnviarCertificadoModal from '@/components/shared/EnviarCertificadoModal';
import { cn } from '@/lib/utils';
import { ErroNfse, formatarData, formatarDataHora } from '@/lib/nfseAdn';
import {
  carregarCertificadoEscritorio,
  enviarCertificadoEscritorio,
  removerCertificadoEscritorio,
  type CertificadoEscritorioStatus,
} from '@/lib/certificadoEscritorio';

/**
 * Certificado do escritório (e-CPF da contadora ou e-CNPJ do escritório) para buscar as NFS-e dos clientes
 * que deram procuração eletrônica. Só aparece para quem tem "Gerenciar certificado A1".
 */
export default function CertificadoEscritorioCard() {
  const [status, setStatus] = useState<CertificadoEscritorioStatus | null>(null);
  const [erro, setErro] = useState<ErroNfse | null>(null);
  const [carregando, setCarregando] = useState(true);
  const [modalAberto, setModalAberto] = useState(false);
  const [confirmarRemocao, setConfirmarRemocao] = useState(false);
  const [removendo, setRemovendo] = useState(false);

  const carregar = useCallback(async () => {
    setCarregando(true);
    try {
      setStatus(await carregarCertificadoEscritorio());
      setErro(null);
    } catch (e) {
      setErro(e instanceof ErroNfse ? e : new ErroNfse('Não foi possível carregar o certificado.', 'servidor'));
    } finally {
      setCarregando(false);
    }
  }, []);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  const remover = async () => {
    setRemovendo(true);
    try {
      setStatus(await removerCertificadoEscritorio());
      toast.success('Certificado do escritório removido do servidor');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : 'Não foi possível remover.');
    } finally {
      setRemovendo(false);
      setConfirmarRemocao(false);
    }
  };

  const cert = status?.certificado;
  const clientes = status?.clientesPorProcuracao ?? 0;

  return (
    <div className="card-surface min-w-0 space-y-4 p-5 sm:p-6">
      <div className="flex items-start gap-2">
        <ShieldCheck size={18} className="mt-0.5 shrink-0 text-primary" />
        <div className="min-w-0">
          <h2 className="text-base font-semibold">Certificado do escritório (procuração)</h2>
          <p className="mt-0.5 text-xs text-muted-foreground">
            e-CPF da contadora ou e-CNPJ do escritório. Busca as NFS-e no Portal Nacional dos clientes sem certificado
            próprio que deram procuração eletrônica a esse titular. Na ficha do cliente, aba Notas, ligue “Usar
            procuração”.
          </p>
        </div>
      </div>

      {carregando && !status && (
        <p className="flex items-center gap-2 text-sm text-muted-foreground">
          <Loader2 size={14} className="animate-spin" /> Carregando…
        </p>
      )}

      {erro && !status && (
        <div className="flex flex-wrap items-center gap-3 rounded-md border border-destructive/30 bg-destructive/5 p-3 text-sm">
          {erro.tipo === 'rede' && <WifiOff size={16} className="shrink-0 text-destructive" />}
          <span className="min-w-0 flex-1 text-destructive">{erro.message}</span>
          <Button size="sm" variant="outline" onClick={() => void carregar()}>
            Tentar de novo
          </Button>
        </div>
      )}

      {status && !status.habilitado && (
        <p className="rounded-md bg-muted p-3 text-sm text-muted-foreground">
          A guarda de certificados está desligada no servidor. Peça ao administrador para configurar a chave de
          certificados.
        </p>
      )}

      {status?.habilitado && !cert && (
        <div className="space-y-3 rounded-md border border-dashed border-input p-3">
          <p className="text-sm text-muted-foreground">Nenhum certificado do escritório cadastrado.</p>
          <Button size="sm" onClick={() => setModalAberto(true)}>
            <KeyRound size={14} /> Enviar certificado
          </Button>
        </div>
      )}

      {status?.habilitado && cert && (
        <>
          <dl className="grid grid-cols-1 gap-x-4 gap-y-2 text-sm sm:grid-cols-2">
            <div className="min-w-0">
              <dt className="text-xs text-muted-foreground">Titular</dt>
              <dd className="truncate" title={cert.titular ?? undefined}>
                {cert.titular || '—'}
              </dd>
            </div>
            <div className="min-w-0">
              <dt className="text-xs text-muted-foreground">Tipo</dt>
              <dd className="truncate">
                {cert.tipo === 'E_CPF' ? 'e-CPF' : 'e-CNPJ'} {cert.documento ? `· ${cert.documento}` : ''}
              </dd>
            </div>
            <div>
              <dt className="text-xs text-muted-foreground">Válido até</dt>
              <dd className={cn(cert.vencido && 'font-medium text-destructive')}>
                {formatarData(cert.validoAte)}
                {cert.vencido && ' (vencido)'}
              </dd>
            </div>
            <div>
              <dt className="text-xs text-muted-foreground">Enviado em</dt>
              <dd>{formatarDataHora(cert.enviadoEm)}</dd>
            </div>
          </dl>
          <p className="text-xs text-muted-foreground">
            {clientes === 0
              ? 'Nenhum cliente usa a procuração ainda.'
              : `${clientes} ${clientes === 1 ? 'cliente usa' : 'clientes usam'} a procuração.`}
          </p>
          <div className="flex flex-col gap-2 sm:flex-row">
            <Button size="sm" variant="outline" onClick={() => setModalAberto(true)}>
              <KeyRound size={14} /> Trocar certificado
            </Button>
            <Button
              size="sm"
              variant="ghost"
              className="text-destructive hover:text-destructive"
              onClick={() => setConfirmarRemocao(true)}
            >
              <Trash2 size={14} /> Remover certificado
            </Button>
          </div>
        </>
      )}

      {modalAberto && (
        <EnviarCertificadoModal
          titulo="Certificado do escritório"
          descricao="e-CPF ou e-CNPJ A1 (.pfx). O arquivo e a senha ficam cifrados no servidor e só são usados para buscar NFS-e dos clientes que deram procuração."
          enviar={enviarCertificadoEscritorio}
          onClose={() => setModalAberto(false)}
          onEnviado={(novo) => {
            setStatus(novo);
            setModalAberto(false);
            toast.success('Certificado do escritório guardado');
          }}
        />
      )}

      <AlertDialog open={confirmarRemocao} onOpenChange={setConfirmarRemocao}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Remover o certificado do escritório?</AlertDialogTitle>
            <AlertDialogDescription>
              O arquivo e a senha são apagados do servidor.{' '}
              {clientes > 0 &&
                `${clientes} ${clientes === 1 ? 'cliente deixa' : 'clientes deixam'} de ter as notas buscadas até um novo certificado ser enviado. `}
              As notas já baixadas continuam guardadas.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={removendo}>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
              onClick={(e) => {
                e.preventDefault();
                void remover();
              }}
              disabled={removendo}
            >
              {removendo ? 'Removendo…' : 'Remover'}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
