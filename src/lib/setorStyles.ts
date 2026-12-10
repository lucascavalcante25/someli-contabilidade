/** Cores e rótulos curtos por setor — rastreabilidade visual na fila de trabalho. */

export const SETOR_META: Record<
  string,
  { label: string; className: string }
> = {
  FISCAL: {
    label: 'Fiscal',
    className: 'bg-rose-100 text-rose-800 border-rose-200 dark:bg-rose-500/15 dark:text-rose-200 dark:border-rose-500/30',
  },
  DEPARTAMENTO_PESSOAL: {
    label: 'DP',
    className: 'bg-violet-100 text-violet-800 border-violet-200 dark:bg-violet-500/15 dark:text-violet-200 dark:border-violet-500/30',
  },
  CONTABIL: {
    label: 'Contábil',
    className: 'bg-sky-100 text-sky-800 border-sky-200 dark:bg-sky-500/15 dark:text-sky-200 dark:border-sky-500/30',
  },
  FINANCEIRO: {
    label: 'Financeiro',
    className: 'bg-emerald-100 text-emerald-800 border-emerald-200 dark:bg-emerald-500/15 dark:text-emerald-200 dark:border-emerald-500/30',
  },
  GERENTE_CONTA: {
    label: 'Gerente',
    className: 'bg-amber-100 text-amber-900 border-amber-200 dark:bg-amber-500/15 dark:text-amber-200 dark:border-amber-500/30',
  },
  SOCIETARIO: {
    label: 'Societário',
    className: 'bg-indigo-100 text-indigo-800 border-indigo-200 dark:bg-indigo-500/15 dark:text-indigo-200 dark:border-indigo-500/30',
  },
  OUTROS: {
    label: 'Outros',
    className: 'bg-slate-100 text-slate-700 border-slate-200 dark:bg-slate-500/15 dark:text-slate-200 dark:border-slate-500/30',
  },
};

export function setorMeta(setor?: string | null) {
  if (!setor) return null;
  return (
    SETOR_META[setor] || {
      label: setor.replace(/_/g, ' '),
      className: 'bg-muted text-muted-foreground border-border',
    }
  );
}

export function isHttpUrl(url?: string | null): url is string {
  if (!url) return false;
  try {
    const u = new URL(url.trim());
    return u.protocol === 'http:' || u.protocol === 'https:';
  } catch {
    return false;
  }
}
