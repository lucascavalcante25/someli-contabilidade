import { describe, expect, it } from 'vitest';
import { chatReducer, estadoInicial, totalNaoLidas, type ChatMensagem, type ChatConversa } from './chatEstado';

const conversa = (id: number, extra: Partial<ChatConversa> = {}): ChatConversa => ({
  id,
  tipo: 'DIRETA',
  nome: null,
  setor: null,
  temFoto: false,
  participantes: [
    { usuarioId: 1, nome: 'Ana', temFoto: false, inativo: false, papel: 'MEMBRO' },
    { usuarioId: 2, nome: 'Bruno', temFoto: false, inativo: false, papel: 'MEMBRO' },
  ],
  ultimaMensagem: null,
  naoLidas: 0,
  primeiraNaoLidaId: null,
  silenciadoAte: null,
  ultimaMensagemEm: null,
  ...extra,
});

const msg = (id: number, extra: Partial<ChatMensagem> = {}): ChatMensagem => ({
  id,
  conversaId: 10,
  remetenteId: 2,
  remetenteNome: 'Bruno',
  remetenteInativo: false,
  tipo: 'TEXTO',
  texto: `m${id}`,
  enviadaEm: `2026-12-11T12:00:0${id % 10}Z`,
  editadaEm: null,
  apagada: false,
  idEnvio: null,
  status: null,
  ...extra,
});

describe('chatReducer', () => {
  it('conversas ficam ordenadas pela última mensagem', () => {
    const s = chatReducer(estadoInicial, {
      tipo: 'CONVERSAS',
      conversas: [
        conversa(10, { ultimaMensagemEm: '2026-12-11T10:00:00Z' }),
        conversa(11, { ultimaMensagemEm: '2026-12-11T12:00:00Z' }),
      ],
    });
    expect(s.ordem).toEqual([11, 10]);
  });

  it('mensagem otimista vira a gravada quando o servidor confirma (sem duplicar)', () => {
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(10)] });
    s = chatReducer(s, {
      tipo: 'ENVIANDO',
      mensagem: msg(-1, { remetenteId: 1, idEnvio: 'abc', estadoLocal: 'enviando' }),
    });
    expect(s.mensagens[10]).toHaveLength(1);

    s = chatReducer(s, { tipo: 'MENSAGEM_NOVA', mensagem: msg(500, { remetenteId: 1, idEnvio: 'abc', status: 'ENVIADA' }), euId: 1, aberta: true });
    s = chatReducer(s, { tipo: 'MENSAGEM_NOVA', mensagem: msg(500, { remetenteId: 1, idEnvio: 'abc', status: 'ENVIADA' }), euId: 1, aberta: true });
    expect(s.mensagens[10]).toHaveLength(1);
    expect(s.mensagens[10][0].id).toBe(500);
    expect(s.mensagens[10][0].estadoLocal).toBeUndefined();
  });

  it('falha no envio marca a mensagem para tentar de novo', () => {
    let s = chatReducer(estadoInicial, { tipo: 'ENVIANDO', mensagem: msg(-1, { remetenteId: 1, idEnvio: 'abc', estadoLocal: 'enviando' }) });
    s = chatReducer(s, { tipo: 'FALHOU', conversaId: 10, idEnvio: 'abc' });
    expect(s.mensagens[10][0].estadoLocal).toBe('falhou');
  });

  it('mensagem de outra pessoa em conversa fechada soma não lidas e sobe a conversa', () => {
    let s = chatReducer(estadoInicial, {
      tipo: 'CONVERSAS',
      conversas: [conversa(10), conversa(11, { ultimaMensagemEm: '2026-12-11T12:00:00Z' })],
    });
    s = chatReducer(s, { tipo: 'MENSAGEM_NOVA', mensagem: msg(5, { enviadaEm: '2026-12-11T13:00:00Z' }), euId: 1, aberta: false });
    expect(s.conversas[10].naoLidas).toBe(1);
    expect(s.conversas[10].primeiraNaoLidaId).toBe(5);
    expect(s.ordem[0]).toBe(10);
    expect(totalNaoLidas(s)).toBe(1);
  });

  it('mensagem em conversa aberta não soma não lidas', () => {
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(10)] });
    s = chatReducer(s, { tipo: 'MENSAGEM_NOVA', mensagem: msg(5), euId: 1, aberta: true });
    expect(s.conversas[10].naoLidas).toBe(0);
  });

  it('recibos mudam os checks e nunca voltam atrás', () => {
    let s = chatReducer(estadoInicial, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(5, { remetenteId: 1, status: 'ENVIADA' })], modo: 'recentes', temMais: false });
    s = chatReducer(s, { tipo: 'RECIBOS', conversaId: 10, itens: [{ mensagemId: 5, status: 'LIDA' }] });
    expect(s.mensagens[10][0].status).toBe('LIDA');
    s = chatReducer(s, { tipo: 'RECIBOS', conversaId: 10, itens: [{ mensagemId: 5, status: 'ENTREGUE' }] });
    expect(s.mensagens[10][0].status).toBe('LIDA');
  });

  it('páginas antigas entram no começo e mantêm a ordem por id', () => {
    let s = chatReducer(estadoInicial, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(5), msg(6)], modo: 'recentes', temMais: true });
    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(3), msg(4)], modo: 'antigas', temMais: false });
    expect(s.mensagens[10].map((m) => m.id)).toEqual([3, 4, 5, 6]);
    expect(s.temMais[10]).toBe(false);
  });

  it('leitura zera o contador', () => {
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(10, { naoLidas: 3, primeiraNaoLidaId: 4 })] });
    s = chatReducer(s, { tipo: 'LEITURA', conversaId: 10 });
    expect(s.conversas[10].naoLidas).toBe(0);
    expect(s.conversas[10].primeiraNaoLidaId).toBeNull();
  });

  it('presença atualiza a pessoa', () => {
    const s = chatReducer(estadoInicial, {
      tipo: 'PRESENCA',
      presenca: { usuarioId: 2, status: 'AUSENTE', online: true, frase: 'Almoço', vistoPorUltimo: null },
    });
    expect(s.presencas[2].status).toBe('AUSENTE');
  });
});
