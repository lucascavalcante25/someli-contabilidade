/**
 * Recorte quadrado da foto de perfil. A imagem cobre uma moldura de `moldura` px; `zoom` >= 1 aproxima e
 * (dx, dy) é o arraste em px de tela. Devolve o quadrado correspondente em px da imagem original.
 */
export function calcularRecorte(largura: number, altura: number, moldura: number, zoom: number, dx: number, dy: number) {
  const escala = (moldura / Math.min(largura, altura)) * zoom;
  const lado = moldura / escala;
  const { dx: x, dy: y } = limitarDeslocamento(largura, altura, moldura, zoom, dx, dy);
  const cx = largura / 2 - x / escala;
  const cy = altura / 2 - y / escala;
  return { sx: Math.round(cx - lado / 2), sy: Math.round(cy - lado / 2), lado: Math.round(lado) };
}

/** Mantém a moldura sempre dentro da imagem. */
export function limitarDeslocamento(largura: number, altura: number, moldura: number, zoom: number, dx: number, dy: number) {
  const escala = (moldura / Math.min(largura, altura)) * zoom;
  const maxX = Math.max(0, (largura * escala - moldura) / 2);
  const maxY = Math.max(0, (altura * escala - moldura) / 2);
  const limitar = (v: number, m: number) => Math.min(m, Math.max(-m, v)) + 0;
  return { dx: limitar(dx, maxX), dy: limitar(dy, maxY) };
}
