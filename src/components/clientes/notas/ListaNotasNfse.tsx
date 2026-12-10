import { Download, Eye, Loader2 } from 'lucide-react';
import { Checkbox } from '@/components/ui/checkbox';
import { cn } from '@/lib/utils';
import { formatarData } from '@/lib/nfseAdn';
import {
  ROTULO_PAPEL,
  contarPorPapel,
  formatarDocumento,
  formatarMoeda,
  type FiltroPapel,
  type NfseNota,
  type PapelNfse,
} from '@/lib/nfseNotas';

const FILTROS: FiltroPapel[] = ['TODAS', 'PRESTADA', 'TOMADA', 'CANCELADA', 'OUTRA'];

const COR_PAPEL: Record<PapelNfse, string> = {
  PRESTADA: 'bg-success/10 text-success',
  TOMADA: 'bg-primary/10 text-primary',
  CANCELADA: 'bg-destructive/10 text-destructive',
  OUTRA: 'bg-muted text-muted-foreground',
};

interface Props {
  notas: NfseNota[];
  filtro: FiltroPapel;
  onFiltro: (f: FiltroPapel) => void;
  selecionadas: Set<number>;
  onSelecionar: (ids: number[], marcar: boolean) => void;
  onAbrir: (nota: NfseNota) => void;
  onBaixar: (nota: NfseNota) => void;
  baixandoId: number | null;
}

function Papel({ papel }: { papel: PapelNfse }) {
  return (
    <span className={cn('rounded px-1.5 py-0.5 text-[11px] font-medium', COR_PAPEL[papel])}>
      {ROTULO_PAPEL[papel].replace(/s$/, '')}
    </span>
  );
}

function Acoes({ nota, onAbrir, onBaixar, baixando }: { nota: NfseNota; onAbrir: () => void; onBaixar: () => void; baixando: boolean }) {
  return (
    <div className="flex items-center justify-end gap-1">
      <button
        type="button"
        onClick={onAbrir}
        disabled={!nota.temXml}
        className="rounded p-1.5 text-muted-foreground hover:bg-muted hover:text-foreground disabled:opacity-30"
        aria-label={`Abrir a nota ${nota.numero ?? ''}`}
        title="Abrir no sistema"
      >
        <Eye size={15} />
      </button>
      <button
        type="button"
        onClick={onBaixar}
        disabled={!nota.temXml || baixando}
        className="rounded p-1.5 text-muted-foreground hover:bg-muted hover:text-foreground disabled:opacity-30"
        aria-label={`Baixar o XML da nota ${nota.numero ?? ''}`}
        title="Baixar XML"
      >
        {baixando ? <Loader2 size={15} className="animate-spin" /> : <Download size={15} />}
      </button>
    </div>
  );
}

