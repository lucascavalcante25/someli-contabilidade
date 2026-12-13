import { useEffect, useRef, useState } from 'react';
import { Loader2, Pause, Play } from 'lucide-react';
import { formatarDuracao, urlDoAnexo } from '@/lib/chatAnexos';
import { cn } from '@/lib/utils';

const VELOCIDADES = [1, 1.5, 2] as const;

interface Props {
  /** Anexo já no servidor (o áudio é baixado ao tocar) ou o endereço local de um áudio que ainda está subindo. */
  anexoId?: number;
  urlLocal?: string;
  duracaoSegundos: number | null;
  minha?: boolean;
}

/** Tocador de áudio no estilo do WhatsApp: tocar e pausar, barra de progresso, tempo e velocidade. */
export default function ChatAudioPlayer({ anexoId, urlLocal, duracaoSegundos, minha }: Props) {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [url, setUrl] = useState<string | undefined>(urlLocal);
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState(false);
  const [tocando, setTocando] = useState(false);
  const [atual, setAtual] = useState(0);
  const [total, setTotal] = useState(duracaoSegundos ?? 0);
  const [velocidade, setVelocidade] = useState<(typeof VELOCIDADES)[number]>(1);

  useEffect(() => () => audioRef.current?.pause(), []);

  useEffect(() => {
    if (audioRef.current) audioRef.current.playbackRate = velocidade;
  }, [velocidade]);

  const tocar = async () => {
    setErro(false);
    let endereco = url;
    if (!endereco && anexoId && anexoId > 0) {
      setCarregando(true);
      try {
        endereco = await urlDoAnexo(anexoId);
        setUrl(endereco);
      } catch {
        setErro(true);
        return;
      } finally {
        setCarregando(false);
      }
    }
    if (!endereco) return;
    let el = audioRef.current;
    if (!el) {
      el = new Audio(endereco);
      el.preload = 'auto';
      el.onloadedmetadata = () => {
        if (Number.isFinite(el!.duration) && el!.duration > 0) setTotal(el!.duration);
      };
      el.ontimeupdate = () => setAtual(el!.currentTime);
      el.onended = () => {
        setTocando(false);
        setAtual(0);
      };
      el.onpause = () => setTocando(false);
      el.onplay = () => setTocando(true);
      el.onerror = () => {
        setErro(true);
        setTocando(false);
      };
      audioRef.current = el;
    }
    el.playbackRate = velocidade;
    try {
      await el.play();
    } catch {
      setErro(true);
    }
  };

  const alternar = () => {
    if (tocando) audioRef.current?.pause();
    else void tocar();
  };

  const mover = (valor: number) => {
    setAtual(valor);
    if (audioRef.current) audioRef.current.currentTime = valor;
  };

  const proximaVelocidade = () => {
    const i = VELOCIDADES.indexOf(velocidade);
    setVelocidade(VELOCIDADES[(i + 1) % VELOCIDADES.length]);
  };

  const maximo = Math.max(total, atual, 0.1);

  return (
    <div className="flex w-[240px] max-w-full items-center gap-2 py-1">
      <button
        type="button"
        onClick={alternar}
        disabled={carregando}
        aria-label={tocando ? 'Pausar áudio' : 'Tocar áudio'}
        className={cn(
          'flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-primary-foreground',
          minha ? 'bg-primary' : 'bg-primary/90',
        )}
      >
        {carregando ? <Loader2 size={16} className="animate-spin" /> : tocando ? <Pause size={16} /> : <Play size={16} className="ml-0.5" />}
      </button>
      <div className="min-w-0 flex-1">
        <input
          type="range"
          min={0}
          max={maximo}
          step={0.1}
          value={Math.min(atual, maximo)}
          onChange={(e) => mover(Number(e.target.value))}
          aria-label="Posição do áudio"
          className="h-1 w-full cursor-pointer accent-primary"
        />
        <div className="mt-0.5 flex items-center justify-between text-[11px] text-muted-foreground">
          <span>{erro ? 'Não foi possível tocar' : formatarDuracao(tocando || atual > 0 ? atual : total)}</span>
          <button
            type="button"
            onClick={proximaVelocidade}
            aria-label={`Velocidade ${String(velocidade).replace('.', ',')}x. Toque para mudar`}
            className="rounded-full bg-background/70 px-1.5 font-semibold leading-4 text-foreground"
          >
            {String(velocidade).replace('.', ',')}x
          </button>
        </div>
      </div>
    </div>
  );
}
