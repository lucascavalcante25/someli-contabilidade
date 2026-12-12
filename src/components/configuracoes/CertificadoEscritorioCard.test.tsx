import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CertificadoEscritorioCard from '@/components/configuracoes/CertificadoEscritorioCard';
import { ErroNfse } from '@/lib/nfseAdn';

const { carregar } = vi.hoisted(() => ({ carregar: vi.fn() }));
vi.mock('@/lib/certificadoEscritorio', () => ({
  carregarCertificadoEscritorio: carregar,
  enviarCertificadoEscritorio: vi.fn(),
  removerCertificadoEscritorio: vi.fn(),
}));
vi.mock('sonner', () => ({ toast: { success: vi.fn(), error: vi.fn() } }));

describe('CertificadoEscritorioCard', () => {
  beforeEach(() => { carregar.mockReset(); });

  it('mostra titular, tipo, validade e quantos clientes usam a procuração', async () => {
    carregar.mockResolvedValue({
      habilitado: true,
      clientesPorProcuracao: 3,
      certificado: {
        tipo: 'E_CPF',
        documento: '***.982.247-**',
        titular: 'PATRICIA TESTE',
        validoAte: '2028-01-10',
        vencido: false,
        enviadoEm: '2026-12-11T10:00:00',
      },
    });
    render(<CertificadoEscritorioCard />);

    expect(await screen.findByText('PATRICIA TESTE')).toBeTruthy();
    expect(screen.getByText(/e-CPF · \*\*\*\.982\.247-\*\*/)).toBeTruthy();
    expect(screen.getByText('10/01/2028')).toBeTruthy();
    expect(screen.getByText(/3 clientes/)).toBeTruthy();
    expect(screen.getByRole('button', { name: /trocar/i })).toBeTruthy();
    expect(screen.getByRole('button', { name: /remover/i })).toBeTruthy();
  });

  it('sem certificado: oferece o envio', async () => {
    carregar.mockResolvedValue({ habilitado: true, clientesPorProcuracao: 0, certificado: null });
    render(<CertificadoEscritorioCard />);
    expect(await screen.findByRole('button', { name: /enviar certificado/i })).toBeTruthy();
  });

  it('falha de rede: mensagem e botão de tentar de novo', async () => {
    carregar.mockImplementation(async () => {
      throw new ErroNfse('Sem conexão com o servidor.', 'rede');
    });
    render(<CertificadoEscritorioCard />);
    expect(await screen.findByText('Sem conexão com o servidor.')).toBeTruthy();
    expect(screen.getByRole('button', { name: /tentar de novo/i })).toBeTruthy();
  });
});
