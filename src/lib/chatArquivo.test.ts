import { beforeEach, describe, expect, it, vi } from 'vitest';

const apiFetchMock = vi.fn();
vi.mock('@/lib/http', () => ({ apiFetch: (...args: unknown[]) => apiFetchMock(...args) }));
vi.mock('@/lib/api', () => ({ API_BASE_URL: 'http://api' }));

import { chatArquivoApi, rotuloAcao, tamanhoLegivel } from '@/lib/chatArquivo';

describe('chatArquivoApi', () => {
  beforeEach(() => apiFetchMock.mockReset());

  it('lista conversas com a busca na query, sem derrubar a sessão no 403', async () => {
    apiFetchMock.mockResolvedValue(new Response('[]', { status: 200 }));
    await chatArquivoApi.conversas('Bruno Sá');
    expect(apiFetchMock).toHaveBeenCalledWith('http://api/admin/chat/conversas?busca=Bruno+S%C3%A1', {},
      { manterNo403: true });
  });

  it('pede a página anterior pelo id', async () => {
    apiFetchMock.mockResolvedValue(new Response('{}', { status: 200 }));
    await chatArquivoApi.detalhe(10, 500);
    expect(apiFetchMock.mock.calls[0][0]).toBe('http://api/admin/chat/conversas/10?antesDe=500');
  });

  it('erro do servidor vira ChatHttpErro com a mensagem do backend', async () => {
    apiFetchMock.mockResolvedValue(new Response(JSON.stringify({ message: 'Sem permissão: CHAT_ARQUIVO_VER' }),
      { status: 403 }));
    await expect(chatArquivoApi.conversas('')).rejects.toMatchObject({ status: 403,
      mensagem: 'Sem permissão: CHAT_ARQUIVO_VER' });
  });

  it('baixa o arquivo apagado pelo id do histórico', async () => {
    apiFetchMock.mockResolvedValue(new Response(new Blob(['%PDF']), { status: 200 }));
    const criar = vi.fn(() => 'blob:x');
    const revogar = vi.fn();
    Object.assign(URL, { createObjectURL: criar, revokeObjectURL: revogar });
    await chatArquivoApi.baixar({ anexoId: null, historicoId: 7, nome: 'nota.pdf', tipo: 'application/pdf',
      tamanho: 10, apagado: true });
    expect(apiFetchMock.mock.calls[0][0]).toBe('http://api/admin/chat/historico/7/arquivo');
    expect(criar).toHaveBeenCalled();
  });
});

describe('textos', () => {
  it('rótulos das ações em português', () => {
    expect(rotuloAcao('CONVERSA_APAGADA')).toBe('apagou a conversa para si');
    expect(rotuloAcao('CONVERSA_LIMPA')).toBe('limpou a conversa para si');
  });

  it('tamanho legível', () => {
    expect(tamanhoLegivel(512)).toBe('512 B');
    expect(tamanhoLegivel(2048)).toBe('2 KB');
    expect(tamanhoLegivel(3 * 1024 * 1024)).toBe('3,0 MB');
    expect(tamanhoLegivel(null)).toBe('');
  });
});
