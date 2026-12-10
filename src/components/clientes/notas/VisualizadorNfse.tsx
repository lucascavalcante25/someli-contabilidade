import { useCallback, useEffect, useState } from 'react';
import { ArrowLeft, Download, ExternalLink, Info, Loader2, WifiOff } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { ErroNfse } from '@/lib/nfseAdn';
import { carregarPdfNota, type NfseNota } from '@/lib/nfseNotas';

interface Props {
  clienteId: string;
  nota: NfseNota;
  baixando: 'pdf' | 'xml' | null;
  onVoltar: () => void;
  onBaixar: (nota: NfseNota, formato: 'pdf' | 'xml') => void;
}

/** A nota oficial (DANFSe em PDF, gerado pelo Portal Nacional) aberta dentro do sistema. */
export default function VisualizadorNfse({ clienteId, nota, baixando, onVoltar, onBaixar }: Props) {
  const [url, setUrl] = useState<string | null>(null);
  const [erro, setErro] = useState<ErroNfse | null>(null);
  const [gerado, setGerado] = useState(false);

  const carregar = useCallback(async () => {
    setErro(null);
    setUrl(null);
    try {
      const { blob, geradoPeloSistema } = await carregarPdfNota(clienteId, nota.id);
      setGerado(geradoPeloSistema);
      setUrl(URL.createObjectURL(blob));
    } catch (e) {
      setErro(e instanceof ErroNfse ? e : new ErroNfse('Não foi possível abrir a nota.', 'servidor'));
    }
  }, [clienteId, nota.id]);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  useEffect(
    () => () => {
      if (url) URL.revokeObjectURL(url);
    },
    [url],
  );

  return (
    <div className="flex min-h-0 min-w-0 flex-1 flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Button size="sm" variant="ghost" onClick={onVoltar}>
          <ArrowLeft size={14} /> Voltar
        </Button>
        <p className="text-sm font-medium">Nota nº {nota.numero ?? '—'}</p>
        <div className="flex flex-wrap gap-2">
          {url && (
            <Button size="sm" variant="ghost" asChild>
              <a href={url} target="_blank" rel="noreferrer" aria-label="Abrir o PDF em tela cheia">
                <ExternalLink size={14} /> <span className="hidden sm:inline">Tela cheia</span>
              </a>
            </Button>
          )}
          <Button size="sm" variant="outline" onClick={() => onBaixar(nota, 'xml')} disabled={baixando !== null || !nota.temXml}>
            {baixando === 'xml' ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />} XML
          </Button>
          <Button size="sm" onClick={() => onBaixar(nota, 'pdf')} disabled={baixando !== null}>
            {baixando === 'pdf' ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />} PDF
          </Button>
        </div>
      </div>

      {!url && !erro && (
        <p className="flex items-center gap-2 py-10 text-sm text-muted-foreground">
          <Loader2 size={14} className="animate-spin" /> Abrindo a nota…
        </p>
      )}

      {erro && (
        <div className="flex flex-wrap items-center gap-3 rounded-md border border-destructive/30 bg-destructive/5 p-3 text-sm">
          {erro.tipo === 'rede' && <WifiOff size={16} className="shrink-0 text-destructive" />}
          <span className="min-w-0 flex-1 text-destructive">{erro.message}</span>
          <Button size="sm" variant="outline" onClick={() => void carregar()}>
            Tentar de novo
          </Button>
        </div>
      )}

      {url && gerado && (
        <p className="flex items-start gap-1.5 text-xs text-muted-foreground">
          <Info size={13} className="mt-0.5 shrink-0" />
          O Portal Nacional não entregou o PDF agora; este foi montado pelo sistema a partir do XML oficial da nota, com os
          mesmos dados e o QR Code de consulta.
        </p>
      )}

      {url && (
        <iframe
          src={url}
          title={`NFS-e nº ${nota.numero ?? ''}`}
          className="min-h-[60vh] w-full flex-1 rounded-md border bg-white"
        />
      )}
    </div>
  );
}
