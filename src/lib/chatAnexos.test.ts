import { describe, expect, it } from 'vitest';
import {
  categoriaDoArquivo,
  escolherFormatoAudio,
  formatarDuracao,
  formatarTamanho,
  nomeDoAudio,
  rotuloAnexo,
  validarArquivo,
} from './chatAnexos';

const arquivo = (nome: string, tamanho = 10, tipo = '') => new File([new Uint8Array(tamanho)], nome, { type: tipo });

describe('chatAnexos', () => {
  it('categoria pelo nome do arquivo', () => {
    expect(categoriaDoArquivo('foto.JPG')).toBe('IMAGEM');
    expect(categoriaDoArquivo('audio.webm')).toBe('AUDIO');
    expect(categoriaDoArquivo('audio.m4a')).toBe('AUDIO');
    expect(categoriaDoArquivo('video.mov')).toBe('VIDEO');
    expect(categoriaDoArquivo('nota.pdf')).toBe('ARQUIVO');
    expect(categoriaDoArquivo('virus.exe')).toBeNull();
    expect(categoriaDoArquivo('sem-extensao')).toBeNull();
  });

  it('valida tipo, tamanho e arquivo vazio antes de enviar', () => {
    expect(validarArquivo(arquivo('nota.pdf'), 25)).toBeNull();
    expect(validarArquivo(arquivo('pagina.html'), 25)).toMatch(/não permitido/);
    expect(validarArquivo(arquivo('vazio.txt', 0), 25)).toMatch(/vazio/);
    expect(validarArquivo(arquivo('grande.zip', 2 * 1024 * 1024 + 1), 2)).toMatch(/2 MB/);
  });

  it('formata tamanho e duração', () => {
    expect(formatarTamanho(900)).toBe('900 B');
    expect(formatarTamanho(1536)).toBe('1,5 KB');
    expect(formatarTamanho(2.5 * 1024 * 1024)).toBe('2,5 MB');
    expect(formatarDuracao(0)).toBe('0:00');
    expect(formatarDuracao(9.4)).toBe('0:09');
    expect(formatarDuracao(75)).toBe('1:15');
    expect(formatarDuracao(Number.NaN)).toBe('0:00');
  });

  it('nome do áudio gravado segue o formato do navegador', () => {
    expect(nomeDoAudio('audio/webm;codecs=opus')).toBe('audio.webm');
    expect(nomeDoAudio('audio/mp4')).toBe('audio.m4a');
    expect(nomeDoAudio('audio/ogg;codecs=opus')).toBe('audio.ogg');
  });

  it('escolhe o primeiro formato de gravação que o navegador aceita', () => {
    expect(escolherFormatoAudio((t) => t === 'audio/mp4')).toBe('audio/mp4');
    expect(escolherFormatoAudio(() => true)).toBe('audio/webm;codecs=opus');
    expect(escolherFormatoAudio(() => false)).toBe('');
  });

  it('rótulo curto para a lista de conversas', () => {
    const base = { id: 1, nome: 'nota.pdf', tipo: 'application/pdf', tamanho: 1, largura: null, altura: null, temMiniatura: false };
    expect(rotuloAnexo({ ...base, categoria: 'IMAGEM', duracaoSegundos: null })).toBe('📷 Foto');
    expect(rotuloAnexo({ ...base, categoria: 'AUDIO', duracaoSegundos: 12 })).toBe('🎤 Áudio (0:12)');
    expect(rotuloAnexo({ ...base, categoria: 'VIDEO', duracaoSegundos: null })).toBe('🎬 Vídeo');
    expect(rotuloAnexo({ ...base, categoria: 'ARQUIVO', duracaoSegundos: null })).toBe('📄 nota.pdf');
    expect(rotuloAnexo(null)).toBe('📎 Arquivo não disponível');
  });
});
