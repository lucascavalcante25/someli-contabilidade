import { describe, expect, it } from 'vitest';
import {
  agruparPorData,
  classificarErroChat,
  corDoUsuario,
  iniciais,
  partesComLinks,
  podeEditar,
  rotuloData,
  textoPresenca,
  urlDoSocket,
} from './chat';
import { CATEGORIAS_EMOJI, REACOES_RAPIDAS } from './chatEmojis';

// 11/12/2026 15:30 no horário de Brasília
const AGORA = new Date('2026-12-11T18:30:00Z');

describe('rotuloData', () => {
  it('mostra Hoje, Ontem ou dd/mm', () => {
    expect(rotuloData('2026-12-11T12:00:00Z', AGORA)).toBe('Hoje');
    expect(rotuloData('2026-12-10T12:00:00Z', AGORA)).toBe('Ontem');
    expect(rotuloData('2026-12-02T12:00:00Z', AGORA)).toBe('02/12');
  });

  it('de outro ano mostra o ano', () => {
    expect(rotuloData('2025-12-02T12:00:00Z', AGORA)).toBe('02/12/2025');
  });
});

describe('textoPresenca', () => {
  it('online agora quando conectado', () => {
    expect(textoPresenca({ usuarioId: 1, status: 'DISPONIVEL', online: true, frase: null, vistoPorUltimo: null }, AGORA))
      .toBe('Online agora');
    expect(textoPresenca({ usuarioId: 1, status: 'OCUPADO', online: true, frase: null, vistoPorUltimo: null }, AGORA))
      .toBe('Ocupado');
  });

  it('visto por último hoje, ontem ou em uma data', () => {
    const base = { usuarioId: 1, status: 'OFFLINE' as const, online: false, frase: null };
    expect(textoPresenca({ ...base, vistoPorUltimo: '2026-12-11T13:05:00Z' }, AGORA)).toBe('Visto por último hoje às 10:05');
    expect(textoPresenca({ ...base, vistoPorUltimo: '2026-12-10T13:05:00Z' }, AGORA)).toBe('Visto por último ontem às 10:05');
    expect(textoPresenca({ ...base, vistoPorUltimo: '2026-12-01T13:05:00Z' }, AGORA)).toBe('Visto por último em 01/12 às 10:05');
  });

  it('sem visto (escondido) mostra só offline', () => {
    expect(textoPresenca({ usuarioId: 1, status: 'OFFLINE', online: false, frase: null, vistoPorUltimo: null }, AGORA))
      .toBe('Offline');
  });
});

describe('avatar sem foto', () => {
  it('iniciais com no máximo duas letras', () => {
    expect(iniciais('Ana Paula Souza')).toBe('AS');
    expect(iniciais('bruno')).toBe('B');
    expect(iniciais('')).toBe('?');
  });

  it('cor fixa por usuário', () => {
    expect(corDoUsuario(7)).toBe(corDoUsuario(7));
    expect(corDoUsuario(1)).not.toBe(corDoUsuario(2));
  });
});

describe('partesComLinks', () => {
  it('separa links http(s) e www do texto', () => {
    expect(partesComLinks('veja https://gov.br/x e www.someli.com.br.')).toEqual([
      { tipo: 'texto', valor: 'veja ' },
      { tipo: 'link', valor: 'https://gov.br/x', href: 'https://gov.br/x' },
      { tipo: 'texto', valor: ' e ' },
      { tipo: 'link', valor: 'www.someli.com.br', href: 'https://www.someli.com.br' },
      { tipo: 'texto', valor: '.' },
    ]);
  });

  it('não transforma javascript: em link', () => {
    expect(partesComLinks('javascript:alert(1)')).toEqual([{ tipo: 'texto', valor: 'javascript:alert(1)' }]);
  });
});

describe('agruparPorData', () => {
  it('insere separador quando muda o dia', () => {
    const grupos = agruparPorData(
      [
        { id: 1, enviadaEm: '2026-12-10T12:00:00Z' },
        { id: 2, enviadaEm: '2026-12-10T13:00:00Z' },
        { id: 3, enviadaEm: '2026-12-11T12:00:00Z' },
      ],
      AGORA,
    );
    expect(grupos.map((g) => [g.rotulo, g.itens.map((i) => i.id)])).toEqual([
      ['Ontem', [1, 2]],
      ['Hoje', [3]],
    ]);
  });
});

describe('classificarErroChat', () => {
  it('separa erro de rede de erro de permissão', () => {
    expect(classificarErroChat(new TypeError('Failed to fetch')).tipo).toBe('rede');
    expect(classificarErroChat({ status: 403, mensagem: 'Você não participa desta conversa' })).toEqual({
      tipo: 'permissao',
      mensagem: 'Você não participa desta conversa',
    });
    expect(classificarErroChat({ status: 429, mensagem: 'Muitas mensagens' }).tipo).toBe('limite');
    expect(classificarErroChat({ status: 500, mensagem: '' }).tipo).toBe('servidor');
  });
});

describe('urlDoSocket', () => {
  it('troca http por ws e https por wss', () => {
    expect(urlDoSocket('http://localhost:8080')).toBe('ws://localhost:8080/ws');
    expect(urlDoSocket('https://someli-contabilidade.duckdns.org/')).toBe('wss://someli-contabilidade.duckdns.org/ws');
  });
});

describe('podeEditar', () => {
  const agora = new Date('2026-12-11T12:20:00Z');
  const m = { remetenteId: 1, tipo: 'TEXTO', apagada: false, id: 5, enviadaEm: '2026-12-11T12:10:00Z' };
  it('só a própria mensagem, de texto, até 15 minutos', () => {
    expect(podeEditar(m, 1, agora)).toBe(true);
    expect(podeEditar(m, 2, agora)).toBe(false);
    expect(podeEditar({ ...m, enviadaEm: '2026-12-11T12:04:00Z' }, 1, agora)).toBe(false);
    expect(podeEditar({ ...m, apagada: true }, 1, agora)).toBe(false);
    expect(podeEditar({ ...m, tipo: 'SISTEMA' }, 1, agora)).toBe(false);
    expect(podeEditar({ ...m, id: -3 }, 1, agora)).toBe(false);
  });
});

describe('EMOJIS', () => {
  it('categorias com emojis sem repetição e reações rápidas incluídas', () => {
    const todos = CATEGORIAS_EMOJI.flatMap((c) => c.emojis);
    expect(new Set(todos).size).toBe(todos.length);
    REACOES_RAPIDAS.forEach((e) => expect(todos).toContain(e));
  });
});
