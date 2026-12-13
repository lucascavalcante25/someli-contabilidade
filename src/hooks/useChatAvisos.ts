import { useCallback, useEffect, useRef, useState } from 'react';
import { decidirAviso, textoDaNotificacao, tituloComContador } from '@/lib/chatAvisos';
import type { ChatConversa, ChatMensagem } from '@/lib/chatEstado';

export type PermissaoAvisos = NotificationPermission | 'indisponivel';

const TITULO_BASE_PADRAO = 'SOMELI Contabilidade';
const INTERVALO_SOM_MS = 1500;

function notificacaoDisponivel(): boolean {
  return typeof window !== 'undefined' && typeof window.Notification === 'function';
}

function permissaoAtual(): PermissaoAvisos {
  return notificacaoDisponivel() ? window.Notification.permission : 'indisponivel';
}

let audio: AudioContext | null = null;

/** Dois toques curtos gerados no navegador (sem arquivo de som para baixar). */
function tocarSom() {
  try {
    const Ctx = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!Ctx) return;
    audio = audio ?? new Ctx();
    const ctx = audio;
    if (ctx.state === 'suspended') void ctx.resume();
    [0, 0.12].forEach((atraso, i) => {
      const osc = ctx.createOscillator();
      const ganho = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.value = i === 0 ? 880 : 1175;
      const t = ctx.currentTime + atraso;
      ganho.gain.setValueAtTime(0.0001, t);
      ganho.gain.exponentialRampToValueAtTime(0.18, t + 0.01);
      ganho.gain.exponentialRampToValueAtTime(0.0001, t + 0.1);
      osc.connect(ganho).connect(ctx.destination);
      osc.start(t);
      osc.stop(t + 0.11);
    });
  } catch {
    /* sem som: o navegador bloqueou o áudio antes de algum clique */
  }
}

/**
 * Avisos do chat fora da conversa aberta: contador no título da aba, som e notificação do navegador.
 * Ocupado e "som desligado" só tiram o som; conversa silenciada só avisa quando mencionam a pessoa.
 */
export function useChatAvisos(p: {
  naoLidas: number;
  euId: number | undefined;
  somAtivo: boolean;
  status: string | undefined;
  aoAbrir?: (conversaId: number, mensagemId: number) => void;
}) {
  const [permissao, setPermissao] = useState<PermissaoAvisos>(permissaoAtual);
  const baseRef = useRef<string>('');
  if (!baseRef.current && typeof document !== 'undefined') {
    baseRef.current = document.title.replace(/^\(\d+\+?\) /, '') || TITULO_BASE_PADRAO;
  }
  const ultimoSomRef = useRef(0);
  const propsRef = useRef(p);
  propsRef.current = p;

  useEffect(() => {
    document.title = tituloComContador(baseRef.current, p.naoLidas);
  }, [p.naoLidas]);

  useEffect(() => () => {
    document.title = baseRef.current;
  }, []);

  const avisar = useCallback((m: ChatMensagem, conversa: ChatConversa | undefined, conversaAberta: boolean) => {
    const { euId, somAtivo, status, aoAbrir } = propsRef.current;
    const aviso = decidirAviso({
      mensagem: m, euId, conversa, conversaAberta, somAtivo, status,
      abaVisivel: document.visibilityState === 'visible',
    });
    if (aviso.som && Date.now() - ultimoSomRef.current > INTERVALO_SOM_MS) {
      ultimoSomRef.current = Date.now();
      tocarSom();
    }
    if (aviso.notificacao && notificacaoDisponivel() && window.Notification.permission === 'granted') {
      const { titulo, corpo } = textoDaNotificacao(m, conversa, euId);
      try {
        const n = new window.Notification(titulo, { body: corpo, tag: `chat-${m.conversaId}`, silent: !aviso.som, icon: '/icon-192.png' });
        n.onclick = () => {
          window.focus();
          aoAbrir?.(m.conversaId, m.id);
          n.close();
        };
      } catch {
        /* Android Chrome só notifica pelo service worker: fica o contador e o som */
      }
    }
  }, []);

  const pedirPermissao = useCallback(async () => {
    if (!notificacaoDisponivel()) return;
    const r = await window.Notification.requestPermission();
    setPermissao(r);
  }, []);

  return { avisar, permissao, pedirPermissao };
}
