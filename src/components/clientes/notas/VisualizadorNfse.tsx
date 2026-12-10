import { useCallback, useEffect, useState } from 'react';
import { ArrowLeft, Code2, Download, Loader2, WifiOff } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { ErroNfse, formatarData, formatarDataHora } from '@/lib/nfseAdn';
import {
  ROTULO_PAPEL,
  carregarXmlNota,
  formatarDocumento,
  formatarMoeda,
  lerNfse,
  type NfseLida,
  type NfseNota,
  type Pessoa,
} from '@/lib/nfseNotas';

interface Props {
  clienteId: string;
  nota: NfseNota;
  baixando: boolean;
  onVoltar: () => void;
  onBaixar: (nota: NfseNota) => void;
}

function Campo({ rotulo, valor, destaque }: { rotulo: string; valor: string; destaque?: boolean }) {
  return (
    <div className="min-w-0">
      <p className="text-[11px] uppercase tracking-wide text-muted-foreground">{rotulo}</p>
      <p className={destaque ? 'text-base font-semibold tabular-nums' : 'break-words text-sm'}>{valor}</p>
    </div>
  );
}

function BlocoPessoa({ titulo, pessoa }: { titulo: string; pessoa: Pessoa }) {
  return (
    <div className="min-w-0 rounded-md border p-3">
      <p className="text-[11px] uppercase tracking-wide text-muted-foreground">{titulo}</p>
      <p className="break-words text-sm font-medium">{pessoa.nome ?? '—'}</p>
      <p className="text-xs tabular-nums text-muted-foreground">{formatarDocumento(pessoa.documento)}</p>
    </div>
  );
}

function NotaFormatada({ n, papel }: { n: NfseLida; papel: string }) {
  return (
    <div className="space-y-3">
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <Campo rotulo="Número" valor={n.numero ?? '—'} destaque />
        <Campo rotulo="Emissão" valor={formatarDataHora(n.emissao)} />
        <Campo rotulo="Competência" valor={formatarData(n.competencia)} />
        <Campo rotulo="Situação" valor={papel} />
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <BlocoPessoa titulo="Prestador" pessoa={n.prestador} />
        <BlocoPessoa titulo="Tomador" pessoa={n.tomador} />
      </div>
      <div className="rounded-md border p-3">
        <p className="text-[11px] uppercase tracking-wide text-muted-foreground">Serviço</p>
        <p className="text-sm font-medium">
          {[n.codigoServico, n.servico].filter(Boolean).join(' · ') || '—'}
          {n.municipio && <span className="font-normal text-muted-foreground"> — {n.municipio}</span>}
        </p>
        {n.descricao && <p className="mt-1 whitespace-pre-wrap break-words text-sm">{n.descricao}</p>}
      </div>
      <div className="grid grid-cols-2 gap-3 rounded-md bg-muted/50 p-3 sm:grid-cols-3">
        <Campo rotulo="Valor do serviço" valor={formatarMoeda(n.valorServico)} destaque />
        <Campo rotulo="Base de cálculo" valor={formatarMoeda(n.baseCalculo)} />
        <Campo rotulo="Alíquota ISS" valor={n.aliquota == null ? '—' : `${n.aliquota.toLocaleString('pt-BR')}%`} />
        <Campo rotulo={n.issRetido ? 'ISS (retido)' : 'ISS'} valor={formatarMoeda(n.iss)} />
        <Campo rotulo="Retenções" valor={formatarMoeda(n.retencoes)} />
        <Campo rotulo="Valor líquido" valor={formatarMoeda(n.valorLiquido)} destaque />
      </div>
      {n.chave && (
        <p className="break-all text-xs text-muted-foreground">
          Chave de acesso: <span className="tabular-nums">{n.chave}</span>
        </p>
      )}
    </div>
  );
}

/** A nota aberta no próprio modal, como NFS-e legível; o XML original fica a um clique. */
export default function VisualizadorNfse({ clienteId, nota, baixando, onVoltar, onBaixar }: Props) {
  const [xml, setXml] = useState<string | null>(null);
  const [erro, setErro] = useState<ErroNfse | null>(null);
  const [verXml, setVerXml] = useState(false);

  const carregar = useCallback(async () => {
    setErro(null);
    setXml(null);
    try {
      setXml(await carregarXmlNota(clienteId, nota.id));
    } catch (e) {
      setErro(e instanceof ErroNfse ? e : new ErroNfse('Não foi possível abrir a nota.', 'servidor'));
    }
  }, [clienteId, nota.id]);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  const lida = xml ? lerNfse(xml) : null;

  return (
    <div className="min-w-0 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Button size="sm" variant="ghost" onClick={onVoltar}>
          <ArrowLeft size={14} /> Voltar às notas
        </Button>
        <div className="flex flex-wrap gap-2">
          {xml && lida && (
            <Button size="sm" variant="outline" onClick={() => setVerXml((v) => !v)}>
              <Code2 size={14} /> {verXml ? 'Ver nota' : 'Ver XML'}
            </Button>
          )}
          <Button size="sm" onClick={() => onBaixar(nota)} disabled={baixando || !nota.temXml}>
            {baixando ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />} Baixar XML
          </Button>
        </div>
      </div>

      {!xml && !erro && (
        <p className="flex items-center gap-2 py-8 text-sm text-muted-foreground">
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

      {xml && lida && !verXml && <NotaFormatada n={lida} papel={ROTULO_PAPEL[nota.papel].replace(/s$/, '')} />}

      {xml && (verXml || !lida) && (
        <>
          {!lida && <p className="text-sm text-muted-foreground">Este XML não está no layout da NFS-e nacional.</p>}
          <pre className="max-h-[50vh] overflow-auto whitespace-pre-wrap break-all rounded-md border bg-muted/40 p-3 text-xs">
            {xml}
          </pre>
        </>
      )}
    </div>
  );
}
