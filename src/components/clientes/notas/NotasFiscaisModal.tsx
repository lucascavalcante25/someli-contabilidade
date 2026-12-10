import { useCallback, useEffect, useMemo, useState } from 'react';
import { ChevronDown, Download, FileText, KeyRound, Loader2, RefreshCw, WifiOff, X } from 'lucide-react';
import { toast } from 'sonner';
import ModalShell from '@/components/shared/ModalShell';
import { Button } from '@/components/ui/button';
import NfseAdnPanel from '@/components/clientes/NfseAdnPanel';
import SeletorCompetencia from '@/components/clientes/notas/SeletorCompetencia';
import ListaNotasNfse from '@/components/clientes/notas/ListaNotasNfse';
import VisualizadorNfse from '@/components/clientes/notas/VisualizadorNfse';
import { useAuth } from '@/contexts/AuthContext';
import { Permissoes } from '@/lib/permissions';
import { cn } from '@/lib/utils';
import { ErroNfse, resumoSincronizacao, sincronizarNfse } from '@/lib/nfseAdn';
import { baixarXmlsNfse, competenciaAnterior, salvarNoNavegador } from '@/lib/nfseXmlExport';
import {
  anosDasCompetencias,
  baixarXmlNota,
  carregarCompetencias,
  carregarNotas,
  formatarMoeda,
  type FiltroPapel,
  type NfseCompetencia,
  type NfseNota,
} from '@/lib/nfseNotas';

interface Props {
  clienteId: string;
  clienteNome: string;
  onClose: () => void;
}

function erroDe(e: unknown): ErroNfse {
  return e instanceof ErroNfse ? e : new ErroNfse(e instanceof Error ? e.message : 'Erro inesperado.', 'servidor');
}

/**
 * Tudo das NFS-e do cliente numa tela: certificado, busca no Portal Nacional, notas por ano e mês,
 * abrir a nota no sistema e baixar uma, as selecionadas ou todas da competência.
 */
export default function NotasFiscaisModal({ clienteId, clienteNome, onClose }: Props) {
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
  const [baixandoId, setBaixandoId] = useState<number | null>(null);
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

  const baixarUma = async (nota: NfseNota) => {
    setBaixandoId(nota.id);
    try {
      await baixarXmlNota(clienteId, nota, salvarNoNavegador);
    } catch (e) {
      toast.error(erroDe(e).message);
    } finally {
      setBaixandoId(null);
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
    <ModalShell onClose={onClose} maxWidth="3xl" fixedSize>
      <div className="flex items-start justify-between gap-3 pb-3">
        <div className="min-w-0">
          <h2 className="flex items-center gap-2 text-lg font-semibold">
            <FileText size={18} className="shrink-0 text-primary" /> Notas fiscais de serviço
          </h2>
          <p className="truncate text-sm text-primary">{clienteNome}</p>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          {podeBuscar && (
            <Button size="sm" onClick={() => void buscarNovas()} disabled={buscando}>
              {buscando ? <Loader2 size={14} className="animate-spin" /> : <RefreshCw size={14} />}
              <span className="hidden sm:inline">{buscando ? 'Buscando…' : 'Buscar novas notas'}</span>
              <span className="sm:hidden">Buscar</span>
            </Button>
          )}
          <button type="button" onClick={onClose} className="rounded p-1.5 text-muted-foreground hover:bg-muted" aria-label="Fechar">
            <X size={18} />
          </button>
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
              <KeyRound size={14} className="text-primary" /> Certificado A1 e busca no Portal Nacional
            </span>
            <ChevronDown size={16} className={cn('shrink-0 transition-transform', certificadoAberto && 'rotate-180')} />
          </button>
          {certificadoAberto && (
            <div className="border-t p-2">
              <NfseAdnPanel clienteId={clienteId} mostrarZip={false} onNotasAtualizadas={() => void recarregarTudo()} />
            </div>
          )}
        </section>

        {competencia && (
          <SeletorCompetencia
            anos={anos}
            competencias={competencias}
            selecionada={competencia}
            onSelecionar={(c) => {
              setFiltro('TODAS');
              setCompetencia(c);
            }}
          />
        )}

        {aberta ? (
          <VisualizadorNfse
            clienteId={clienteId}
            nota={aberta}
            baixando={baixandoId === aberta.id}
            onVoltar={() => setAberta(null)}
            onBaixar={(n) => void baixarUma(n)}
          />
        ) : (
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
                onBaixar={(n) => void baixarUma(n)}
                baixandoId={baixandoId}
              />
            )}
          </>
        )}
      </div>

      {!aberta && comXml > 0 && (
        <div className="flex flex-col gap-2 border-t pt-3 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-xs text-muted-foreground">
            {selecionadas.size > 0 ? `${selecionadas.size} selecionada(s)` : 'ZIP separado em prestadas, tomadas e canceladas'}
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
    </ModalShell>
  );
}
