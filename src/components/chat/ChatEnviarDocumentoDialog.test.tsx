import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ChatEnviarDocumentoDialog from './ChatEnviarDocumentoDialog';
import { ChatHttpErro } from '@/lib/chat';

const enviarDocumento = vi.fn();
const abrirConversa = vi.fn();
const toastSucesso = vi.fn();
const toastErro = vi.fn();

vi.mock('sonner', () => ({ toast: { success: (...a: unknown[]) => toastSucesso(...a), error: (...a: unknown[]) => toastErro(...a) } }));
vi.mock('@/contexts/AuthContext', () => ({ useAuth: () => ({ user: { id: 1, nome: 'Ana' } }) }));
vi.mock('@/contexts/ChatContext', () => ({
  useChat: () => ({
    abrirConversa,
    estado: {
      ordem: [10, 11],
      conversas: {
        10: { id: 10, tipo: 'GRUPO', nome: 'Fiscal', participantes: [] },
        11: { id: 11, tipo: 'GRUPO', nome: 'Financeiro', participantes: [] },
      },
    },
  }),
}));
vi.mock('@/lib/chat', async (original) => ({
  ...(await original<typeof import('@/lib/chat')>()),
  chatApi: { enviarDocumento: (...a: unknown[]) => enviarDocumento(...a) },
}));

const doc = { id: 30, nomeArquivo: 'extrato.pdf', descricao: 'Extrato de março' };

describe('ChatEnviarDocumentoDialog', () => {
  beforeEach(() => {
    enviarDocumento.mockReset();
    toastSucesso.mockReset();
    toastErro.mockReset();
  });

  it('escolhe a conversa, escreve a legenda e envia o documento', async () => {
    enviarDocumento.mockResolvedValue({});
    const onFechar = vi.fn();
    render(<ChatEnviarDocumentoDialog documento={doc} onFechar={onFechar} />);
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeDisabled();
    fireEvent.change(screen.getByPlaceholderText('Buscar conversa'), { target: { value: 'finan' } });
    expect(screen.queryByText('Fiscal')).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: 'Financeiro' }));
    fireEvent.change(screen.getByLabelText('Legenda'), { target: { value: 'Para conferir' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar' }));
    await waitFor(() => expect(onFechar).toHaveBeenCalled());
    expect(enviarDocumento).toHaveBeenCalledWith(11, 30, expect.any(String), 'Para conferir');
    expect(toastSucesso).toHaveBeenCalled();
  });

  it('sem alçada ou tipo não aceito mostra o motivo e não fecha', async () => {
    enviarDocumento.mockRejectedValue(new ChatHttpErro(409, 'Tipo não permitido'));
    const onFechar = vi.fn();
    render(<ChatEnviarDocumentoDialog documento={doc} onFechar={onFechar} />);
    fireEvent.click(screen.getByRole('radio', { name: 'Fiscal' }));
    fireEvent.click(screen.getByRole('button', { name: 'Enviar' }));
    await waitFor(() => expect(toastErro).toHaveBeenCalledWith('Tipo não permitido'));
    expect(onFechar).not.toHaveBeenCalled();
  });
});
