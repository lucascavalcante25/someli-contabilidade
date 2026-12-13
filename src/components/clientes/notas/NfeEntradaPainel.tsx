import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, Info, Loader2, RefreshCw, WifiOff } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Switch } from '@/components/ui/switch';
import { maskCnpj } from '@/lib/masks';
import { cn } from '@/lib/utils';
import { ErroNfse, formatarDataHora, resumoSincronizacao, type TomSituacao } from '@/lib/nfseAdn';
import { formatarMoeda } from '@/lib/nfseNotas';
import {
  alterarBuscaEntrada,
  buscarEntradaAgora,
  carregarNotasEntrada,
  carregarStatusEntrada,
  competenciaAtual,
  mesAnterior,
  mesSeguinte,
  rotuloMes,
  situacaoEntrada,
  totaisEntrada,
  type NfeEntrada,
} from '@/lib/nfeEntrada';

interface Props {
  clienteId: string;
  podeEditar: boolean;
  competenciaInicial?: string;
}

const TOM: Record<TomSituacao, string> = {
  ok: 'bg-success/15 text-success',
  alerta: 'bg-warning/15 text-warning-foreground',
  erro: 'bg-destructive/10 text-destructive',
  neutro: 'bg-muted text-muted-foreground',
};

const SITUACAO_NOTA: Record<NfeEntrada['situacao'], { rotulo: string; classe: string }> = {
  AUTORIZADA: { rotulo: 'Autorizada', classe: 'bg-success/15 text-success' },
  CANCELADA: { rotulo: 'Cancelada', classe: 'bg-destructive/10 text-destructive' },
  DENEGADA: { rotulo: 'Denegada', classe: 'bg-destructive/10 text-destructive' },
};

function mensagemDe(e: unknown): string {
  return e instanceof Error ? e.message : 'Erro inesperado.';
}

function maiuscula(texto: string): string {
  return texto.charAt(0).toUpperCase() + texto.slice(1);
}

function dataCurta(iso: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '—' : d.toLocaleDateString('pt-BR');
}

/**
 * NF-e que os fornecedores emitiram para o cliente, trazidas da SEFAZ só pelo resumo:
 * o sistema não manifesta ciência, então nada muda para o Fortes.
 */
