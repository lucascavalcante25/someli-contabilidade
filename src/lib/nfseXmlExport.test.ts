import { beforeEach, describe, expect, it, vi } from 'vitest';

const { apiFetchMock } = vi.hoisted(() => ({ apiFetchMock: vi.fn() }));
vi.mock('@/lib/http', () => ({ apiFetch: apiFetchMock }));

import { ErroNfse } from './nfseAdn';
import { baixarXmlsNfse, competenciaAnterior, competenciaValida } from './nfseXmlExport';

describe('competenciaAnterior', () => {
  it('mês anterior ao de hoje', () => {
    expect(competenciaAnterior(new Date(2026, 11, 8))).toBe('2026-11');
  });
  it('janeiro volta para dezembro do ano anterior', () => {
    expect(competenciaAnterior(new Date(2027, 0, 15))).toBe('2026-12');
  });
});

describe('competenciaValida', () => {
  it('aceita AAAA-MM com mês de 01 a 12', () => {
    expect(competenciaValida('2026-11')).toBe(true);
    expect(competenciaValida('2026-13')).toBe(false);
    expect(competenciaValida('')).toBe(false);
  });
});

describe('baixarXmlsNfse', () => {
  const salvar = vi.fn();

  beforeEach(() => {
    apiFetchMock.mockReset();
    salvar.mockReset();
  });

  it('cliente: chama a rota do cliente e salva o ZIP', async () => {
    apiFetchMock.mockResolvedValue(new Response('PK', { status: 200 }));
    const r = await baixarXmlsNfse({ clienteId: '7', competencia: '2026-11' }, salvar);
    expect(r).toBe('baixado');
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/clientes\/7\/nfse-xml\/zip\?competencia=2026-11$/);
    // O Blob do Response do Node não é o Blob global do jsdom: confere nome e conteúdo, não a classe.
    expect(salvar).toHaveBeenCalledWith(expect.anything(), 'nfse-cliente-7-2026-11.zip');
    expect(await (salvar.mock.calls[0][0] as Blob).text()).toBe('PK');
  });

  it('todos os clientes: rota geral', async () => {
    apiFetchMock.mockResolvedValue(new Response('PK', { status: 200 }));
    await baixarXmlsNfse({ competencia: '2026-11' }, salvar);
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/nfse-xml\/zip\?competencia=2026-11$/);
    expect(apiFetchMock.mock.calls[0][0]).not.toMatch(/clientes/);
    // O Blob do Response do Node não é o Blob global do jsdom: confere nome e conteúdo, não a classe.
    expect(salvar).toHaveBeenCalledWith(expect.anything(), 'nfse-2026-11-clientes.zip');
    expect(await (salvar.mock.calls[0][0] as Blob).text()).toBe('PK');
  });

  it('204: nada para baixar', async () => {
    apiFetchMock.mockResolvedValue(new Response(null, { status: 204 }));
    expect(await baixarXmlsNfse({ competencia: '2026-11' }, salvar)).toBe('vazio');
    expect(salvar).not.toHaveBeenCalled();
  });

  it('erro do servidor traz a mensagem', async () => {
    apiFetchMock.mockResolvedValue(
      new Response(JSON.stringify({ message: 'Sem alçada sobre este cliente' }), { status: 403 }),
    );
    await expect(baixarXmlsNfse({ clienteId: '7', competencia: '2026-11' }, salvar)).rejects.toMatchObject({
      tipo: 'servidor',
      message: 'Sem alçada sobre este cliente',
    });
  });

  it('falha de rede vira erro de rede', async () => {
    apiFetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    const p = baixarXmlsNfse({ competencia: '2026-11' }, salvar);
    await expect(p).rejects.toBeInstanceOf(ErroNfse);
    await expect(p).rejects.toMatchObject({ tipo: 'rede' });
  });

  it('competência inválida não chama o servidor', async () => {
    await expect(baixarXmlsNfse({ competencia: '2026-1' }, salvar)).rejects.toBeInstanceOf(ErroNfse);
    expect(apiFetchMock).not.toHaveBeenCalled();
  });
});
