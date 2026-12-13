import { useEffect, useRef, useState } from 'react';
import { SendHorizontal, Square, Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { DURACAO_MAXIMA_AUDIO, escolherFormatoAudio, formatarDuracao, nomeDoAudio } from '@/lib/chatAnexos';
import ChatAudioPlayer from './ChatAudioPlayer';

interface Props {
  onEnviar: (arquivo: File, duracaoSegundos: number) => void;
  onFechar: () => void;
  onErro: (mensagem: string) => void;
}

type Fase = 'pedindo' | 'gravando' | 'ouvindo';

function mensagemDeErro(e: unknown): string {
  const nome = typeof e === 'object' && e !== null && 'name' in e ? String((e as { name: unknown }).name) : '';
  if (nome === 'NotAllowedError' || nome === 'SecurityError') {
    return 'Permita o uso do microfone para este site nas configurações do navegador e tente de novo.';
  }
  if (nome === 'NotFoundError') return 'Nenhum microfone encontrado neste aparelho.';
  if (nome === 'NotReadableError') return 'O microfone está em uso por outro aplicativo.';
  return 'Não foi possível começar a gravação. Tente de novo.';
}

/**
 * Grava um áudio pelo microfone (o próprio navegador grava: webm no Chrome/Android, mp4 no Safari/iPhone).
 * Começa a gravar ao abrir; "Parar e ouvir" deixa conferir antes de enviar. Para sozinho em 5 minutos.
 */
export default function ChatGravadorAudio({ onEnviar, onFechar, onErro }: Props) {
  const [fase, setFase] = useState<Fase>('pedindo');
  const [segundos, setSegundos] = useState(0);
  const [gravado, setGravado] = useState<{ arquivo: File; url: string; duracao: number } | null>(null);
  const gravadorRef = useRef<MediaRecorder | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const inicioRef = useRef(0);
  const descartadoRef = useRef(false);

  const soltarMicrofone = () => {
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
  };

  useEffect(() => {
    let cancelado = false;
    descartadoRef.current = false;
    const comecar = async () => {
      const Gravador = typeof window !== 'undefined' ? window.MediaRecorder : undefined;
      if (!navigator.mediaDevices?.getUserMedia || !Gravador) {
        onErro('Este navegador não consegue gravar áudio. Atualize o navegador ou use outro.');
        onFechar();
        return;
      }
      try {
        const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
        if (cancelado) {
          stream.getTracks().forEach((t) => t.stop());
          return;
        }
        streamRef.current = stream;
        const formato = escolherFormatoAudio((t) => Gravador.isTypeSupported(t));
        const gravador = formato ? new Gravador(stream, { mimeType: formato }) : new Gravador(stream);
        const pedacos: Blob[] = [];
        gravador.ondataavailable = (e) => {
          if (e.data && e.data.size > 0) pedacos.push(e.data);
        };
        gravador.onstop = () => {
          soltarMicrofone();
          if (descartadoRef.current) return;
          const tipo = gravador.mimeType || formato || 'audio/webm';
          const blob = new Blob(pedacos, { type: tipo });
          const duracao = Math.max(1, Math.round((Date.now() - inicioRef.current) / 1000));
          const arquivo = new File([blob], nomeDoAudio(tipo), { type: tipo.split(';')[0] });
          setGravado({ arquivo, url: URL.createObjectURL(blob), duracao });
          setFase('ouvindo');
        };
        gravadorRef.current = gravador;
        inicioRef.current = Date.now();
        gravador.start(250);
        setFase('gravando');
      } catch (e) {
        if (!cancelado) {
          onErro(mensagemDeErro(e));
          onFechar();
        }
      }
    };
    void comecar();
    return () => {
      cancelado = true;
      descartadoRef.current = true;
      if (gravadorRef.current?.state === 'recording') gravadorRef.current.stop();
      soltarMicrofone();
    };
    // Grava uma vez ao abrir; as funções do pai não reiniciam a gravação.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (fase !== 'gravando') return;
    const t = setInterval(() => {
      const s = Math.floor((Date.now() - inicioRef.current) / 1000);
      setSegundos(s);
      if (s >= DURACAO_MAXIMA_AUDIO) gravadorRef.current?.stop();
    }, 250);
    return () => clearInterval(t);
  }, [fase]);

  useEffect(() => () => {
    if (gravado) URL.revokeObjectURL(gravado.url);
  }, [gravado]);

  const descartar = () => {
    descartadoRef.current = true;
    if (gravadorRef.current?.state === 'recording') gravadorRef.current.stop();
    soltarMicrofone();
    onFechar();
  };

  const parar = () => {
    if (gravadorRef.current?.state === 'recording') gravadorRef.current.stop();
  };

  return (
    <div className="flex min-w-0 flex-1 items-center gap-2" role="group" aria-label="Gravação de áudio">
      <Button type="button" variant="ghost" size="icon" className="h-10 w-10 shrink-0 text-destructive" onClick={descartar}
        aria-label="Descartar áudio">
        <Trash2 size={18} />
      </Button>
      {fase === 'ouvindo' && gravado ? (
        <div className="min-w-0 flex-1 rounded-full bg-muted px-2">
          <ChatAudioPlayer urlLocal={gravado.url} duracaoSegundos={gravado.duracao} minha />
        </div>
      ) : (
        <div className="flex min-w-0 flex-1 items-center gap-2 rounded-full bg-muted px-3 py-2 text-sm" aria-live="polite">
          <span className="h-2.5 w-2.5 shrink-0 animate-pulse rounded-full bg-destructive" aria-hidden />
          <span className="truncate">{fase === 'pedindo' ? 'Abrindo o microfone…' : 'Gravando'}</span>
          <span className="ml-auto tabular-nums">{formatarDuracao(segundos)}</span>
        </div>
      )}
      {fase === 'ouvindo' && gravado ? (
        <Button type="button" size="icon" className="h-10 w-10 shrink-0" onClick={() => onEnviar(gravado.arquivo, gravado.duracao)}
          aria-label="Enviar áudio">
          <SendHorizontal size={18} />
        </Button>
      ) : (
        <Button type="button" size="icon" className="h-10 w-10 shrink-0" onClick={parar} disabled={fase !== 'gravando'}
          aria-label="Parar e ouvir">
          <Square size={16} />
        </Button>
      )}
    </div>
  );
}