export default function NfeEntradaPainel({ clienteId, podeEditar, competenciaInicial }: Props) {
  const qc = useQueryClient();
  const [competencia, setCompetencia] = useState(competenciaInicial ?? competenciaAtual());

  const status = useQuery({ queryKey: ['nfe-entrada', clienteId, 'status'], queryFn: () => carregarStatusEntrada(clienteId) });
  const notas = useQuery({
    queryKey: ['nfe-entrada', clienteId, 'notas', competencia],
    queryFn: () => carregarNotasEntrada(clienteId, competencia),
  });

  const ligar = useMutation({
    mutationFn: (ativo: boolean) => alterarBuscaEntrada(clienteId, ativo),
    onSuccess: (s) => {
      qc.setQueryData(['nfe-entrada', clienteId, 'status'], s);
      toast.success(s.ativo ? 'Busca de NF-e de entrada ligada.' : 'Busca de NF-e de entrada pausada.');
    },
    onError: (e) => toast.error(mensagemDe(e)),
  });

  const buscar = useMutation({
    mutationFn: () => buscarEntradaAgora(clienteId),
    onSuccess: (r) => {
      if (r.status === 'EM_DIA') toast.success(resumoSincronizacao(r));
      else toast.error(r.mensagem);
      void qc.invalidateQueries({ queryKey: ['nfe-entrada', clienteId] });
    },
    onError: (e) => toast.error(mensagemDe(e)),
  });

  const s = status.data;
  const situacao = s ? situacaoEntrada(s) : null;
  const lista = notas.data ?? [];
  const totais = totaisEntrada(lista);
  const erroNotas = notas.error;

  return (
    <div className="space-y-4">
      <section className="space-y-3 rounded-md border p-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2">
            <h3 className="text-sm font-medium">Busca na SEFAZ</h3>
            {situacao && (
              <span className={cn('rounded-full px-2 py-0.5 text-xs font-medium', TOM[situacao.tom])}>{situacao.rotulo}</span>
            )}
          </div>
          {s?.temCertificado && podeEditar && (
            <div className="flex items-center gap-3">
              <label className="flex items-center gap-2 text-xs text-muted-foreground">
                <Switch
                  checked={s.ativo}
                  disabled={ligar.isPending}
                  onCheckedChange={(v) => ligar.mutate(v)}
                  aria-label="Busca automática de NF-e de entrada"
                />
                Automática
              </label>
              <Button size="sm" onClick={() => buscar.mutate()} disabled={buscar.isPending}>
                {buscar.isPending ? <Loader2 size={14} className="animate-spin" /> : <RefreshCw size={14} />}
                {buscar.isPending ? 'Buscando…' : 'Buscar agora'}
              </Button>
            </div>
          )}
        </div>

        {status.isLoading && (
          <p className="flex items-center gap-2 text-xs text-muted-foreground">
            <Loader2 size={12} className="animate-spin" /> Carregando situação…
          </p>
        )}
        {status.error && <p className="text-xs text-destructive">{mensagemDe(status.error)}</p>}

        {s && !s.temCertificado && (
          <p className="text-xs text-muted-foreground">
            Para buscar as NF-e de entrada, envie o certificado A1 do cliente na aba NFS-e, em “Certificado A1 e busca
            automática”. O mesmo certificado serve para as duas buscas.
          </p>
        )}
        {s?.temCertificado && (
          <dl className="grid grid-cols-1 gap-x-4 gap-y-1 text-xs sm:grid-cols-2">
            <div className="flex gap-1">
              <dt className="text-muted-foreground">Última busca:</dt>
              <dd>{formatarDataHora(s.ultimaConsulta)}</dd>
            </div>
            <div className="flex gap-1">
              <dt className="text-muted-foreground">Próxima liberada:</dt>
              <dd>{formatarDataHora(s.proximaConsulta)}</dd>
            </div>
            {s.ultimaMensagem && (
              <div className="sm:col-span-2">
                <dd className="break-words text-muted-foreground">{s.ultimaMensagem}</dd>
              </div>
            )}
            {s.ativo && !s.agendamentoLigado && (
              <div className="sm:col-span-2">
                <dd className="text-muted-foreground">A busca de hora em hora está desligada no servidor; use “Buscar agora”.</dd>
              </div>
            )}
          </dl>
        )}
        <p className="flex items-start gap-1.5 rounded bg-muted/60 p-2 text-xs text-muted-foreground">
          <Info size={12} className="mt-0.5 shrink-0" />
          Só o resumo das notas, sem dar ciência da operação: nada muda para o Fortes. A SEFAZ guarda as notas por 90 dias e
          só aceita uma busca por hora.
        </p>
      </section>

      <div className="flex items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => setCompetencia(mesAnterior(competencia))}
          className="rounded p-1.5 text-muted-foreground hover:bg-muted"
          aria-label="Mês anterior"
        >
          <ChevronLeft size={16} />
        </button>
        <span className="text-sm font-medium">{maiuscula(rotuloMes(competencia))}</span>
        <button
          type="button"
          onClick={() => setCompetencia(mesSeguinte(competencia))}
          disabled={competencia >= competenciaAtual()}
          className="rounded p-1.5 text-muted-foreground hover:bg-muted disabled:opacity-30"
          aria-label="Próximo mês"
        >
          <ChevronRight size={16} />
        </button>
      </div>

      {notas.isLoading && (
        <p className="flex items-center gap-2 py-8 text-sm text-muted-foreground">
          <Loader2 size={14} className="animate-spin" /> Carregando notas…
        </p>
      )}

      {erroNotas && (
        <div className="flex flex-wrap items-center gap-3 rounded-md border border-destructive/30 bg-destructive/5 p-3 text-sm">
          {erroNotas instanceof ErroNfse && erroNotas.tipo === 'rede' && <WifiOff size={16} className="shrink-0 text-destructive" />}
          <span className="min-w-0 flex-1 text-destructive">{mensagemDe(erroNotas)}</span>
          <Button size="sm" variant="outline" onClick={() => void notas.refetch()}>
            Tentar de novo
          </Button>
        </div>
      )}

      {notas.isSuccess && lista.length === 0 && (
        <div className="rounded-md border border-dashed p-6 text-center text-sm text-muted-foreground">
          Nenhuma NF-e de entrada em {rotuloMes(competencia)}.
        </div>
      )}

      {notas.isSuccess && lista.length > 0 && (
        <>
          <div className="grid grid-cols-3 gap-2 text-xs">
            <div className="rounded-md bg-primary/10 p-2">
              <p className="text-muted-foreground">Notas</p>
              <p className="font-semibold tabular-nums">{totais.quantidade}</p>
            </div>
            <div className="rounded-md bg-success/10 p-2">
              <p className="text-muted-foreground">Valor</p>
              <p className="font-semibold tabular-nums">{formatarMoeda(totais.valor)}</p>
            </div>
            <div className="rounded-md bg-destructive/10 p-2">
              <p className="text-muted-foreground">Canceladas</p>
              <p className="font-semibold tabular-nums">{totais.canceladas}</p>
            </div>
          </div>
          <ul className="divide-y rounded-md border">
            {lista.map((n) => {
              const sit = SITUACAO_NOTA[n.situacao] ?? SITUACAO_NOTA.AUTORIZADA;
              return (
                <li key={n.id} className="flex flex-col gap-1 p-3 text-sm sm:flex-row sm:items-center sm:justify-between">
                  <div className="min-w-0">
                    <p className="truncate font-medium">{n.nomeEmitente ?? 'Emitente não informado'}</p>
                    <p className="text-xs text-muted-foreground">
                      {n.cnpjEmitente && n.cnpjEmitente.length === 14 ? maskCnpj(n.cnpjEmitente) : n.cnpjEmitente ?? '—'}
                      {' · '}Nº {n.numero ?? '—'}
                      {n.serie ? ` / série ${n.serie}` : ''}
                      {' · '}
                      {dataCurta(n.dataEmissao)}
                    </p>
                    <p className="break-all text-[11px] text-muted-foreground/80">{n.chave}</p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2 sm:flex-col sm:items-end">
                    <span className={cn('font-semibold tabular-nums', n.situacao !== 'AUTORIZADA' && 'line-through opacity-60')}>
                      {formatarMoeda(n.valorTotal)}
                    </span>
                    <span className={cn('rounded-full px-2 py-0.5 text-[11px] font-medium', sit.classe)}>{sit.rotulo}</span>
                  </div>
                </li>
              );
            })}
          </ul>
        </>
      )}
    </div>
  );
}
