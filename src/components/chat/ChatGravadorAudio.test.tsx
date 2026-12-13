import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ChatGravadorAudio from './ChatGravadorAudio';

class GravadorFalso {
  static isTypeSupported = (t: string) => t.startsWith('audio/webm');
  static ultimo: GravadorFalso | null = null;
  state = 'inactive';
  mimeType: string;
  ondataavailable: ((e: { data: Blob }) => void) | null = null;
  onstop: (() => void) | null = null;
  constructor(_s: MediaStream, op: { mimeType: string }) {
    this.mimeType = op.mimeType;
    GravadorFalso.ultimo = this;
  }
  start() { this.state = 'recording'; }
  stop() {
    this.state = 'inactive';
    this.ondataavailable?.({ data: new Blob(['abc'], { type: this.mimeType }) });
    this.onstop?.();
  }
}

const trilha = { stop: vi.fn() };

describe('ChatGravadorAudio', () => {
  beforeEach(() => {
    vi.stubGlobal('MediaRecorder', GravadorFalso);
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      value: { getUserMedia: vi.fn(() => Promise.resolve({ getTracks: () => [trilha] })) },
    });
    URL.createObjectURL = vi.fn(() => 'blob:audio');
    URL.revokeObjectURL = vi.fn();
  });
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('grava, mostra o tempo, deixa ouvir e envia com a duração', async () => {
    const onEnviar = vi.fn();
    render(<ChatGravadorAudio onEnviar={onEnviar} onFechar={vi.fn()} onErro={vi.fn()} />);
    await screen.findByText(/Gravando/);
    // Relógio controlado: 3,2 s depois do início, sem depender do tempo real que passa no teste.
    const agora = Date.now();
    vi.spyOn(Date, 'now').mockReturnValue(agora + 3200);
    expect(await screen.findByText('0:03')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Parar e ouvir' }));
    expect(await screen.findByRole('button', { name: 'Tocar áudio' })).toBeInTheDocument();
    expect(trilha.stop).toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Enviar áudio' }));
    const [arquivo, duracao] = onEnviar.mock.calls[0];
    expect(arquivo).toBeInstanceOf(File);
    expect(arquivo.name).toBe('audio.webm');
    expect(duracao).toBe(3);
  });

  it('descartar não envia nada', async () => {
    const onEnviar = vi.fn();
    const onFechar = vi.fn();
    render(<ChatGravadorAudio onEnviar={onEnviar} onFechar={onFechar} onErro={vi.fn()} />);
    await screen.findByText(/Gravando/);
    fireEvent.click(screen.getByRole('button', { name: 'Descartar áudio' }));
    expect(onFechar).toHaveBeenCalled();
    expect(onEnviar).not.toHaveBeenCalled();
  });

  it('microfone negado explica como liberar', async () => {
    const onErro = vi.fn();
    const negado = Object.assign(new Error('x'), { name: 'NotAllowedError' });
    (navigator.mediaDevices.getUserMedia as ReturnType<typeof vi.fn>).mockRejectedValueOnce(negado);
    render(<ChatGravadorAudio onEnviar={vi.fn()} onFechar={vi.fn()} onErro={onErro} />);
    await waitFor(() => expect(onErro).toHaveBeenCalledWith(expect.stringMatching(/Permita o uso do microfone/)));
  });

  it('navegador sem gravação avisa', async () => {
    Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: undefined });
    const onErro = vi.fn();
    render(<ChatGravadorAudio onEnviar={vi.fn()} onFechar={vi.fn()} onErro={onErro} />);
    await waitFor(() => expect(onErro).toHaveBeenCalledWith(expect.stringMatching(/não consegue gravar/)));
  });
});
