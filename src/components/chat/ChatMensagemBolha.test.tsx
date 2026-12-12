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
  respostaA: null,
  encaminhada: false,
  reacoes: [],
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

  const acoes = () => ({
    euId: 1,
    podeEditar: () => true,
    nomeDe: (id: number) => (id === 2 ? 'Bruno' : 'Carla'),
    onResponder: vi.fn(),
    onReagir: vi.fn(),
    onEditar: vi.fn(),
    onApagar: vi.fn(),
    onEncaminhar: vi.fn(),
    onCopiar: vi.fn(),
    onIrPara: vi.fn(),
  });

  it('reações mostram quem reagiu e o toque troca a minha', () => {
    const a = acoes();
    const m = { ...base, remetenteId: 2, reacoes: [{ emoji: '👍', usuarioIds: [1, 2] }] };
    render(<ChatMensagemBolha m={m} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()} acoes={a} />);
    const chip = screen.getByRole('button', { name: /👍 de Você, Bruno/ });
    expect(chip).toHaveTextContent('2');
    fireEvent.click(chip);
    expect(a.onReagir).toHaveBeenCalledWith(m, '👍');
  });

  it('citação da resposta leva até a mensagem original', () => {
    const a = acoes();
    const m = { ...base, respostaA: { id: 3, remetenteId: 2, remetenteNome: 'Bruno', texto: 'Pergunta', apagada: false } };
    render(<ChatMensagemBolha m={m} minha mostrarNome={false} onTentarDeNovo={vi.fn()} acoes={a} />);
    fireEvent.click(screen.getByRole('button', { name: /mensagem respondida de Bruno/ }));
    expect(a.onIrPara).toHaveBeenCalledWith(3);
    expect(screen.getByText('Pergunta')).toBeInTheDocument();
  });

  it('encaminhada aparece marcada; aviso do grupo aparece no centro, sem ações', () => {
    const { rerender } = render(<ChatMensagemBolha m={{ ...base, encaminhada: true }} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()} acoes={acoes()} />);
    expect(screen.getByText('Encaminhada')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Ações da mensagem' })).toBeInTheDocument();
    rerender(<ChatMensagemBolha m={{ ...base, tipo: 'SISTEMA', texto: 'Ana criou o grupo' }} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()} acoes={acoes()} />);
    expect(screen.getByText('Ana criou o grupo')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Ações da mensagem' })).toBeNull();
  });

  it('mensagem apagada não oferece ações', () => {
    render(<ChatMensagemBolha m={{ ...base, apagada: true, texto: null }} minha mostrarNome={false} onTentarDeNovo={vi.fn()} acoes={acoes()} />);
    expect(screen.getByText('Mensagem apagada')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Ações da mensagem' })).toBeNull();
  });
});
