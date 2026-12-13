import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ChatMensagemBolha from './ChatMensagemBolha';
import type { ChatMensagem } from '@/lib/chatEstado';
import type { ChatAnexo } from '@/lib/chatAnexos';

vi.mock('@/lib/chatAnexos', async (original) => ({
  ...(await original<typeof import('@/lib/chatAnexos')>()),
  urlDoAnexo: vi.fn(() => Promise.resolve('blob:teste')),
}));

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
  anexo: null,
  cliente: null,
  mencoes: [],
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

  const anexo = (extra: Partial<ChatAnexo>): ChatAnexo => ({
    id: 7, nome: 'nota.pdf', tipo: 'application/pdf', categoria: 'ARQUIVO', tamanho: 2048, largura: null,
    altura: null, duracaoSegundos: null, temMiniatura: false, ...extra,
  });
  const comAnexo = (a: ChatAnexo | null, extra: Partial<ChatMensagem> = {}): ChatMensagem =>
    ({ ...base, tipo: 'ANEXO', texto: null, anexo: a, ...extra });

  it('arquivo mostra nome, tamanho e botão de baixar', () => {
    const a = acoes();
    const onBaixar = vi.fn();
    render(<ChatMensagemBolha m={comAnexo(anexo({}))} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...a, onBaixar, onAbrirAnexo: vi.fn() }} />);
    expect(screen.getByText('nota.pdf')).toBeInTheDocument();
    expect(screen.getByText(/2 KB/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Baixar nota.pdf' }));
    expect(onBaixar).toHaveBeenCalled();
  });

  it('foto aparece pela miniatura e abre no visualizador', async () => {
    const onAbrirAnexo = vi.fn();
    const m = comAnexo(anexo({ categoria: 'IMAGEM', nome: 'foto.png', tipo: 'image/png', largura: 800, altura: 400, temMiniatura: true }), { texto: 'segue' });
    render(<ChatMensagemBolha m={m} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...acoes(), onBaixar: vi.fn(), onAbrirAnexo }} />);
    const img = await screen.findByRole('img', { name: 'foto.png' });
    await waitFor(() => expect(img).toHaveAttribute('src', 'blob:teste'));
    expect(screen.getByText('segue')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir foto.png' }));
    expect(onAbrirAnexo).toHaveBeenCalledWith(m);
  });

  it('áudio mostra o tocador com a duração e a velocidade', () => {
    render(<ChatMensagemBolha m={comAnexo(anexo({ categoria: 'AUDIO', nome: 'audio.webm', tipo: 'audio/webm', duracaoSegundos: 75 }))}
      minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    expect(screen.getByRole('button', { name: 'Tocar áudio' })).toBeInTheDocument();
    expect(screen.getByText('1:15')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Velocidade 1x/ })).toBeInTheDocument();
  });

  it('anexo apagado pelo tempo de guarda avisa que não está disponível', () => {
    render(<ChatMensagemBolha m={comAnexo(null)} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    expect(screen.getByText(/Arquivo não disponível/)).toBeInTheDocument();
  });

  it('enviando mostra a porcentagem', () => {
    render(<ChatMensagemBolha m={comAnexo(anexo({}), { id: -3, status: null, estadoLocal: 'enviando' })} minha
      mostrarNome={false} onTentarDeNovo={vi.fn()} progresso={40} />);
    expect(screen.getByText('Enviando 40%')).toBeInTheDocument();
  });

  it('anexo sem legenda não oferece copiar texto, mas oferece baixar', () => {
    render(<ChatMensagemBolha m={comAnexo(anexo({}))} minha mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...acoes(), onBaixar: vi.fn(), onAbrirAnexo: vi.fn() }} />);
    fireEvent.keyDown(screen.getByRole('button', { name: 'Ações da mensagem' }), { key: 'Enter' });
    expect(screen.queryByText('Copiar texto')).not.toBeInTheDocument();
    expect(screen.getByRole('menuitem', { name: /Baixar/ })).toBeInTheDocument();
  });

  it('cliente citado aparece como cartão que abre a ficha', () => {
    const onAbrirCliente = vi.fn();
    render(<ChatMensagemBolha m={{ ...base, texto: 'ver #Pão Bom', cliente: { id: 77, nome: 'Pão Bom' } }} minha={false}
      mostrarNome={false} onTentarDeNovo={vi.fn()} acoes={{ ...acoes(), onAbrirCliente }} />);
    fireEvent.click(screen.getByRole('button', { name: 'Abrir a ficha de Pão Bom' }));
    expect(onAbrirCliente).toHaveBeenCalledWith(77);
  });

  it('mensagem apagada não mostra o cartão do cliente', () => {
    render(<ChatMensagemBolha m={{ ...base, apagada: true, texto: null, cliente: { id: 77, nome: 'Pão Bom' } }} minha={false}
      mostrarNome={false} onTentarDeNovo={vi.fn()} />);
    expect(screen.queryByText('Pão Bom')).toBeNull();
  });

  it('fase 5: favoritar e fixar pelo menu, com a estrela na bolha', () => {
    const onFavoritar = vi.fn();
    const onFixar = vi.fn();
    const { rerender } = render(<ChatMensagemBolha m={base} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...acoes(), onFavoritar, onFixar, ehFavorita: () => false, fixadaId: null }} />);
    fireEvent.keyDown(screen.getByRole('button', { name: 'Ações da mensagem' }), { key: 'Enter' });
    fireEvent.click(screen.getByRole('menuitem', { name: /Favoritar/ }));
    expect(onFavoritar).toHaveBeenCalledWith(base);
    fireEvent.keyDown(screen.getByRole('button', { name: 'Ações da mensagem' }), { key: 'Enter' });
    fireEvent.click(screen.getByRole('menuitem', { name: /Fixar no topo/ }));
    expect(onFixar).toHaveBeenCalledWith(base, true);

    rerender(<ChatMensagemBolha m={base} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...acoes(), onFavoritar, onFixar, ehFavorita: () => true, fixadaId: base.id }} />);
    expect(screen.getByLabelText('Favorita')).toBeInTheDocument();
    fireEvent.keyDown(screen.getByRole('button', { name: 'Ações da mensagem' }), { key: 'Enter' });
    expect(screen.getByRole('menuitem', { name: /Tirar das favoritas/ })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('menuitem', { name: /Desafixar/ }));
    expect(onFixar).toHaveBeenLastCalledWith(base, false);
  });

  it('fase 5: menção aparece destacada, e a minha com mais ênfase', () => {
    render(<ChatMensagemBolha m={{ ...base, texto: '@Bruno Souza e @Ana Lima, vejam', mencoes: [2, 1] }} minha={false}
      mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...acoes(), euId: 1, nomesMencionados: () => [{ id: 2, nome: 'Bruno Souza' }, { id: 1, nome: 'Ana Lima' }] }} />);
    expect(screen.getByText('@Bruno Souza')).toHaveClass('font-semibold');
    expect(screen.getByText('@Ana Lima')).toHaveAttribute('data-eu', 'true');
  });

  it('fase 5: prévia do primeiro link (só texto) e nada quando não há prévia', async () => {
    const buscarPrevia = vi.fn().mockResolvedValue({ url: 'https://gov.br', titulo: 'Portal gov.br', descricao: 'Serviços', site: 'gov.br' });
    render(<ChatMensagemBolha m={base} minha={false} mostrarNome={false} onTentarDeNovo={vi.fn()}
      acoes={{ ...acoes(), buscarPrevia }} />);
    expect(await screen.findByText('Portal gov.br')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Portal gov.br/ })).toHaveAttribute('rel', 'noopener noreferrer');
    expect(buscarPrevia).toHaveBeenCalledWith('https://gov.br');

    const semPrevia = vi.fn().mockResolvedValue(null);
    render(<ChatMensagemBolha m={{ ...base, id: 6, texto: 'olhe https://exemplo.com.br/x' }} minha={false} mostrarNome={false}
      onTentarDeNovo={vi.fn()} acoes={{ ...acoes(), buscarPrevia: semPrevia }} />);
    await waitFor(() => expect(semPrevia).toHaveBeenCalled());
    expect(screen.queryByTestId('previa-link-6')).toBeNull();
  });
});
