import { beforeEach, describe, expect, it, vi } from 'vitest';

const { apiFetchMock } = vi.hoisted(() => ({ apiFetchMock: vi.fn() }));
vi.mock('@/lib/http', () => ({ apiFetch: apiFetchMock }));

import { ErroNfse } from './nfseAdn';
import {
  anosDasCompetencias,
  carregarXmlNota,
  carregarPdfNota,
  contarPorPapel,
  formatarDocumento,
  resumoDoAno,
  type NfseNota,
} from './nfseNotas';

describe('formatarDocumento', () => {
  it('CNPJ e CPF com máscara; vazio vira traço', () => {
    expect(formatarDocumento('11222333000181')).toBe('11.222.333/0001-81');
    expect(formatarDocumento('12345678901')).toBe('123.456.789-01');
    expect(formatarDocumento(null)).toBe('—');
  });
});

describe('anosDasCompetencias', () => {
  it('anos distintos, mais recente primeiro, sempre com o ano atual', () => {
    const anos = anosDasCompetencias(
      [{ competencia: '2025-12' }, { competencia: '2026-01' }, { competencia: '2026-11' }],
      2027,
    );
    expect(anos).toEqual([2027, 2026, 2025]);
  });
});

describe('contarPorPapel', () => {
  it('conta cada papel', () => {
    const nota = (papel: NfseNota['papel']) => ({ papel }) as NfseNota;
    expect(contarPorPapel([nota('PRESTADA'), nota('PRESTADA'), nota('TOMADA'), nota('CANCELADA')])).toEqual({
      TODAS: 4,
      PRESTADA: 2,
      TOMADA: 1,
      CANCELADA: 1,
      OUTRA: 0,
    });
  });
});

describe('resumoDoAno', () => {
  it('12 meses do ano, com zeros onde não há notas', () => {
    const r = resumoDoAno(
      [
        { competencia: '2026-11', prestadas: 55, tomadas: 4, canceladas: 1, outras: 0, valorPrestadas: 100, valorTomadas: 9 },
        { competencia: '2025-11', prestadas: 1, tomadas: 0, canceladas: 0, outras: 0, valorPrestadas: 5, valorTomadas: 0 },
      ],
      2026,
    );
    expect(r.meses).toHaveLength(12);
    expect(r.meses[10]).toMatchObject({ competencia: '2026-11', prestadas: 55, tomadas: 4, canceladas: 1 });
    expect(r.meses[0]).toMatchObject({ competencia: '2026-01', prestadas: 0, valorPrestadas: 0 });
    expect(r.total).toMatchObject({ prestadas: 55, tomadas: 4, canceladas: 1, valorPrestadas: 100, valorTomadas: 9 });
  });
});

describe('carregarPdfNota', () => {
  beforeEach(() => {
    apiFetchMock.mockReset();
  });

  it('busca o PDF oficial para ver, sem registrar download', async () => {
    apiFetchMock.mockResolvedValue(
      new Response('%PDF-1.7', { status: 200, headers: { 'Content-Type': 'application/pdf', 'X-Danfse-Origem': 'SISTEMA' } }),
    );
    const { blob, geradoPeloSistema } = await carregarPdfNota('7', 3);
    expect(await blob.text()).toBe('%PDF-1.7');
    expect(geradoPeloSistema).toBe(true);
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/clientes\/7\/nfse\/notas\/3\/pdf$/);
  });

  it('Portal fora do ar: mensagem do servidor', async () => {
    apiFetchMock.mockResolvedValue(
      new Response(JSON.stringify({ message: 'Portal Nacional indisponível' }), { status: 502 }),
    );
    await expect(carregarPdfNota('7', 3)).rejects.toEqual(new ErroNfse('Portal Nacional indisponível', 'servidor'));
  });
});

describe('carregarXmlNota', () => {
  beforeEach(() => {
    apiFetchMock.mockReset();
  });

  it('busca o XML para visualizar, sem registrar download', async () => {
    apiFetchMock.mockResolvedValue(new Response('<NFSe/>', { status: 200 }));
    expect(await carregarXmlNota('7', 3)).toBe('<NFSe/>');
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/clientes\/7\/nfse\/notas\/3\/xml$/);
  });

  it('falha de rede vira erro de rede', async () => {
    apiFetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    await expect(carregarXmlNota('7', 3)).rejects.toMatchObject({ tipo: 'rede' });
  });

  it('erro do servidor traz a mensagem', async () => {
    apiFetchMock.mockResolvedValue(
      new Response(JSON.stringify({ message: 'O XML desta nota não está guardado' }), { status: 404 }),
    );
    await expect(carregarXmlNota('7', 3)).rejects.toEqual(new ErroNfse('O XML desta nota não está guardado', 'servidor'));
  });
});