/** Filtro por papel + notas da competência, com seleção para baixar. Tabela no computador, cartões no celular. */
export default function ListaNotasNfse({
  notas,
  filtro,
  onFiltro,
  selecionadas,
  onSelecionar,
  onAbrir,
  onBaixar,
  baixandoId,
}: Props) {
  const contagem = contarPorPapel(notas);
  const visiveis = filtro === 'TODAS' ? notas : notas.filter((n) => n.papel === filtro);
  const selecionaveis = visiveis.filter((n) => n.temXml).map((n) => n.id);
  const todasMarcadas = selecionaveis.length > 0 && selecionaveis.every((id) => selecionadas.has(id));

  return (
    <div className="min-w-0 space-y-2">
      <div className="flex flex-wrap gap-1" role="tablist" aria-label="Tipo de nota">
        {FILTROS.filter((f) => f === 'TODAS' || contagem[f] > 0).map((f) => (
          <button
            key={f}
            type="button"
            role="tab"
            aria-selected={filtro === f}
            onClick={() => onFiltro(f)}
            className={cn(
              'rounded-full border px-3 py-1 text-xs transition-colors',
              filtro === f ? 'border-primary bg-primary/10 font-medium text-primary' : 'border-input hover:bg-muted',
            )}
          >
            {ROTULO_PAPEL[f]} <span className="tabular-nums text-muted-foreground">{contagem[f]}</span>
          </button>
        ))}
      </div>

      {/* Computador */}
      <div className="hidden overflow-hidden rounded-md border sm:block">
        <table className="w-full text-sm">
          <thead className="bg-muted/50 text-xs text-muted-foreground">
            <tr>
              <th className="w-10 px-3 py-2 text-left">
                <Checkbox
                  checked={todasMarcadas}
                  onCheckedChange={(v) => onSelecionar(selecionaveis, v === true)}
                  disabled={selecionaveis.length === 0}
                  aria-label="Selecionar todas as notas visíveis"
                />
              </th>
              <th className="px-2 py-2 text-left font-medium">Nº</th>
              <th className="px-2 py-2 text-left font-medium">Emissão</th>
              <th className="px-2 py-2 text-left font-medium">Tipo</th>
              <th className="px-2 py-2 text-left font-medium">Tomador / prestador</th>
              <th className="px-2 py-2 text-right font-medium">Valor</th>
              <th className="w-20 px-2 py-2" />
            </tr>
          </thead>
          <tbody>
            {visiveis.map((n) => (
              <tr key={n.id} className="border-t hover:bg-muted/30">
                <td className="px-3 py-1.5">
                  <Checkbox
                    checked={selecionadas.has(n.id)}
                    onCheckedChange={(v) => onSelecionar([n.id], v === true)}
                    disabled={!n.temXml}
                    aria-label={`Selecionar a nota ${n.numero ?? n.id}`}
                  />
                </td>
                <td className="px-2 py-1.5 font-medium tabular-nums">
                  <button type="button" className="hover:underline disabled:no-underline" onClick={() => onAbrir(n)} disabled={!n.temXml}>
                    {n.numero ?? '—'}
                  </button>
                </td>
                <td className="px-2 py-1.5 tabular-nums">{formatarData(n.dataEmissao)}</td>
                <td className="px-2 py-1.5"><Papel papel={n.papel} /></td>
                <td className="px-2 py-1.5 tabular-nums text-muted-foreground">{formatarDocumento(n.cnpjContraparte)}</td>
                <td className="px-2 py-1.5 text-right tabular-nums">{formatarMoeda(n.valorTotal)}</td>
                <td className="px-2 py-1.5">
                  <Acoes nota={n} onAbrir={() => onAbrir(n)} onBaixar={() => onBaixar(n)} baixando={baixandoId === n.id} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* Celular */}
      <div className="space-y-2 sm:hidden">
        <label className="flex items-center gap-2 px-1 text-xs text-muted-foreground">
          <Checkbox
            checked={todasMarcadas}
            onCheckedChange={(v) => onSelecionar(selecionaveis, v === true)}
            disabled={selecionaveis.length === 0}
          />
          Selecionar todas
        </label>
        {visiveis.map((n) => (
          <div key={n.id} className="flex items-start gap-3 rounded-md border p-3">
            <Checkbox
              className="mt-1"
              checked={selecionadas.has(n.id)}
              onCheckedChange={(v) => onSelecionar([n.id], v === true)}
              disabled={!n.temXml}
              aria-label={`Selecionar a nota ${n.numero ?? n.id}`}
            />
            <button type="button" className="min-w-0 flex-1 text-left" onClick={() => onAbrir(n)} disabled={!n.temXml}>
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-medium tabular-nums">Nº {n.numero ?? '—'}</span>
                <Papel papel={n.papel} />
              </div>
              <p className="text-xs tabular-nums text-muted-foreground">
                {formatarData(n.dataEmissao)} · {formatarDocumento(n.cnpjContraparte)}
              </p>
              <p className="text-sm font-medium tabular-nums">{formatarMoeda(n.valorTotal)}</p>
            </button>
            <Acoes nota={n} onAbrir={() => onAbrir(n)} onBaixar={() => onBaixar(n)} baixando={baixandoId === n.id} />
          </div>
        ))}
      </div>
    </div>
  );
}
