import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import ChatComposer from './ChatComposer';

const props = {
  placeholder: 'Mensagem',
  respondendo: null,
  editando: null,
  onCancelar: vi.fn(),
  onEnviar: vi.fn(),
  onSalvarEdicao: vi.fn(),
  onDigitando: vi.fn(),
};

describe('ChatComposer', () => {
  it('usa letra de 16px no celular, para o iPhone não dar zoom ao tocar no campo', () => {
    render(<ChatComposer {...props} />);
    const campo = screen.getByPlaceholderText('Mensagem');
    expect(campo.className).toMatch(/(^|\s)text-base(\s|$)/);
    expect(campo.className).toMatch(/(^|\s)md:text-sm(\s|$)/);
    expect(campo.className).not.toMatch(/(^|\s)text-sm(\s|$)/);
  });
});
