import { describe, expect, it } from 'vitest';
import { aplicarCitacao, citacaoAberta, clienteAindaCitado, sugerirClientes } from './chatClientes';

const lista = [
  { id: 1, razaoSocial: 'PADARIA PAO BOM LTDA', nomeFantasia: 'Pão Bom', cnpj: '12345678000190' },
  { id: 2, razaoSocial: 'Auto Peças Silva', nomeFantasia: '', cnpj: '98765432000110' },
  { id: 3, razaoSocial: 'Padaria Central', nomeFantasia: null, cnpj: '11111111000111' },
];

describe('chatClientes', () => {
  it('reconhece o # que está sendo digitado antes do cursor', () => {
    expect(citacaoAberta('falar com #pad', 14)).toEqual({ inicio: 10, termo: 'pad' });
    expect(citacaoAberta('#', 1)).toEqual({ inicio: 0, termo: '' });
    expect(citacaoAberta('nota #1 paga', 12)).toBeNull();
    expect(citacaoAberta('email#teste', 11)).toBeNull();
  });

  it('sugere pelo nome fantasia, razão social ou CNPJ, sem acento', () => {
    expect(sugerirClientes(lista, 'pao').map((c) => c.id)).toEqual([1]);
    expect(sugerirClientes(lista, 'padaria').map((c) => c.id)).toEqual([1, 3]);
    expect(sugerirClientes(lista, '98765').map((c) => c.id)).toEqual([2]);
    expect(sugerirClientes(lista, '').length).toBe(3);
  });

  it('troca o #termo pelo nome do cliente e põe o cursor depois', () => {
    const r = aplicarCitacao('falar com #pad hoje', { inicio: 10, termo: 'pad' }, 'Pão Bom');
    expect(r.texto).toBe('falar com #Pão Bom hoje');
    expect(r.cursor).toBe('falar com #Pão Bom '.length);
  });

  it('se a pessoa apagar o nome do texto, a mensagem sai sem o cliente', () => {
    expect(clienteAindaCitado('ver #Pão Bom amanhã', 'Pão Bom')).toBe(true);
    expect(clienteAindaCitado('ver amanhã', 'Pão Bom')).toBe(false);
  });
});
