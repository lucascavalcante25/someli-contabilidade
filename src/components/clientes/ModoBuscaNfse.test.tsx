import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import ModoBuscaNfse from '@/components/clientes/ModoBuscaNfse';
import type { NfseAdnStatus } from '@/lib/nfseAdn';

const { alterarModoBusca } = vi.hoisted(() => ({ alterarModoBusca: vi.fn() }));
vi.mock('@/lib/nfseAdn', async (original) => ({ ...(await original<typeof import('@/lib/nfseAdn')>()), alterarModoBusca }));
vi.mock('sonner', () => ({ toast: { success: vi.fn(), error: vi.fn() } }));

const status: NfseAdnStatus = {
  habilitado: true,
  agendamentoLigado: true,
  certificado: null,
  ativo: false,
  ultimoNsu: null,
  ultimaConsulta: null,
  proximaConsulta: null,
  ultimoStatus: null,
  ultimaMensagem: null,
  notasImportadas: 0,
  modoBusca: 'CERTIFICADO_CLIENTE',
  certificadoEscritorio: {
    tipo: 'E_CPF',
    documento: '***.982.247-**',
    titular: 'PATRICIA TESTE',
    validoAte: '2028-01-10',
    vencido: false,
    enviadoEm: null,
  },
};

function montar(s: NfseAdnStatus, podeAlterar = true) {
  const onAlterado = vi.fn();
  render(
    <MemoryRouter>
      <ModoBuscaNfse clienteId="7" status={s} podeAlterar={podeAlterar} onAlterado={onAlterado} />
    </MemoryRouter>,
  );
  return onAlterado;
}

describe('ModoBuscaNfse', () => {
  it('liga a procuração com o certificado do escritório e devolve a nova situação', async () => {
    const novo = { ...status, modoBusca: 'PROCURACAO' as const, ativo: true };
    alterarModoBusca.mockResolvedValue(novo);
    const onAlterado = montar(status);

    fireEvent.click(screen.getByRole('switch', { name: /usar procuração \(certificado do escritório\)/i }));

    await waitFor(() => expect(onAlterado).toHaveBeenCalledWith(novo));
    expect(alterarModoBusca).toHaveBeenCalledWith('7', 'PROCURACAO');
    expect(screen.getByText(/PATRICIA TESTE/)).toBeTruthy();
  });

  it('sem certificado do escritório: desliga o controle e aponta para Configurações', () => {
    montar({ ...status, certificadoEscritorio: null });
    expect((screen.getByRole('switch') as HTMLButtonElement).disabled).toBe(true);
    expect(screen.getByRole('link', { name: /configurações/i }).getAttribute('href')).toBe('/configuracoes');
  });

  it('sem permissão: mostra o modo, sem poder trocar', () => {
    montar({ ...status, modoBusca: 'PROCURACAO' }, false);
    expect((screen.getByRole('switch') as HTMLButtonElement).disabled).toBe(true);
  });
});
