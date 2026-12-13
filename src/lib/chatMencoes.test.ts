import { describe, expect, it } from 'vitest';
import { aplicarMencao, mencaoAberta, mencoesNoTexto, partesComMencoes, sugerirPessoas } from './chatMencoes';
import type { ChatParticipante } from './chatEstado';

const p = (usuarioId: number, nome: string, inativo = false): ChatParticipante => ({ usuarioId, nome, temFoto: false, inativo, papel: 'MEMBRO' });
const grupo = [p(1, 'Ana Lima'), p(2, 'Bruno Souza'), p(3, 'Beatriz Ramos'), p(4, 'Carlos Antigo', true)];

describe('menções com @', () => {
  it('acha o @ antes do cursor, no início ou depois de espaço (e-mail não conta)', () => {
    expect(mencaoAberta('oi @Bru', 7)).toEqual({ inicio: 3, termo: 'Bru' });
    expect(mencaoAberta('@', 1)).toEqual({ inicio: 0, termo: '' });
    expect(mencaoAberta('mande para ana@someli', 21)).toBeNull();
    expect(mencaoAberta('@Bru feito', 10)).toBeNull();
  });

  it('sugere participantes ativos pelo nome, sem acento e sem a própria pessoa', () => {
    expect(sugerirPessoas(grupo, 'b', 1).map((x) => x.usuarioId)).toEqual([2, 3]);
    expect(sugerirPessoas(grupo, 'ramos', 1).map((x) => x.usuarioId)).toEqual([3]);
    expect(sugerirPessoas(grupo, 'ana', 1)).toEqual([]);
    expect(sugerirPessoas(grupo, 'carlos', 1)).toEqual([]);
    expect(sugerirPessoas([p(5, 'Débora')], 'debo', 1).map((x) => x.usuarioId)).toEqual([5]);
  });

  it('aplica o nome e põe o cursor depois do espaço', () => {
    expect(aplicarMencao('oi @Bru', { inicio: 3, termo: 'Bru' }, 'Bruno Souza')).toEqual({ texto: 'oi @Bruno Souza ', cursor: 16 });
  });

  it('só manda as menções cujo nome continua no texto', () => {
    expect(mencoesNoTexto('@Bruno Souza veja', [grupo[1], grupo[2]])).toEqual([2]);
  });

  it('destaca os nomes mencionados no texto', () => {
    expect(partesComMencoes('oi @Bruno Souza, veja', ['Bruno Souza'])).toEqual([
      { tipo: 'texto', valor: 'oi ' },
      { tipo: 'mencao', valor: '@Bruno Souza' },
      { tipo: 'texto', valor: ', veja' },
    ]);
    expect(partesComMencoes('sem nada', [])).toEqual([{ tipo: 'texto', valor: 'sem nada' }]);
  });
});
