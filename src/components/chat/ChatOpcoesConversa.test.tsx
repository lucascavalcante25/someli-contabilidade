import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ChatOpcoesConversa from './ChatOpcoesConversa';
import type { ChatConversa } from '@/lib/chatEstado';

vi.mock('sonner', () => ({ toast: { success: vi.fn(), error: vi.fn() } }));
import { toast } from 'sonner';

const conversa = (extra: Partial<ChatConversa> = {}): ChatConversa => ({
  id: 10, tipo: 'GRUPO', nome: 'Fiscal', setor: null, temFoto: false, participantes: [], ultimaMensagem: null,
  naoLidas: 0, primeiraNaoLidaId: null, silenciadoAte: null, ultimaMensagemEm: null, fixada: false, arquivada: false,
  mensagemFixada: null, ...extra,
});

const abrir = () => fireEvent.keyDown(screen.getByRole('button', { name: 'Opções da conversa Fiscal' }), { key: 'Enter' });

describe('ChatOpcoesConversa', () => {
  it('fixa, arquiva e silencia por 8 horas', async () => {
    const onPreferencias = vi.fn().mockResolvedValue(undefined);
    render(<ChatOpcoesConversa c={conversa()} titulo="Fiscal" onPreferencias={onPreferencias} />);
    abrir();
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Fixar conversa' }));
    expect(onPreferencias).toHaveBeenLastCalledWith(10, { fixada: true });

    abrir();
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Arquivar conversa' }));
    expect(onPreferencias).toHaveBeenLastCalledWith(10, { arquivada: true });

    abrir();
    fireEvent.keyDown(await screen.findByRole('menuitem', { name: 'Silenciar' }), { key: 'ArrowRight' });
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Por 8 horas' }));
    expect(onPreferencias).toHaveBeenLastCalledWith(10, { silenciar: 'OITO_HORAS' });
  });

  it('conversa fixada, arquivada e silenciada mostra as ações de desfazer', async () => {
    const onPreferencias = vi.fn().mockResolvedValue(undefined);
    render(<ChatOpcoesConversa c={conversa({ fixada: true, arquivada: true, silenciadoAte: '2999-01-01T00:00:00Z' })} titulo="Fiscal"
      onPreferencias={onPreferencias} />);
    abrir();
    expect(await screen.findByRole('menuitem', { name: 'Desafixar conversa' })).toBeInTheDocument();
    expect(screen.getByRole('menuitem', { name: 'Desarquivar' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('menuitem', { name: 'Reativar avisos' }));
    expect(onPreferencias).toHaveBeenLastCalledWith(10, { silenciar: 'NAO' });
  });

  it('erro do servidor vira aviso com a mensagem', async () => {
    const { ChatHttpErro } = await import('@/lib/chat');
    const onPreferencias = vi.fn().mockRejectedValue(new ChatHttpErro(409, 'Você pode fixar até 3 conversas'));
    render(<ChatOpcoesConversa c={conversa()} titulo="Fiscal" onPreferencias={onPreferencias} />);
    abrir();
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Fixar conversa' }));
    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Você pode fixar até 3 conversas'));
  });

  it('limpar e apagar pedem confirmação e valem só para mim', async () => {
    const onPreferencias = vi.fn().mockResolvedValue(undefined);
    const onLimpar = vi.fn().mockResolvedValue(undefined);
    render(<ChatOpcoesConversa c={conversa()} titulo="Fiscal" onPreferencias={onPreferencias} onLimpar={onLimpar} />);

    abrir();
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Limpar conversa' }));
    expect(await screen.findByText('Limpar esta conversa?')).toBeInTheDocument();
    expect(screen.getByText(/só para você/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
    expect(onLimpar).not.toHaveBeenCalled();

    abrir();
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Limpar conversa' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Limpar' }));
    await waitFor(() => expect(onLimpar).toHaveBeenLastCalledWith(10, false));
    expect(toast.success).toHaveBeenLastCalledWith('Conversa limpa');

    abrir();
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Apagar conversa' }));
    expect(await screen.findByText('Apagar esta conversa?')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Apagar' }));
    await waitFor(() => expect(onLimpar).toHaveBeenLastCalledWith(10, true));
    expect(toast.success).toHaveBeenLastCalledWith('Conversa apagada');
  });

  it('sem onLimpar não mostra limpar nem apagar', async () => {
    render(<ChatOpcoesConversa c={conversa()} titulo="Fiscal" onPreferencias={vi.fn()} />);
    abrir();
    await screen.findByRole('menuitem', { name: 'Fixar conversa' });
    expect(screen.queryByRole('menuitem', { name: 'Limpar conversa' })).toBeNull();
  });
});
