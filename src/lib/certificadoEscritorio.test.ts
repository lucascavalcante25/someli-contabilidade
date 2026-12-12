import { beforeEach, describe, expect, it, vi } from 'vitest';

const { apiFetchMock } = vi.hoisted(() => ({ apiFetchMock: vi.fn() }));
vi.mock('@/lib/http', () => ({ apiFetch: apiFetchMock }));

import { carregarCertificadoEscritorio, enviarCertificadoEscritorio, removerCertificadoEscritorio } from './certificadoEscritorio';
import { ErroNfse } from './nfseAdn';

const resposta = { habilitado: true, certificado: null, clientesPorProcuracao: 3 };

describe('certificado do escritório', () => {
  beforeEach(() => {
    apiFetchMock.mockReset();
  });

  it('carrega a situação', async () => {
    apiFetchMock.mockResolvedValue(new Response(JSON.stringify(resposta), { status: 200 }));
    const r = await carregarCertificadoEscritorio();
    expect((apiFetchMock.mock.calls[0] as [string])[0]).toMatch(/\/configuracoes\/certificado-escritorio$/);
    expect(r.clientesPorProcuracao).toBe(3);
  });

  it('envia como multipart com arquivo e senha', async () => {
    apiFetchMock.mockResolvedValue(new Response(JSON.stringify(resposta), { status: 200 }));
    await enviarCertificadoEscritorio(new File([new Uint8Array(10)], 'paty.pfx'), 'segredo');
    const [, init] = apiFetchMock.mock.calls[0] as [string, RequestInit];
    expect(init.method).toBe('POST');
    expect((init.body as FormData).get('senha')).toBe('segredo');
  });

  it('remove com DELETE', async () => {
    apiFetchMock.mockResolvedValue(new Response(JSON.stringify(resposta), { status: 200 }));
    await removerCertificadoEscritorio();
    expect((apiFetchMock.mock.calls[0] as [string, RequestInit])[1].method).toBe('DELETE');
  });

  it('sem permissão traz a mensagem do servidor', async () => {
    apiFetchMock.mockResolvedValue(new Response(JSON.stringify({ message: 'Sem permissão' }), { status: 403 }));
    const erro = await carregarCertificadoEscritorio().catch((e: unknown) => e);
    expect(erro).toBeInstanceOf(ErroNfse);
    expect((erro as ErroNfse).message).toBe('Sem permissão');
  });
});
