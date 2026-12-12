import { useState, type FormEvent } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import ModalShell from '@/components/shared/ModalShell';
import { validarArquivoCertificado } from '@/lib/nfseAdn';

const inputClass =
  'w-full min-w-0 rounded-md border border-input bg-background px-3 py-2.5 text-sm outline-none focus:ring-2 focus:ring-ring/20';

interface Props<T> {
  titulo: string;
  descricao: string;
  /** Faz o envio; o modal cuida de validar o arquivo, mostrar o erro e limpar a senha. */
  enviar: (arquivo: File, senha: string) => Promise<T>;
  onClose: () => void;
  onEnviado: (resultado: T) => void;
}

/** Envio de certificado A1 (.pfx/.p12) com senha. Usado no certificado do cliente e no do escritório. */
export default function EnviarCertificadoModal<T>({ titulo, descricao, enviar, onClose, onEnviado }: Props<T>) {
  const [arquivo, setArquivo] = useState<File | null>(null);
  const [senha, setSenha] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);

  const submeter = async (event: FormEvent) => {
    event.preventDefault();
    const invalido = validarArquivoCertificado(arquivo);
    if (invalido || !arquivo) {
      setErro(invalido);
      return;
    }
    if (!senha) {
      setErro('Informe a senha do certificado.');
      return;
    }
    setEnviando(true);
    setErro(null);
    try {
      onEnviado(await enviar(arquivo, senha));
    } catch (e) {
      setErro(e instanceof Error ? e.message : 'Algo deu errado. Tente de novo.');
    } finally {
      setEnviando(false);
      setSenha('');
    }
  };

  return (
    <ModalShell onClose={enviando ? () => undefined : onClose} maxWidth="sm">
      <form onSubmit={(e) => void submeter(e)} className="space-y-4 p-5">
        <div>
          <h3 className="text-base font-semibold">{titulo}</h3>
          <p className="mt-1 text-xs text-muted-foreground">{descricao}</p>
        </div>
        <label className="block space-y-1.5">
          <span className="text-sm font-medium">Arquivo (.pfx ou .p12)</span>
          <input
            type="file"
            accept=".pfx,.p12,application/x-pkcs12"
            disabled={enviando}
            onChange={(e) => {
              setArquivo(e.target.files?.[0] ?? null);
              setErro(null);
            }}
            className="block w-full min-w-0 text-sm file:mr-2 file:rounded file:border-0 file:bg-secondary file:px-4 file:py-2 file:text-sm file:font-medium file:text-secondary-foreground"
          />
        </label>
        <label className="block space-y-1.5">
          <span className="text-sm font-medium">Senha do certificado</span>
          <input
            type="password"
            autoComplete="new-password"
            value={senha}
            disabled={enviando}
            onChange={(e) => setSenha(e.target.value)}
            className={inputClass}
          />
        </label>
        {erro && <p className="rounded-md bg-destructive/5 p-2 text-sm text-destructive">{erro}</p>}
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onClose} disabled={enviando}>
            Cancelar
          </Button>
          <Button type="submit" disabled={enviando}>
            {enviando && <Loader2 size={14} className="animate-spin" />}
            {enviando ? 'Validando…' : 'Guardar certificado'}
          </Button>
        </div>
      </form>
    </ModalShell>
  );
}
