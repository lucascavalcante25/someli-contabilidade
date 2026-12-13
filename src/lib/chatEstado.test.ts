import { describe, expect, it } from 'vitest';
import { chatReducer, estadoInicial, previaMensagem, souDono, totalNaoLidas, type ChatMensagem, type ChatConversa } from './chatEstado';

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
  fixada: false,
  arquivada: false,
  mensagemFixada: null,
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
  respostaA: null,
  encaminhada: false,
  reacoes: [],
  anexo: null,
  cliente: null,
  mencoes: [],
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

describe('fase 2: mensagens ricas e grupos', () => {
  const comMensagens = () => {
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(10)] });
    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(1), msg(2, { remetenteId: 1, status: 'LIDA' })], modo: 'recentes', temMais: false });
    return s;
  };

  it('mensagem atualizada (edição, reação) troca o conteúdo e mantém o status que já se conhecia', () => {
    let s = comMensagens();
    s = chatReducer(s, {
      tipo: 'MENSAGEM_ATUALIZADA',
      mensagem: msg(2, { remetenteId: 1, texto: 'editada', editadaEm: '2026-12-11T12:01:00Z', status: null, reacoes: [{ emoji: '👍', usuarioIds: [2] }] }),
    });
    const m = s.mensagens[10].find((x) => x.id === 2)!;
    expect(m.texto).toBe('editada');
    expect(m.status).toBe('LIDA');
    expect(m.reacoes).toEqual([{ emoji: '👍', usuarioIds: [2] }]);
  });

  it('mensagem apagada que era a última muda a prévia da lista', () => {
    let s = comMensagens();
    s = chatReducer(s, { tipo: 'MENSAGEM_NOVA', mensagem: msg(3), euId: 1, aberta: true });
    s = chatReducer(s, { tipo: 'MENSAGEM_ATUALIZADA', mensagem: msg(3, { texto: null, apagada: true }) });
    expect(s.conversas[10].ultimaMensagem?.apagada).toBe(true);
  });

  it('conversa removida (saiu ou foi removido do grupo) some da lista', () => {
    let s = comMensagens();
    s = chatReducer(s, { tipo: 'CONVERSA_REMOVIDA', conversaId: 10 });
    expect(s.conversas[10]).toBeUndefined();
    expect(s.ordem).toEqual([]);
    expect(s.mensagens[10]).toBeUndefined();
  });

  it('ao saltar para uma mensagem antiga, mensagens novas não entram no meio do buraco', () => {
    let s = comMensagens();
    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(100), msg(101)], modo: 'contexto', temMais: true, temMaisNovas: true });
    expect(s.mensagens[10].map((m) => m.id)).toEqual([100, 101]);
    expect(s.temMaisNovas[10]).toBe(true);

    s = chatReducer(s, { tipo: 'MENSAGEM_NOVA', mensagem: msg(900), euId: 1, aberta: true });
    expect(s.mensagens[10].map((m) => m.id)).toEqual([100, 101]);
    expect(s.conversas[10].ultimaMensagem?.id).toBe(900);

    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(102)], modo: 'novas', temMais: false });
    expect(s.mensagens[10].map((m) => m.id)).toEqual([100, 101, 102]);
    expect(s.temMaisNovas[10]).toBe(false);
  });

  it('voltar às recentes depois de um salto troca a lista inteira', () => {
    let s = comMensagens();
    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(100)], modo: 'contexto', temMais: true, temMaisNovas: true });
    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 10, mensagens: [msg(899), msg(900)], modo: 'recentes', temMais: true });
    expect(s.mensagens[10].map((m) => m.id)).toEqual([899, 900]);
    expect(s.temMaisNovas[10]).toBe(false);
  });

  it('prévia da lista: aviso do sistema, encaminhada e quem enviou', () => {
    expect(previaMensagem(msg(1, { tipo: 'SISTEMA', texto: 'Ana criou o grupo' }), 1, false)).toBe('Ana criou o grupo');
    expect(previaMensagem(msg(1, { remetenteId: 1, texto: 'oi' }), 1, false)).toBe('Você: oi');
    expect(previaMensagem(msg(1, { texto: 'oi' }), 1, true)).toBe('Bruno: oi');
    expect(previaMensagem(msg(1, { texto: 'oi' }), 1, false)).toBe('oi');
    expect(previaMensagem(msg(1, { texto: null, apagada: true }), 1, false)).toBe('Mensagem apagada');
  });

  it('prévia de anexo: rótulo do tipo e a legenda quando houver', () => {
    const anexo = { id: 5, nome: 'a.webm', tipo: 'audio/webm', categoria: 'AUDIO' as const, tamanho: 10, largura: null, altura: null, duracaoSegundos: 12, temMiniatura: false };
    expect(previaMensagem(msg(1, { tipo: 'ANEXO', texto: null, anexo }), 1, false)).toBe('🎤 Áudio (0:12)');
    expect(previaMensagem(msg(1, { tipo: 'ANEXO', texto: 'segue', anexo: { ...anexo, categoria: 'IMAGEM' } }), 1, true))
      .toBe('Bruno: 📷 segue');
    expect(previaMensagem(msg(1, { tipo: 'ANEXO', texto: null, anexo: null, remetenteId: 1 }), 1, false))
      .toBe('Você: 📎 Arquivo não disponível');
  });

  it('dono do grupo', () => {
    const g = conversa(20, { tipo: 'GRUPO', participantes: [
      { usuarioId: 1, nome: 'Ana', temFoto: false, inativo: false, papel: 'DONO' },
      { usuarioId: 2, nome: 'Bruno', temFoto: false, inativo: false, papel: 'MEMBRO' },
    ] });
    expect(souDono(g, 1)).toBe(true);
    expect(souDono(g, 2)).toBe(false);
    expect(souDono({ ...g, setor: 'FISCAL' }, 1)).toBe(false);
  });
});

