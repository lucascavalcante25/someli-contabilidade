import { describe, expect, it } from 'vitest';
import { decidirAviso, estaSilenciada, tituloComContador, textoDaNotificacao } from './chatAvisos';
import type { ChatConversa, ChatMensagem } from './chatEstado';

const AGORA = Date.parse('2026-12-12T15:00:00Z');

const conversa = (extra: Partial<ChatConversa> = {}): ChatConversa => ({
  id: 10, tipo: 'GRUPO', nome: 'Fiscal', setor: null, temFoto: false, participantes: [], ultimaMensagem: null,
  naoLidas: 0, primeiraNaoLidaId: null, silenciadoAte: null, ultimaMensagemEm: null, fixada: false, arquivada: false,
  mensagemFixada: null, ...extra,
});
const msg = (extra: Partial<ChatMensagem> = {}): ChatMensagem => ({
  id: 1, conversaId: 10, remetenteId: 2, remetenteNome: 'Bruno', remetenteInativo: false, tipo: 'TEXTO', texto: 'DCTFWeb enviada',
  enviadaEm: '2026-12-12T15:00:00Z', editadaEm: null, apagada: false, idEnvio: null, status: null, respostaA: null,
  encaminhada: false, reacoes: [], anexo: null, cliente: null, mencoes: [], ...extra,
});
const base = { euId: 1, conversa: conversa(), conversaAberta: false, abaVisivel: true, status: 'DISPONIVEL', somAtivo: true, agora: AGORA };

describe('avisos do chat', () => {
  it('mensagem de outra pessoa em conversa fechada: som, e notificação só com a aba escondida', () => {
    expect(decidirAviso({ ...base, mensagem: msg() })).toEqual({ som: true, notificacao: false });
    expect(decidirAviso({ ...base, abaVisivel: false, mensagem: msg() })).toEqual({ som: true, notificacao: true });
  });

  it('minha mensagem, aviso do sistema ou conversa aberta na tela não avisam', () => {
    const nada = { som: false, notificacao: false };
    expect(decidirAviso({ ...base, mensagem: msg({ remetenteId: 1 }) })).toEqual(nada);
    expect(decidirAviso({ ...base, mensagem: msg({ tipo: 'SISTEMA' }) })).toEqual(nada);
    expect(decidirAviso({ ...base, conversaAberta: true, mensagem: msg() })).toEqual(nada);
  });

  it('conversa aberta mas aba escondida ainda avisa', () => {
    expect(decidirAviso({ ...base, conversaAberta: true, abaVisivel: false, mensagem: msg() }).notificacao).toBe(true);
  });

  it('silenciada não avisa, a não ser que me mencionem', () => {
    const silenciada = conversa({ silenciadoAte: '2026-12-13T00:00:00Z' });
    expect(decidirAviso({ ...base, conversa: silenciada, abaVisivel: false, mensagem: msg() })).toEqual({ som: false, notificacao: false });
    expect(decidirAviso({ ...base, conversa: silenciada, abaVisivel: false, mensagem: msg({ mencoes: [1] }) }))
      .toEqual({ som: true, notificacao: true });
  });

  it('Ocupado ou som desligado: notifica sem som', () => {
    expect(decidirAviso({ ...base, status: 'OCUPADO', abaVisivel: false, mensagem: msg() })).toEqual({ som: false, notificacao: true });
    expect(decidirAviso({ ...base, somAtivo: false, abaVisivel: false, mensagem: msg() })).toEqual({ som: false, notificacao: true });
  });

  it('silêncio vencido não conta', () => {
    expect(estaSilenciada(conversa({ silenciadoAte: '2026-12-12T14:00:00Z' }), AGORA)).toBe(false);
    expect(estaSilenciada(conversa({ silenciadoAte: '2026-12-12T16:00:00Z' }), AGORA)).toBe(true);
  });

  it('título da aba com o total de não lidas', () => {
    expect(tituloComContador('SOMELI Contabilidade', 0)).toBe('SOMELI Contabilidade');
    expect(tituloComContador('SOMELI Contabilidade', 3)).toBe('(3) SOMELI Contabilidade');
    expect(tituloComContador('SOMELI Contabilidade', 120)).toBe('(99+) SOMELI Contabilidade');
  });

  it('texto da notificação: quem, onde e a prévia curta', () => {
    expect(textoDaNotificacao(msg(), conversa(), 1)).toEqual({ titulo: 'Bruno em Fiscal', corpo: 'DCTFWeb enviada' });
    expect(textoDaNotificacao(msg({ mencoes: [1] }), conversa(), 1).titulo).toBe('Bruno mencionou você em Fiscal');
    expect(textoDaNotificacao(msg(), conversa({ tipo: 'DIRETA' }), 1)).toEqual({ titulo: 'Bruno', corpo: 'DCTFWeb enviada' });
    expect(textoDaNotificacao(msg({ texto: 'x'.repeat(300) }), conversa(), 1).corpo.length).toBeLessThanOrEqual(120);
  });
});
