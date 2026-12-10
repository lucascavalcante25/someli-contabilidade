import { ChevronLeft, ChevronRight } from 'lucide-react';
import { formatarMoeda, resumoDoAno, type NfseCompetencia } from '@/lib/nfseNotas';

const MESES = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'];

interface Props {
  anos: number[];
  competencias: NfseCompetencia[];
  ano: number;
  onAno: (ano: number) => void;
  /** Clicar num mês abre as notas dele. */
  onMes: (competencia: string) => void;
}

/** O ano em 12 linhas: prestadas, tomadas e canceladas por mês, com total. Canceladas fora dos valores. */
export default function ResumoDoAno({ anos, competencias, ano, onAno, onMes }: Props) {
  const { meses, total } = resumoDoAno(competencias, ano);
  const idx = anos.indexOf(ano);
  const celula = (qtd: number, valor: number) =>
    qtd === 0 ? (
      <span className="text-muted-foreground/60">–</span>
    ) : (
      <>
        <span className="tabular-nums">{qtd}</span>
        <span className="block text-[11px] text-muted-foreground tabular-nums">{formatarMoeda(valor)}</span>
      </>
    );

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => onAno(anos[idx + 1])}
          disabled={idx < 0 || idx >= anos.length - 1}
          className="rounded p-1.5 text-muted-foreground hover:bg-muted disabled:opacity-30"
          aria-label="Ano anterior"
        >
          <ChevronLeft size={16} />
        </button>
        <span className="text-sm font-semibold tabular-nums">{ano}</span>
        <button
          type="button"
          onClick={() => onAno(anos[idx - 1])}
          disabled={idx <= 0}
          className="rounded p-1.5 text-muted-foreground hover:bg-muted disabled:opacity-30"
          aria-label="Próximo ano"
        >
          <ChevronRight size={16} />
        </button>
      </div>
      <div className="overflow-x-auto rounded-md border">
        <table className="w-full text-xs sm:text-sm">
          <thead className="bg-muted/50 text-xs text-muted-foreground">
            <tr>
              <th className="px-2 py-2 sm:px-3 text-left font-medium">Mês</th>
              <th className="px-2 py-2 sm:px-3 text-right font-medium">Prestadas</th>
              <th className="px-2 py-2 sm:px-3 text-right font-medium">Tomadas</th>
              <th className="px-2 py-2 sm:px-3 text-right font-medium">
                <span className="hidden sm:inline">Canceladas</span>
                <span className="sm:hidden">Canc.</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {meses.map((m, i) => (
              <tr key={m.competencia} className="cursor-pointer border-t hover:bg-muted/30" onClick={() => onMes(m.competencia)}>
                <td className="px-2 py-1.5 sm:px-3">
                  <button type="button" className="text-left hover:underline">
                    {MESES[i]}
                  </button>
                </td>
                <td className="px-2 py-1.5 sm:px-3 text-right">{celula(m.prestadas, m.valorPrestadas)}</td>
                <td className="px-2 py-1.5 sm:px-3 text-right">{celula(m.tomadas, m.valorTomadas)}</td>
                <td className="px-2 py-1.5 sm:px-3 text-right tabular-nums">
                  {m.canceladas || <span className="text-muted-foreground/60">–</span>}
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot className="border-t-2 bg-muted/30 font-semibold">
            <tr>
              <td className="px-2 py-2 sm:px-3">Total</td>
              <td className="px-2 py-2 sm:px-3 text-right">{celula(total.prestadas, total.valorPrestadas)}</td>
              <td className="px-2 py-2 sm:px-3 text-right">{celula(total.tomadas, total.valorTomadas)}</td>
              <td className="px-2 py-2 sm:px-3 text-right tabular-nums">{total.canceladas}</td>
            </tr>
          </tfoot>
        </table>
      </div>
    </div>
  );
}
