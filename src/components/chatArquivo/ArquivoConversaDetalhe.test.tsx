import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ArquivoDetalhe } from '@/lib/chatArquivo';

const detalheMock = vi.fn();
const baixarMock = vi.fn();
vi.mock('@/lib/chatArquivo', async (original) => ({
  ...(await original<typeof import('@/lib/chatArquivo')>()),
  chatArquivoApi: {
    detalhe: (...a: unknown[]) => detalheMock(...a),
    baixar: (...a: unknown[]) => baixarMock(...a),
  },
}));

import ArquivoConversaDetalhe from './ArquivoConversaDetalhe';

const T = '2026-12-13T12:00:00Z';

function detalhe(parcial: Partial<ArquivoDetalhe> = {}): ArquivoDetalhe {
  return {
    conversa: { id: 10, tipo: 'DIRETA', nome: 'Ana e Bruno', participantes: ['Ana', 'Bruno'],
      ultimaMensagemEm: T, temHistorico: true },
    mensagens: [
      { id: 100, remetenteNome: 'Ana', tipo: 'TEXTO', texto: 'Bom dia, pessoal', enviadaEm: T, editadaEm: T,
        apagadaEm: null, encaminhada: false, anexos: [],
        versoes: [{ acao: 'EDITADA', texto: 'Bom dia', usuarioNome: 'Ana', em: T }] },
      { id: 101, remetenteNome: 'Bruno', tipo: 'ANEXO', texto: null, enviadaEm: T, editadaEm: null,
        apagadaEm: T, encaminhada: false,
        versoes: [{ acao: 'APAGADA', texto: 'segue a nota', usuarioNome: 'Bruno', em: T }],
        anexos: [{ anexoId: null, historicoId: 7, nome: 'nota.pdf', tipo: 'application/pdf', tamanho: 2048,
          apagado: true }] },
    ],
    eventos: [{ acao: 'CONVERSA_APAGADA', usuarioNome: 'Bruno', em: T, ateMensagemId: 101 }],
    maisAntigas: false,
    ...parcial,
  };
}

function montar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <ArquivoConversaDetalhe conversaId={10} onVoltar={() => undefined} />
    </QueryClientProvider>,
  );
}

describe('ArquivoConversaDetalhe', () => {
  beforeEach(() => {
    detalheMock.mockReset();
    baixarMock.mockReset();
  });

  it('mostra o texto antes da edição, o texto apagado e quem apagou a conversa', async () => {
    detalheMock.mockResolvedValue(detalhe());
    montar();

    expect(await screen.findByText('Bom dia, pessoal')).toBeInTheDocument();
    expect(screen.getByText('Bom dia')).toBeInTheDocument();
    expect(screen.getByText('segue a nota')).toBeInTheDocument();
    expect(screen.getByText(/Apagada para todos/)).toBeInTheDocument();
    expect(screen.getByText(/Bruno apagou a conversa para si/)).toBeInTheDocument();
  });

  it('baixa o arquivo apagado', async () => {
    detalheMock.mockResolvedValue(detalhe());
    baixarMock.mockResolvedValue(undefined);
    montar();

    fireEvent.click(await screen.findByRole('button', { name: /Baixar nota.pdf/ }));
    expect(baixarMock).toHaveBeenCalledWith(expect.objectContaining({ historicoId: 7 }));
  });

  it('carrega mensagens mais antigas a partir da primeira da página', async () => {
    detalheMock.mockResolvedValueOnce(detalhe({ maisAntigas: true }))
      .mockResolvedValueOnce(detalhe({ mensagens: [], eventos: [], maisAntigas: false }));
    montar();

    fireEvent.click(await screen.findByRole('button', { name: /Carregar mensagens anteriores/ }));
    await screen.findByText('Bom dia, pessoal');
    expect(detalheMock).toHaveBeenLastCalledWith(10, 100);
  });

  it('conversa vazia e erro de permissão têm mensagens próprias', async () => {
    detalheMock.mockResolvedValueOnce(detalhe({ mensagens: [], eventos: [] }));
    const { unmount } = montar();
    expect(await screen.findByText('Nenhuma mensagem nesta conversa.')).toBeInTheDocument();
    unmount();

    detalheMock.mockRejectedValueOnce(Object.assign(new Error('x'), { status: 403, mensagem: 'Sem permissão: CHAT_ARQUIVO_VER' }));
    montar();
    expect(await screen.findByText('Sem permissão: CHAT_ARQUIVO_VER')).toBeInTheDocument();
  });
});
