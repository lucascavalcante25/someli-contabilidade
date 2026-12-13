import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import ChatAnexosPrevia from './ChatAnexosPrevia';

URL.createObjectURL = vi.fn(() => 'blob:previa');
URL.revokeObjectURL = vi.fn();

const pdf = new File(['%PDF'], 'nota.pdf', { type: 'application/pdf' });
const foto = new File(['x'], 'foto.png', { type: 'image/png' });
const exe = new File(['x'], 'virus.exe');

describe('ChatAnexosPrevia', () => {
  it('lista os arquivos, avisa o que não pode ir e envia só os válidos com a legenda', () => {
    const onEnviar = vi.fn();
    render(<ChatAnexosPrevia arquivos={[pdf, foto, exe]} onEnviar={onEnviar} onFechar={vi.fn()} />);
    expect(screen.getByText('nota.pdf')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'foto.png' })).toHaveAttribute('src', 'blob:previa');
    expect(screen.getByText(/virus.exe.*não permitido/)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Legenda'), { target: { value: 'segue' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar 2 arquivos' }));
    expect(onEnviar).toHaveBeenCalledWith([pdf, foto], 'segue');
  });

  it('tirar um arquivo da lista', () => {
    const onEnviar = vi.fn();
    render(<ChatAnexosPrevia arquivos={[pdf, foto]} onEnviar={onEnviar} onFechar={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: 'Tirar nota.pdf' }));
    fireEvent.click(screen.getByRole('button', { name: 'Enviar 1 arquivo' }));
    expect(onEnviar).toHaveBeenCalledWith([foto], '');
  });

  it('sem nada válido, o botão de enviar fica desligado', () => {
    render(<ChatAnexosPrevia arquivos={[exe]} onEnviar={vi.fn()} onFechar={vi.fn()} />);
    expect(screen.getByRole('button', { name: /Enviar/ })).toBeDisabled();
  });
});
