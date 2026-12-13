import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ChatComposer from './ChatComposer';

const props = {
  placeholder: 'Mensagem',
  respondendo: null,
  editando: null,
  onCancelar: vi.fn(),
  onEnviar: vi.fn(),
  onSalvarEdicao: vi.fn(),
  onDigitando: vi.fn(),
  onAnexar: vi.fn(),
  onEnviarAudio: vi.fn(),
  onErro: vi.fn(),
};

describe('ChatComposer', () => {
  it('usa letra de 16px no celular, para o iPhone não dar zoom ao tocar no campo', () => {
    render(<ChatComposer {...props} />);
    const campo = screen.getByPlaceholderText('Mensagem');
    expect(campo.className).toMatch(/(^|\s)text-base(\s|$)/);
    expect(campo.className).toMatch(/(^|\s)md:text-sm(\s|$)/);
    expect(campo.className).not.toMatch(/(^|\s)text-sm(\s|$)/);
  });

  it('microfone aparece com o campo vazio e dá lugar ao enviar quando há texto', () => {
    render(<ChatComposer {...props} />);
    expect(screen.getByRole('button', { name: 'Gravar áudio' })).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText('Mensagem'), { target: { value: 'oi' } });
    expect(screen.queryByRole('button', { name: 'Gravar áudio' })).toBeNull();
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeInTheDocument();
  });

  it('escolher arquivos repassa a lista', () => {
    const onAnexar = vi.fn();
    render(<ChatComposer {...props} onAnexar={onAnexar} />);
    const f = new File(['x'], 'nota.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByLabelText('Escolher arquivos'), { target: { files: [f] } });
    expect(onAnexar).toHaveBeenCalledWith([f]);
  });

  it('colar uma imagem anexa em vez de colar texto', () => {
    const onAnexar = vi.fn();
    render(<ChatComposer {...props} onAnexar={onAnexar} />);
    const f = new File(['x'], 'image.png', { type: 'image/png' });
    fireEvent.paste(screen.getByPlaceholderText('Mensagem'), { clipboardData: { files: [f], getData: () => '' } });
    expect(onAnexar).toHaveBeenCalledWith([f]);
  });

  it('colar texto continua colando texto', () => {
    const onAnexar = vi.fn();
    render(<ChatComposer {...props} onAnexar={onAnexar} />);
    fireEvent.paste(screen.getByPlaceholderText('Mensagem'), { clipboardData: { files: [], getData: () => 'oi' } });
    expect(onAnexar).not.toHaveBeenCalled();
  });

  const clientes = () => Promise.resolve([
    { id: 77, razaoSocial: 'PADARIA PAO BOM LTDA', nomeFantasia: 'Pão Bom', cnpj: '12345678000190' },
    { id: 78, razaoSocial: 'Auto Peças Silva', nomeFantasia: null, cnpj: '98765432000110' },
  ]);

  it('# sugere os clientes e a escolha vai junto com a mensagem', async () => {
    const onEnviar = vi.fn();
    render(<ChatComposer {...props} onEnviar={onEnviar} buscarClientes={clientes} />);
    const campo = screen.getByPlaceholderText('Mensagem') as HTMLTextAreaElement;
    fireEvent.change(campo, { target: { value: 'ver #pao', selectionStart: 8 } });
    const opcao = await screen.findByRole('option', { name: /Pão Bom/ });
    expect(screen.queryByRole('option', { name: /Auto Peças/ })).toBeNull();
    fireEvent.mouseDown(opcao);
    expect(campo.value).toBe('ver #Pão Bom ');
    fireEvent.change(campo, { target: { value: 'ver #Pão Bom hoje' } });
    fireEvent.keyDown(campo, { key: 'Enter' });
    expect(onEnviar).toHaveBeenCalledWith('ver #Pão Bom hoje', { id: 77, nome: 'Pão Bom' }, []);
  });

  it('teclado escolhe a sugestão e Esc fecha a lista', async () => {
    const onEnviar = vi.fn();
    render(<ChatComposer {...props} onEnviar={onEnviar} buscarClientes={clientes} />);
    const campo = screen.getByPlaceholderText('Mensagem') as HTMLTextAreaElement;
    fireEvent.change(campo, { target: { value: '#', selectionStart: 1 } });
    await screen.findByRole('option', { name: /Pão Bom/ });
    fireEvent.keyDown(campo, { key: 'ArrowDown' });
    fireEvent.keyDown(campo, { key: 'Enter' });
    expect(campo.value).toBe('#Auto Peças Silva ');
    expect(onEnviar).not.toHaveBeenCalled();

    fireEvent.change(campo, { target: { value: '#Auto Peças Silva #a', selectionStart: 20 } });
    await screen.findByRole('listbox');
    fireEvent.keyDown(campo, { key: 'Escape' });
    expect(screen.queryByRole('listbox')).toBeNull();
  });

  it('apagar o nome do texto tira o cliente da mensagem', async () => {
    const onEnviar = vi.fn();
    render(<ChatComposer {...props} onEnviar={onEnviar} buscarClientes={clientes} />);
    const campo = screen.getByPlaceholderText('Mensagem') as HTMLTextAreaElement;
    fireEvent.change(campo, { target: { value: '#pao', selectionStart: 4 } });
    fireEvent.mouseDown(await screen.findByRole('option', { name: /Pão Bom/ }));
    fireEvent.change(campo, { target: { value: 'deixa pra lá' } });
    fireEvent.keyDown(campo, { key: 'Enter' });
    expect(onEnviar).toHaveBeenCalledWith('deixa pra lá', null, []);
  });

  it('falha ao carregar os clientes aparece na lista', async () => {
    render(<ChatComposer {...props} buscarClientes={() => Promise.reject(new Error('rede'))} />);
    fireEvent.change(screen.getByPlaceholderText('Mensagem'), { target: { value: '#pa', selectionStart: 3 } });
    await waitFor(() => expect(screen.getByText(/Não foi possível carregar os clientes/)).toBeInTheDocument());
  });

  const grupo = [
    { usuarioId: 1, nome: 'Ana Lima', temFoto: false, inativo: false, papel: 'DONO' },
    { usuarioId: 2, nome: 'Bruno Souza', temFoto: false, inativo: false, papel: 'MEMBRO' },
    { usuarioId: 3, nome: 'Beatriz Ramos', temFoto: false, inativo: false, papel: 'MEMBRO' },
  ];

  it('@ no grupo sugere participantes (sem eu) e a menção vai junto', async () => {
    const onEnviar = vi.fn();
    render(<ChatComposer {...props} euId={1} participantes={grupo} onEnviar={onEnviar} />);
    const campo = screen.getByPlaceholderText('Mensagem') as HTMLTextAreaElement;
    fireEvent.change(campo, { target: { value: 'oi @b', selectionStart: 5 } });
    expect(screen.getByRole('listbox', { name: 'Pessoas' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: /Ana Lima/ })).toBeNull();
    fireEvent.keyDown(campo, { key: 'ArrowDown' });
    fireEvent.keyDown(campo, { key: 'Enter' });
    expect(campo.value).toBe('oi @Beatriz Ramos ');
    fireEvent.change(campo, { target: { value: 'oi @Beatriz Ramos veja' } });
    fireEvent.keyDown(campo, { key: 'Enter' });
    expect(onEnviar).toHaveBeenCalledWith('oi @Beatriz Ramos veja', null, [3]);
  });

  it('@ sem participantes (conversa 1 a 1) não abre lista', () => {
    render(<ChatComposer {...props} euId={1} />);
    const campo = screen.getByPlaceholderText('Mensagem') as HTMLTextAreaElement;
    fireEvent.change(campo, { target: { value: '@b', selectionStart: 2 } });
    expect(screen.queryByRole('listbox')).toBeNull();
  });
});