describe('fase 5: fixar, arquivar e silenciar', () => {
  it('conversa fixada fica no topo mesmo sem mensagem recente', () => {
    let s = chatReducer(estadoInicial, {
      tipo: 'CONVERSAS',
      conversas: [conversa(1, { ultimaMensagemEm: '2026-12-12T10:00:00Z' }), conversa(2, { ultimaMensagemEm: '2026-12-01T10:00:00Z' })],
    });
    expect(s.ordem).toEqual([1, 2]);
    s = chatReducer(s, { tipo: 'PREFERENCIAS', preferencias: { conversaId: 2, silenciadoAte: null, fixada: true, arquivada: false } });
    expect(s.ordem).toEqual([2, 1]);
    expect(s.conversas[2].fixada).toBe(true);
  });

  it('aviso do grupo (sem as minhas preferências) não desfaz silenciar, fixar ou arquivar', () => {
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(1)] });
    s = chatReducer(s, { tipo: 'PREFERENCIAS', preferencias: { conversaId: 1, silenciadoAte: '2099-01-01T00:00:00Z', fixada: true, arquivada: true } });
    s = chatReducer(s, { tipo: 'CONVERSA', conversa: conversa(1, { nome: 'Novo nome' }) });
    expect(s.conversas[1]).toMatchObject({ nome: 'Novo nome', silenciadoAte: '2099-01-01T00:00:00Z', fixada: true, arquivada: true });
  });

  it('mensagem fixada apagada sai do topo; editada muda o texto do topo', () => {
    const fixada = { id: 7, remetenteId: 2, remetenteNome: 'Bruno', texto: 'antes', apagada: false };
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(1, { mensagemFixada: fixada })] });
    s = chatReducer(s, { tipo: 'MENSAGEM_ATUALIZADA', mensagem: msg(7, { conversaId: 1, texto: 'depois', editadaEm: '2026-12-12T15:00:00Z' }) });
    expect(s.conversas[1].mensagemFixada?.texto).toBe('depois');
    s = chatReducer(s, { tipo: 'MENSAGEM_ATUALIZADA', mensagem: msg(7, { conversaId: 1, texto: null, apagada: true }) });
    expect(s.conversas[1].mensagemFixada).toBeNull();
  });

  it('limpar esvazia as mensagens e o resumo; apagar tira a conversa da lista', () => {
    let s = chatReducer(estadoInicial, { tipo: 'CONVERSAS', conversas: [conversa(1, { naoLidas: 2, primeiraNaoLidaId: 7 }), conversa(2)] });
    s = chatReducer(s, { tipo: 'MENSAGENS', conversaId: 1, mensagens: [msg(7, { conversaId: 1 })], modo: 'recentes', temMais: true });
    s = chatReducer(s, { tipo: 'CONVERSA_LIMPA', conversaId: 1, apagada: false });
    expect(s.mensagens[1]).toEqual([]);
    expect(s.temMais[1]).toBe(false);
    expect(s.conversas[1]).toMatchObject({ ultimaMensagem: null, naoLidas: 0, primeiraNaoLidaId: null, mensagemFixada: null });
    s = chatReducer(s, { tipo: 'CONVERSA_LIMPA', conversaId: 2, apagada: true });
    expect(s.conversas[2]).toBeUndefined();
    expect(s.ordem).toEqual([1]);
  });
});
