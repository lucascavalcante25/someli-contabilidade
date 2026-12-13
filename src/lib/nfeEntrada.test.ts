import { beforeEach, describe, expect, it, vi } from 'vitest';

const { apiFetchMock } = vi.hoisted(() => ({ apiFetchMock: vi.fn() }));
vi.mock('@/lib/http', () => ({ apiFetch: apiFetchMock }));

import {
  carregarNotasEntrada,
  carregarStatusEntrada,
  mesSeguinte,
  mesAnterior,
  rotuloMes,
  situacaoEntrada,
  totaisEntrada,
  type NfeEntrada,
  type NfeEntradaStatus,
} from './nfeEntrada';
import { ErroNfse } from './nfseAdn';

const status: NfeEntradaStatus = {
  agendamentoLigado: false,
  temCertificado: true,
  ativo: true,
  ultimaConsulta: null,
  proximaConsulta: null,
  ultimoStatus: null,
  ultimaMensagem: null,
};

const nota = (valor: number, situacao: NfeEntrada['situacao']): NfeEntrada => ({
  id: 1,
  chave: '3526',
  numero: '1',
  serie: '1',
  cnpjEmitente: '99999999000191',
  nomeEmitente: 'X',
  dataEmissao: '2026-12-10T09:15:00-03:00',
  valorTotal: valor,
  situacao,
});

describe('nfeEntrada', () => {
  beforeEach(() => apiFetchMock.mockReset());

  it('chama a rota do cliente e devolve o status', async () => {
    apiFetchMock.mockResolvedValue(new Response(JSON.stringify(status), { status: 200 }));
    await expect(carregarStatusEntrada('7')).resolves.toEqual(status);
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/clientes\/7\/nfe-entrada$/);
  });

  it('pede as notas da competência com o parâmetro codificado', async () => {
    apiFetchMock.mockResolvedValue(new Response('[]', { status: 200 }));
    await carregarNotasEntrada('7', '2026-12');
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/clientes\/7\/nfe-entrada\/notas\?competencia=2026-12$/);
  });

  it('separa erro de rede de erro do servidor', async () => {
    apiFetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));
    await expect(carregarStatusEntrada('7')).rejects.toMatchObject({ tipo: 'rede' });
    apiFetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ message: 'Sem alçada' }), { status: 403 }));
    const erro = await carregarStatusEntrada('7').catch((e: unknown) => e);
    expect(erro).toBeInstanceOf(ErroNfse);
    expect(erro).toMatchObject({ tipo: 'servidor', message: 'Sem alçada' });
  });

  it('situação: sem certificado, pausada, em dia, aguardando a SEFAZ e erro', () => {
    expect(situacaoEntrada({ ...status, temCertificado: false }).rotulo).toBe('Sem certificado');
    expect(situacaoEntrada({ ...status, ativo: false }).rotulo).toBe('Busca pausada');
    expect(situacaoEntrada({ ...status, ultimoStatus: 'EM_DIA' })).toEqual({ rotulo: 'Em dia', tom: 'ok' });
    expect(situacaoEntrada({ ...status, ultimoStatus: 'LIMITE' }).tom).toBe('alerta');
    expect(situacaoEntrada({ ...status, ultimoStatus: 'ERRO' }).tom).toBe('erro');
    expect(situacaoEntrada(status).rotulo).toBe('Aguardando primeira busca');
  });

  it('totais somam só as autorizadas e contam as canceladas', () => {
    expect(totaisEntrada([nota(10, 'AUTORIZADA'), nota(5.5, 'AUTORIZADA'), nota(99, 'CANCELADA')])).toEqual({
      quantidade: 3,
      valor: 15.5,
      canceladas: 1,
    });
  });

  it('navega entre meses e escreve o mês por extenso', () => {
    expect(mesAnterior('2026-01')).toBe('2025-12');
    expect(mesSeguinte('2026-12')).toBe('2027-01');
    expect(rotuloMes('2026-03')).toBe('março de 2026');
  });
});
