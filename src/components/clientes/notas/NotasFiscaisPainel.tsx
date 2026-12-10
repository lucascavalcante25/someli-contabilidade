import { useCallback, useEffect, useMemo, useState } from 'react';
import { CalendarRange, ChevronDown, Download, KeyRound, List, Loader2, RefreshCw, WifiOff } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import NfseAdnPanel from '@/components/clientes/NfseAdnPanel';
import SeletorCompetencia from '@/components/clientes/notas/SeletorCompetencia';
import ListaNotasNfse, { type Baixando } from '@/components/clientes/notas/ListaNotasNfse';
import ResumoDoAno from '@/components/clientes/notas/ResumoDoAno';
import VisualizadorNfse from '@/components/clientes/notas/VisualizadorNfse';
import { useAuth } from '@/contexts/AuthContext';
import { Permissoes } from '@/lib/permissions';
import { cn } from '@/lib/utils';
import { ErroNfse, resumoSincronizacao, sincronizarNfse } from '@/lib/nfseAdn';
import { baixarXmlsNfse, competenciaAnterior, salvarNoNavegador } from '@/lib/nfseXmlExport';
import {
  anosDasCompetencias,
  baixarArquivoNota,
  carregarCompetencias,
  carregarNotas,
  formatarMoeda,
  type FiltroPapel,
  type NfseCompetencia,
  type NfseNota,
} from '@/lib/nfseNotas';

interface Props {
  clienteId: string;
  /** Ações extras no topo (ex.: botão fechar do modal). */
  extrasTopo?: React.ReactNode;
  titulo?: React.ReactNode;
}

function erroDe(e: unknown): ErroNfse {
  return e instanceof ErroNfse ? e : new ErroNfse(e instanceof Error ? e.message : 'Erro inesperado.', 'servidor');
}

/**
 * Tudo das NFS-e do cliente numa tela: certificado, busca no Portal Nacional, notas por ano e mês,
 * resumo do ano, a nota oficial (PDF) aberta no sistema e downloads de uma, das selecionadas ou de todas.
 * Usado no modal da lista de clientes e na aba "Notas fiscais" da ficha.
 */
