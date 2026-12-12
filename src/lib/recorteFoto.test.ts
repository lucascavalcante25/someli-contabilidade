import { describe, expect, it } from 'vitest';
import { calcularRecorte, limitarDeslocamento } from './recorteFoto';

describe('recorte quadrado da foto', () => {
  it('sem zoom nem arraste pega o quadrado central do lado menor', () => {
    expect(calcularRecorte(800, 400, 200, 1, 0, 0)).toEqual({ sx: 200, sy: 0, lado: 400 });
  });

  it('zoom 2 pega metade do lado, ainda no centro', () => {
    expect(calcularRecorte(800, 400, 200, 2, 0, 0)).toEqual({ sx: 300, sy: 100, lado: 200 });
  });

  it('arrastar para a direita mostra a parte da esquerda', () => {
    // escala de tela = 200/400 = 0,5; arrastar 50px = 100px da imagem
    expect(calcularRecorte(800, 400, 200, 1, 50, 0).sx).toBe(100);
  });

  it('não deixa arrastar para fora da imagem', () => {
    expect(limitarDeslocamento(800, 400, 200, 1, 9999, 9999)).toEqual({ dx: 100, dy: 0 });
    expect(limitarDeslocamento(800, 400, 200, 1, -9999, 0)).toEqual({ dx: -100, dy: 0 });
  });
});
