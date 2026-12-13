import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import NfeEntradaPainel from '@/components/clientes/notas/NfeEntradaPainel';
import { ErroNfse } from '@/lib/nfseAdn';
import type { NfeEntrada, NfeEntradaStatus } from '@/lib/nfeEntrada';

const api = vi.hoisted(() => ({
  carregarStatusEntrada: vi.fn(),
  carregarNotasEntrada: vi.fn(),
  alterarBuscaEntrada: vi.fn(),
  buscarEntradaAgora: vi.fn(),
}));
vi.mock('@/lib/nfeEntrada', async (original) => ({ ...(await original<typeof import('@/lib/nfeEntrada')>()), ...api }));
const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn(), info: vi.fn() }));
vi.mock('sonner', () => ({ toast }));

const status: NfeEntradaStatus = {
  agendamentoLigado: true,
  temCertificado: true,
  ativo: true,
  ultimaConsulta: '2026-12-13T11:00:00',
  proximaConsulta: '2026-12-13T12:00:00',
  ultimoStatus: 'EM_DIA',
  ultimaMensagem: 'Nenhuma nota nova.',
};

const nota: NfeEntrada = {
  id: 1,
  chave: '35261299999999000191550010000012341000012345',
  numero: '1234',
  serie: '1',
  cnpjEmitente: '99999999000191',
  nomeEmitente: 'FORNECEDOR TESTE LTDA',
  dataEmissao: '2026-12-10T09:15:00-03:00',
  valorTotal: 1534.9,
  situacao: 'AUTORIZADA',
};

function montar(podeEditar = true) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={qc}>
      <NfeEntradaPainel clienteId="7" podeEditar={podeEditar} competenciaInicial="2026-12" />
    </QueryClientProvider>,
  );
}

describe('NfeEntradaPainel', () => {
  beforeEach(() => {
    Object.values(api).forEach((f) => f.mockReset());
    Object.values(toast).forEach((f) => f.mockReset());
    api.carregarStatusEntrada.mockResolvedValue(status);
    api.carregarNotasEntrada.mockResolvedValue([nota]);
  });

  it('mostra a situação, o aviso de que não há ciência e as notas do mês', async () => {
    montar();
    expect(await screen.findByText('FORNECEDOR TESTE LTDA')).toBeInTheDocument();
    expect(screen.getByText('Em dia')).toBeInTheDocument();
    expect(screen.getByText(/sem dar ciência/i)).toBeInTheDocument();
    expect(screen.getByText(/Nº 1234/)).toBeInTheDocument();
    expect(screen.getAllByText(/1\.534,90/).length).toBeGreaterThan(0);
    expect(api.carregarNotasEntrada).toHaveBeenCalledWith('7', '2026-12');
  });

  it('estado vazio do mês', async () => {
    api.carregarNotasEntrada.mockResolvedValue([]);
    montar();
    expect(await screen.findByText(/Nenhuma NF-e de entrada em dezembro de 2026/)).toBeInTheDocument();
  });

  it('erro de rede mostra o aviso e tenta de novo', async () => {
    api.carregarNotasEntrada.mockRejectedValueOnce(new ErroNfse('Sem conexão com o servidor.', 'rede'));
    montar();
    expect(await screen.findByText('Sem conexão com o servidor.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(await screen.findByText('FORNECEDOR TESTE LTDA')).toBeInTheDocument();
  });

  it('muda de mês', async () => {
    montar();
    await screen.findByText('FORNECEDOR TESTE LTDA');
    fireEvent.click(screen.getByRole('button', { name: 'Mês anterior' }));
    await waitFor(() => expect(api.carregarNotasEntrada).toHaveBeenCalledWith('7', '2026-11'));
  });

  it('buscar agora avisa o resultado', async () => {
    api.buscarEntradaAgora.mockResolvedValue({ status: 'EM_DIA', mensagem: '2 notas novas.', novas: 2, canceladas: 0 });
    montar();
    await screen.findByText('FORNECEDOR TESTE LTDA');
    fireEvent.click(screen.getByRole('button', { name: /Buscar agora/ }));
    await waitFor(() => expect(toast.success).toHaveBeenCalledWith('2 notas novas.'));
  });

  it('sem certificado explica onde enviar e não mostra os botões', async () => {
    api.carregarStatusEntrada.mockResolvedValue({ ...status, temCertificado: false, ativo: false, ultimoStatus: null });
    montar();
    expect(await screen.findByText(/aba NFS-e/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Buscar agora/ })).not.toBeInTheDocument();
  });

  it('sem permissão de editar não mostra ligar nem buscar', async () => {
    montar(false);
    await screen.findByText('FORNECEDOR TESTE LTDA');
    expect(screen.queryByRole('button', { name: /Buscar agora/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });
});