export default function NotasFiscaisPainel({ clienteId, extrasTopo, titulo }: Props) {
  const { can } = useAuth();
  const podeBuscar = can(Permissoes.CLIENTES_EDITAR);

  const [competencias, setCompetencias] = useState<NfseCompetencia[]>([]);
  const [competencia, setCompetencia] = useState<string | null>(null);
  const [notas, setNotas] = useState<NfseNota[]>([]);
  const [carregando, setCarregando] = useState(true);
  const [erro, setErro] = useState<ErroNfse | null>(null);
  const [filtro, setFiltro] = useState<FiltroPapel>('TODAS');
  const [selecionadas, setSelecionadas] = useState<Set<number>>(new Set());
  const [aberta, setAberta] = useState<NfseNota | null>(null);
  const [certificadoAberto, setCertificadoAberto] = useState(false);
  const [buscando, setBuscando] = useState(false);
  const [baixando, setBaixando] = useState<Baixando>(null);
  const [visao, setVisao] = useState<'mes' | 'ano'>('mes');
  const [baixandoZip, setBaixandoZip] = useState<'todas' | 'selecionadas' | null>(null);

  const carregarResumo = useCallback(async () => {
    const lista = await carregarCompetencias(clienteId);
    setCompetencias(lista);
    return lista;
  }, [clienteId]);

  // Primeira carga: abre na competência mais recente com notas.
  useEffect(() => {
    let vivo = true;
    (async () => {
      setCarregando(true);
      try {
        const lista = await carregarResumo();
        if (vivo) setCompetencia((atual) => atual ?? lista[0]?.competencia ?? competenciaAnterior());
      } catch (e) {
        if (vivo) {
          setErro(erroDe(e));
          setCarregando(false);
        }
      }
    })();
    return () => {
      vivo = false;
    };
  }, [carregarResumo]);

  const carregarDaCompetencia = useCallback(async () => {
    if (!competencia) return;
    setCarregando(true);
    setErro(null);
    try {
      setNotas(await carregarNotas(clienteId, competencia));
    } catch (e) {
      setErro(erroDe(e));
    } finally {
      setCarregando(false);
    }
  }, [clienteId, competencia]);

  useEffect(() => {
    setSelecionadas(new Set());
    setAberta(null);
    void carregarDaCompetencia();
  }, [carregarDaCompetencia]);

  const recarregarTudo = useCallback(async () => {
    try {
      await carregarResumo();
    } catch {
      /* a lista mostra o próprio erro */
    }
    await carregarDaCompetencia();
  }, [carregarResumo, carregarDaCompetencia]);

  const buscarNovas = async () => {
    setBuscando(true);
    try {
      const r = await sincronizarNfse(clienteId);
      if (r.status === 'EM_DIA') toast.success(resumoSincronizacao(r));
      else toast.error(resumoSincronizacao(r));
      if (r.novas > 0 || r.canceladas > 0) await recarregarTudo();
    } catch (e) {
      toast.error(erroDe(e).message);
    } finally {
      setBuscando(false);
    }
  };

  const selecionar = (ids: number[], marcar: boolean) => {
    setSelecionadas((atual) => {
      const novo = new Set(atual);
      for (const id of ids) {
        if (marcar) novo.add(id);
        else novo.delete(id);
      }
      return novo;
    });
  };

  const baixarUma = async (nota: NfseNota, formato: 'pdf' | 'xml') => {
    setBaixando({ id: nota.id, formato });
    try {
      await baixarArquivoNota(clienteId, nota, formato, salvarNoNavegador);
    } catch (e) {
      toast.error(erroDe(e).message);
    } finally {
      setBaixando(null);
    }
  };

  const baixarZip = async (modo: 'todas' | 'selecionadas') => {
    if (!competencia) return;
    setBaixandoZip(modo);
    try {
      const ids = modo === 'selecionadas' ? [...selecionadas] : undefined;
      const r = await baixarXmlsNfse({ clienteId, competencia, ids });
      if (r === 'vazio') toast.info('Nenhum XML de NFS-e nesta competência.');
      else toast.success('Download do ZIP iniciado');
    } catch (e) {
      toast.error(erroDe(e).message);
    } finally {
      setBaixandoZip(null);
    }
  };

  const anos = useMemo(() => anosDasCompetencias(competencias, new Date().getFullYear()), [competencias]);
  const resumo = competencias.find((c) => c.competencia === competencia);
  const comXml = notas.filter((n) => n.temXml).length;

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <div className="flex items-start justify-between gap-3 pb-3">
        <div className="min-w-0">{titulo}</div>
        <div className="flex shrink-0 items-center gap-1">
          {podeBuscar && (
            <Button size="sm" onClick={() => void buscarNovas()} disabled={buscando} title="Traz as notas novas de todos os meses de uma vez">
              {buscando ? <Loader2 size={14} className="animate-spin" /> : <RefreshCw size={14} />}
              <span className="hidden sm:inline">{buscando ? 'Buscando…' : 'Buscar novas notas'}</span>
              <span className="sm:hidden">Buscar</span>
            </Button>
          )}
          {extrasTopo}
        </div>
      </div>

      <div className="min-h-0 flex-1 space-y-4 overflow-y-auto overflow-x-hidden pr-1">
        <section className="rounded-md border">
          <button
            type="button"
            onClick={() => setCertificadoAberto((v) => !v)}
            className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-sm"
            aria-expanded={certificadoAberto}
          >
            <span className="flex items-center gap-2 font-medium">
              <KeyRound size={14} className="text-primary" /> Certificado A1 e busca automática
            </span>
            <ChevronDown size={16} className={cn('shrink-0 transition-transform', certificadoAberto && 'rotate-180')} />
          </button>
          {certificadoAberto && (
            <div className="border-t p-2">
              <NfseAdnPanel clienteId={clienteId} mostrarZip={false} onNotasAtualizadas={() => void recarregarTudo()} />
            </div>
          )}
        </section>

        {aberta ? (
          <VisualizadorNfse
            clienteId={clienteId}
            nota={aberta}
            baixando={baixando?.id === aberta.id ? baixando.formato : null}
            onVoltar={() => setAberta(null)}
            onBaixar={(n, f) => void baixarUma(n, f)}
          />
        ) : (
          <>
            {competencia && (
              <div className="space-y-2">
                <div className="flex justify-end">
                  <div className="inline-flex rounded-md border p-0.5 text-xs" role="tablist" aria-label="Visão">
                    {(
                      [
                        ['mes', 'Notas do mês', List],
                        ['ano', 'Resumo do ano', CalendarRange],
                      ] as const
                    ).map(([v, rotulo, Icone]) => (
                      <button
                        key={v}
                        type="button"
                        role="tab"
                        aria-selected={visao === v}
                        onClick={() => setVisao(v)}
                        className={cn(
                          'flex items-center gap-1 rounded px-2 py-1',
                          visao === v ? 'bg-primary text-primary-foreground' : 'text-muted-foreground hover:bg-muted',
                        )}
                      >
                        <Icone size={12} /> {rotulo}
                      </button>
                    ))}
                  </div>
                </div>
                {visao === 'mes' ? (
                  <SeletorCompetencia
                    anos={anos}
                    competencias={competencias}
                    selecionada={competencia}
                    onSelecionar={(c) => {
                      setFiltro('TODAS');
                      setCompetencia(c);
                    }}
                  />
                ) : (
                  <ResumoDoAno
                    anos={anos}
                    competencias={competencias}
                    ano={Number(competencia.slice(0, 4))}
                    onAno={(ano) => {
                      const doAno = competencias.find((c) => c.competencia.startsWith(`${ano}-`));
                      setCompetencia(doAno?.competencia ?? `${ano}-12`);
                    }}
                    onMes={(c) => {
                      setFiltro('TODAS');
                      setCompetencia(c);
                      setVisao('mes');
                    }}
                  />
                )}
              </div>
            )}

            {visao === 'mes' && (
              <>
                {resumo && (
                  <div className="grid grid-cols-3 gap-2 text-xs">
                    <div className="rounded-md bg-success/10 p-2">
                      <p className="text-muted-foreground">Prestadas</p>
                      <p className="font-semibold tabular-nums">{formatarMoeda(resumo.valorPrestadas)}</p>
                    </div>
                    <div className="rounded-md bg-primary/10 p-2">
                      <p className="text-muted-foreground">Tomadas</p>
                      <p className="font-semibold tabular-nums">{formatarMoeda(resumo.valorTomadas)}</p>
                    </div>
                    <div className="rounded-md bg-destructive/10 p-2">
                      <p className="text-muted-foreground">Canceladas</p>
                      <p className="font-semibold tabular-nums">{resumo.canceladas}</p>
                    </div>
                  </div>
                )}

                {carregando && (
                  <p className="flex items-center gap-2 py-8 text-sm text-muted-foreground">
                    <Loader2 size={14} className="animate-spin" /> Carregando notas…
                  </p>
                )}

                {!carregando && erro && (
                  <div className="flex flex-wrap items-center gap-3 rounded-md border border-destructive/30 bg-destructive/5 p-3 text-sm">
                    {erro.tipo === 'rede' && <WifiOff size={16} className="shrink-0 text-destructive" />}
                    <span className="min-w-0 flex-1 text-destructive">{erro.message}</span>
                    <Button size="sm" variant="outline" onClick={() => void recarregarTudo()}>
                      Tentar de novo
                    </Button>
                  </div>
                )}

                {!carregando && !erro && notas.length === 0 && (
                  <div className="rounded-md border border-dashed p-6 text-center text-sm text-muted-foreground">
                    Nenhuma nota nesta competência.
                    {podeBuscar && ' Use “Buscar novas notas” para trazer as notas novas do Portal Nacional.'}
                  </div>
                )}

                {!carregando && !erro && notas.length > 0 && (
                  <ListaNotasNfse
                    notas={notas}
                    filtro={filtro}
                    onFiltro={setFiltro}
                    selecionadas={selecionadas}
                    onSelecionar={selecionar}
                    onAbrir={setAberta}
                    onBaixar={(n, f) => void baixarUma(n, f)}
                    baixando={baixando}
                  />
                )}
              </>
            )}
          </>
        )}
      </div>

      {!aberta && visao === 'mes' && comXml > 0 && (
        <div className="flex flex-col gap-2 border-t pt-3 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-xs text-muted-foreground">
            {selecionadas.size > 0
              ? `${selecionadas.size} selecionada(s)`
              : 'Clique numa nota para ver o PDF oficial. ZIP com os XMLs separados em prestadas, tomadas e canceladas.'}
          </p>
          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              onClick={() => void baixarZip('selecionadas')}
              disabled={selecionadas.size === 0 || baixandoZip !== null}
            >
              {baixandoZip === 'selecionadas' ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />}
              Baixar selecionadas
            </Button>
            <Button size="sm" onClick={() => void baixarZip('todas')} disabled={baixandoZip !== null}>
              {baixandoZip === 'todas' ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />}
              Baixar todas ({comXml})
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
