import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import ClienteConversasChat from './ClienteConversasChat';
import { ChatHttpErro } from '@/lib/chat';
import type { ChatMensagem } from '@/lib/chatEstado';

const irParaMensagem = vi.fn(() => Promise.resolve());
const conversasDoCliente = vi.fn();
let habilitado = true;

vi.mock('@/contexts/AuthContext', () => ({ useAuth: () => ({ user: { id: 1, nome: 'Ana' } }) }));
vi.mock('@/contexts/ChatContext', () => ({
  useChat: () => ({
    habilitado,
    irParaMensagem,
    estado: { conversas: { 10: { id: 10, tipo: 'GRUPO', nome: 'Fiscal', participantes: [] } } },
  }),
}));
vi.mock('@/lib/chat', async (original) => ({
  ...(await original<typeof import('@/lib/chat')>()),
  chatApi: { conversasDoCliente: (id: number) => conversasDoCliente(id) },
}));

const msg: ChatMensagem = {
  id: 400, conversaId: 10, remetenteId: 2, remetenteNome: 'Bruno', remetenteInativo: false, tipo: 'TEXTO',
  texto: '#Pão Bom mandou o extrato', enviadaEm: '2026-12-11T13:05:00Z', editadaEm: null, apagada: false,
  idEnvio: 'x', status: null, respostaA: null, encaminhada: false, reacoes: [], anexo: null,
  cliente: { id: 77, nome: 'Pão Bom' },
  mencoes: [],
};

describe('ClienteConversasChat', () => {
  beforeEach(() => {
    habilitado = true;
    conversasDoCliente.mockReset();
    irParaMensagem.mockClear();
  });

  it('lista o que foi falado do cliente e abre a conversa no ponto da mensagem', async () => {
    conversasDoCliente.mockResolvedValue([msg]);
    const onAbrirChat = vi.fn();
    render(<ClienteConversasChat clienteId={77} onAbrirChat={onAbrirChat} />);
    expect(screen.getByLabelText('Carregando conversas')).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: /Fiscal.*Bruno.*extrato/ }));
    expect(onAbrirChat).toHaveBeenCalled();
    expect(conversasDoCliente).toHaveBeenCalledWith(77);
    expect(irParaMensagem).toHaveBeenCalledWith(10, 400);
  });

  it('sem mensagens mostra o estado vazio com a dica do #', async () => {
    conversasDoCliente.mockResolvedValue([]);
    render(<ClienteConversasChat clienteId={77} />);
    expect(await screen.findByText(/Ninguém citou este cliente/)).toBeInTheDocument();
  });

  it('sem alçada mostra o aviso de permissão, sem tentar de novo', async () => {
    conversasDoCliente.mockRejectedValue(new ChatHttpErro(403, 'Sem alçada sobre este cliente'));
    render(<ClienteConversasChat clienteId={77} />);
    expect(await screen.findByText('Sem alçada sobre este cliente')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Tentar de novo/ })).toBeNull();
  });

  it('erro de rede oferece tentar de novo', async () => {
    conversasDoCliente.mockRejectedValueOnce(new TypeError('Failed to fetch')).mockResolvedValueOnce([msg]);
    render(<ClienteConversasChat clienteId={77} />);
    fireEvent.click(await screen.findByRole('button', { name: /Tentar de novo/ }));
    expect(await screen.findByRole('button', { name: /Fiscal/ })).toBeInTheDocument();
  });

  it('sem acesso ao chat não aparece', () => {
    habilitado = false;
    const { container } = render(<ClienteConversasChat clienteId={77} />);
    expect(container).toBeEmptyDOMElement();
    expect(conversasDoCliente).not.toHaveBeenCalled();
  });
});
