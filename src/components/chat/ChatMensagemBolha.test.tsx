import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import ChatMensagemBolha from './ChatMensagemBolha';
import type { ChatMensagem } from '@/lib/chatEstado';

const base: ChatMensagem = {
  id: 5,
  conversaId: 10,
  remetenteId: 1,
  remetenteNome: 'Ana',
  remetenteInativo: false,
  tipo: 'TEXTO',
  texto: 'veja https://gov.br',
  enviadaEm: '2026-12-11T13:05:00Z',
  editadaEm: null,
  apagada: false,
  idEnvio: 'a',
  status: 'ENVIADA',
};

describe('ChatMensagemBolha', () => {
  it('mostra os checks conforme o status', () => {
    const { rerender } = render(<ChatMensagemBolha m={base} minha mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    expect(screen.getByLabelText('Enviada')).toBeInTheDocument();
    rerender(<ChatMensagemBolha m={{ ...base, status: 'ENTREGUE' }} minha mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    expect(screen.getByLabelText('Entregue')).toBeInTheDocument();
    rerender(<ChatMensagemBolha m={{ ...base, status: 'LIDA' }} minha mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    expect(screen.getByLabelText('Visualizada')).toBeInTheDocument();
  });

  it('link abre em nova aba sem dar acesso à janela de origem', () => {
    render(<ChatMensagemBolha m={base} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    const link = screen.getByRole('link', { name: 'https://gov.br' });
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('mensagem que falhou oferece tentar de novo', () => {
    const tentar = vi.fn();
    const falhou = { ...base, id: -1, status: null, estadoLocal: 'falhou' as const };
    render(<ChatMensagemBolha m={falhou} minha mostrarNome={false} onTentarDeNovo={tentar} />);
    fireEvent.click(screen.getByRole('button', { name: /tentar de novo/i }));
    expect(tentar).toHaveBeenCalledWith(falhou);
  });

  it('remetente desativado aparece como inativo no grupo', () => {
    render(<ChatMensagemBolha m={{ ...base, remetenteId: 2, remetenteNome: 'Bruno', remetenteInativo: true }} minha={false} mostrarNome onTentarDeNovo={vi.fn()} />);
    expect(screen.getByText('Bruno (inativo)')).toBeInTheDocument();
  });
});
