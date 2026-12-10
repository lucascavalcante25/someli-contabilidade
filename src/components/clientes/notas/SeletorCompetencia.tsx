import { ChevronLeft, ChevronRight } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { NfseCompetencia } from '@/lib/nfseNotas';

const MESES = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];

interface Props {
  anos: number[];
  competencias: NfseCompetencia[];
  /** AAAA-MM */
  selecionada: string;
  onSelecionar: (competencia: string) => void;
}

function totalDoMes(c: NfseCompetencia | undefined): number {
  return c ? c.prestadas + c.tomadas + c.canceladas + c.outras : 0;
}

/** Ano com setas + os 12 meses com a quantidade de notas de cada um. */
export default function SeletorCompetencia({ anos, competencias, selecionada, onSelecionar }: Props) {
  const ano = Number(selecionada.slice(0, 4));
  const idx = anos.indexOf(ano);
  const porMes = new Map(competencias.map((c) => [c.competencia, c]));

  const irParaAno = (novo: number) => {
    // Abre no mês mais recente com notas daquele ano; sem notas, em dezembro.
    const comNotas = competencias.filter((c) => c.competencia.startsWith(`${novo}-`)).map((c) => c.competencia);
    onSelecionar(comNotas[0] ?? `${novo}-12`);
  };

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => irParaAno(anos[idx + 1])}
          disabled={idx < 0 || idx >= anos.length - 1}
          className="rounded p-1.5 text-muted-foreground hover:bg-muted disabled:opacity-30"
          aria-label="Ano anterior"
        >
          <ChevronLeft size={16} />
        </button>
        <span className="text-sm font-semibold tabular-nums">{ano}</span>
        <button
          type="button"
          onClick={() => irParaAno(anos[idx - 1])}
          disabled={idx <= 0}
          className="rounded p-1.5 text-muted-foreground hover:bg-muted disabled:opacity-30"
          aria-label="Próximo ano"
        >
          <ChevronRight size={16} />
        </button>
      </div>
      <div className="grid grid-cols-6 gap-1 sm:grid-cols-12" role="listbox" aria-label={`Meses de ${ano}`}>
        {MESES.map((rotulo, i) => {
          const comp = `${ano}-${String(i + 1).padStart(2, '0')}`;
          const total = totalDoMes(porMes.get(comp));
          const ativo = comp === selecionada;
          return (
            <button
              key={comp}
              type="button"
              role="option"
              aria-selected={ativo}
              onClick={() => onSelecionar(comp)}
              className={cn(
                'flex flex-col items-center rounded-md border px-1 py-1.5 text-xs transition-colors',
                ativo
                  ? 'border-primary bg-primary text-primary-foreground'
                  : 'border-input hover:bg-muted',
                !ativo && total === 0 && 'text-muted-foreground/60',
              )}
            >
              <span className="font-medium capitalize">{rotulo}</span>
              <span className={cn('tabular-nums', !ativo && 'text-muted-foreground')}>{total || '–'}</span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
