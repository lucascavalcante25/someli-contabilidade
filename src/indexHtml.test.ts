import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const html = readFileSync(resolve(__dirname, '../index.html'), 'utf-8');

describe('index.html no iPhone', () => {
  // iOS 26.1+ desenha um degradê com desfoque sobre a barra de status "black-translucent"
  // no app instalado; com "default" a barra fica sólida na cor do theme-color.
  it('não usa a barra de status translúcida', () => {
    expect(html).not.toContain('black-translucent');
    expect(html).toMatch(/apple-mobile-web-app-status-bar-style" content="default"/);
  });

  it('pinta a barra de status com o roxo do cabeçalho', () => {
    expect(html).toMatch(/name="theme-color" content="#4e0a5f"/);
  });
});
