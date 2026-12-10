import { useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { cn } from '@/lib/utils';
import { formatarMoeda, resumoDoAno, type LinhaResumo, type NfseCompetencia } from '@/lib/nfseNotas';

const MESES = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'];

interface Props {
  anos: number[];
  competencias: NfseCompetencia[];
  ano: number;
  onAno: (ano: number) => void;
  /** Clicar num mês abre as notas dele. */
  onMes: (competencia: string) => void;
}

function plural(n: number, um: string, varios: string) {
  return `${n} ${n === 1 ? um : varios}`;
}

function Cartao({ titulo, valor, detalhe, destaque }: { titulo: string; valor: string; detalhe: string; destaque?: boolean }) {
  return (
    <div className={cn('rounded-md border p-3', destaque && 'border-primary/30 bg-primary/5')}>
      <p className="text-xs text-muted-foreground">{titulo}</p>
      <p className="text-lg font-semibold tabular-nums">{valor}</p>
      <p className="text-xs text-muted-foreground">{detalhe}</p>
    </div>
  );
}

/**
 * O ano de relance: totais em cartões e o faturamento (notas prestadas) mês a mês em barras.
 * Passar o mouse (ou tocar) num mês mostra o detalhe; clicar abre as notas do mês. Canceladas fora dos valores.
 */
export default function ResumoDoAno({ anos, competencias, ano, onAno, onMes }: Props) {
  const { meses, total } = resumoDoAno(competencias, ano);
  const idx = anos.indexOf(ano);
  const maior = Math.max(...meses.map((m) => m.valorPrestadas), 0);
  const comNotas = meses.filter((m) => m.prestadas + m.tomadas + m.canceladas > 0);
  const ultimoComNotas = comNotas[comNotas.length - 1];
  const [foco, setFoco] = useState<string | null>(null);
  const mesFoco: LinhaResumo | undefined = meses.find((m) => m.competencia === foco) ?? ultimoComNotas;
  const nomeMes = (m: LinhaResumo) => MESES[Number(m.competencia.slice(5, 7)) - 1];
  const mediaMensal = comNotas.length > 0 ? total.valorPrestadas / comNotas.length : 0;

  return (
    <div className="space-y-3">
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

      <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
        <Cartao
          destaque
          titulo="Faturamento no ano (prestadas)"
          valor={formatarMoeda(total.valorPrestadas)}
          detalhe={`${plural(total.prestadas, 'nota', 'notas')} · média ${formatarMoeda(mediaMensal)}/mês`}
        />
        <Cartao titulo="Serviços tomados no ano" valor={formatarMoeda(total.valorTomadas)} detalhe={plural(total.tomadas, 'nota', 'notas')} />
        <Cartao
          titulo="Canceladas no ano"
          valor={String(total.canceladas)}
          detalhe="fora dos valores acima"
        />
      </div>

      {comNotas.length === 0 ? (
        <div className="rounded-md border border-dashed p-6 text-center text-sm text-muted-foreground">
          Nenhuma nota em {ano}.
        </div>
      ) : (
        <div className="rounded-md border p-3">
          <p className="mb-2 text-xs font-medium text-muted-foreground">Faturamento por mês</p>
          <div className="flex h-40 items-end gap-0.5 sm:gap-1" onMouseLeave={() => setFoco(null)}>
            {meses.map((m) => {
              const altura = maior > 0 ? Math.max((m.valorPrestadas / maior) * 100, m.valorPrestadas > 0 ? 3 : 0) : 0;
              const ativo = mesFoco?.competencia === m.competencia;
              const nome = nomeMes(m);
              return (
                <button
                  key={m.competencia}
                  type="button"
                  onMouseEnter={() => setFoco(m.competencia)}
                  onFocus={() => setFoco(m.competencia)}
                  onClick={() => onMes(m.competencia)}
                  className="group flex h-full min-w-0 flex-1 flex-col justify-end rounded-sm hover:bg-muted/50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary"
                  aria-label={`${nome}: ${plural(m.prestadas, 'prestada', 'prestadas')}, ${formatarMoeda(m.valorPrestadas)}; ${plural(m.tomadas, 'tomada', 'tomadas')}, ${formatarMoeda(m.valorTomadas)}; ${plural(m.canceladas, 'cancelada', 'canceladas')}. Abrir notas do mês.`}
                >
                  <span
                    className={cn('mx-auto block w-full max-w-10 rounded-t', ativo ? 'bg-primary' : 'bg-primary/45 group-hover:bg-primary/70')}
                    style={{ height: `${altura}%` }}
                  />
                </button>
              );
            })}
          </div>
          <div className="mt-1 flex gap-0.5 border-t pt-1 sm:gap-1">
            {meses.map((m) => (
              <span
                key={m.competencia}
                className={cn(
                  'min-w-0 flex-1 text-center text-[10px] capitalize sm:text-xs',
                  mesFoco?.competencia === m.competencia ? 'font-semibold text-foreground' : 'text-muted-foreground',
                )}
              >
                {nomeMes(m).slice(0, 3).toLowerCase()}
              </span>
            ))}
          </div>

          {mesFoco && (
            <div className="mt-3 flex flex-col gap-2 rounded-md bg-muted/40 p-3 text-sm sm:flex-row sm:items-center sm:justify-between">
              <p className="font-semibold">
                {nomeMes(mesFoco)} de {ano}
              </p>
              <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs">
                <span>
                  <span className="text-muted-foreground">Prestadas </span>
                  <span className="font-medium tabular-nums">
                    {mesFoco.prestadas} · {formatarMoeda(mesFoco.valorPrestadas)}
                  </span>
                </span>
                <span>
                  <span className="text-muted-foreground">Tomadas </span>
                  <span className="font-medium tabular-nums">
                    {mesFoco.tomadas} · {formatarMoeda(mesFoco.valorTomadas)}
                  </span>
                </span>
                <span>
                  <span className="text-muted-foreground">Canceladas </span>
                  <span className="font-medium tabular-nums">{mesFoco.canceladas}</span>
                </span>
              </div>
              <button
                type="button"
                onClick={() => onMes(mesFoco.competencia)}
                className="shrink-0 rounded border border-input px-2 py-1 text-xs font-medium hover:bg-muted"
              >
                Ver notas do mês
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
