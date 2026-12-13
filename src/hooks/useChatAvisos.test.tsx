import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';
import { useChatAvisos } from './useChatAvisos';
import type { ChatConversa, ChatMensagem } from '@/lib/chatEstado';

const conversa: ChatConversa = {
  id: 10, tipo: 'GRUPO', nome: 'Fiscal', setor: null, temFoto: false, participantes: [], ultimaMensagem: null,
  naoLidas: 0, primeiraNaoLidaId: null, silenciadoAte: null, ultimaMensagemEm: null, fixada: false, arquivada: false,
  mensagemFixada: null,
};
const msg: ChatMensagem = {
  id: 7, conversaId: 10, remetenteId: 2, remetenteNome: 'Bruno', remetenteInativo: false, tipo: 'TEXTO', texto: 'Guia pronta',
  enviadaEm: '2026-12-12T15:00:00Z', editadaEm: null, apagada: false, idEnvio: null, status: null, respostaA: null,
  encaminhada: false, reacoes: [], anexo: null, cliente: null, mencoes: [],
};

class NotificacaoFalsa {
  static permission: NotificationPermission = 'granted';
  static criadas: { titulo: string; op: NotificationOptions }[] = [];
  static requestPermission = vi.fn(async () => 'granted' as NotificationPermission);
  onclick: (() => void) | null = null;
  constructor(titulo: string, op: NotificationOptions) {
    NotificacaoFalsa.criadas.push({ titulo, op });
  }
  close() {}
}

describe('useChatAvisos', () => {
  beforeEach(() => {
    document.title = 'SOMELI Contabilidade';
    NotificacaoFalsa.criadas = [];
    vi.stubGlobal('Notification', NotificacaoFalsa);
  });
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('mostra o total de não lidas no título da aba e volta ao sair', () => {
    const { rerender, unmount } = renderHook((n: number) => useChatAvisos({ naoLidas: n, euId: 1, somAtivo: true, status: 'DISPONIVEL' }), { initialProps: 2 });
    expect(document.title).toBe('(2) SOMELI Contabilidade');
    rerender(0);
    expect(document.title).toBe('SOMELI Contabilidade');
    rerender(5);
    unmount();
    expect(document.title).toBe('SOMELI Contabilidade');
  });

  it('com a aba escondida cria a notificação, e o clique abre a conversa', () => {
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    const aoAbrir = vi.fn();
    const { result } = renderHook(() => useChatAvisos({ naoLidas: 0, euId: 1, somAtivo: false, status: 'DISPONIVEL', aoAbrir }));
    act(() => result.current.avisar(msg, conversa, false));
    expect(NotificacaoFalsa.criadas).toHaveLength(1);
    expect(NotificacaoFalsa.criadas[0].titulo).toBe('Bruno em Fiscal');
    expect(NotificacaoFalsa.criadas[0].op).toMatchObject({ body: 'Guia pronta', tag: 'chat-10', silent: true });
  });

  it('sem permissão do navegador não cria notificação nem quebra', () => {
    NotificacaoFalsa.permission = 'denied';
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    const { result } = renderHook(() => useChatAvisos({ naoLidas: 0, euId: 1, somAtivo: true, status: 'DISPONIVEL' }));
    act(() => result.current.avisar(msg, conversa, false));
    expect(NotificacaoFalsa.criadas).toHaveLength(0);
    expect(result.current.permissao).toBe('denied');
    NotificacaoFalsa.permission = 'granted';
  });

  it('navegador sem Notification: permissão "indisponivel"', () => {
    vi.stubGlobal('Notification', undefined);
    const { result } = renderHook(() => useChatAvisos({ naoLidas: 0, euId: 1, somAtivo: true, status: 'DISPONIVEL' }));
    expect(result.current.permissao).toBe('indisponivel');
  });
});
