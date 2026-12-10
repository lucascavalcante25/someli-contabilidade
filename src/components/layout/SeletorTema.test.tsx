import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { ThemeProvider } from 'next-themes';
import SeletorTema from '@/components/layout/SeletorTema';
import { CHAVE_TEMA } from '@/lib/tema';
import { TooltipProvider } from '@/components/ui/tooltip';

function montar() {
  return render(
    <ThemeProvider attribute="class" defaultTheme="light" enableSystem storageKey={CHAVE_TEMA}>
      <TooltipProvider>
        <SeletorTema />
      </TooltipProvider>
    </ThemeProvider>,
  );
}

describe('SeletorTema', () => {
  afterEach(() => {
    localStorage.clear();
    document.documentElement.className = '';
  });

  it('troca entre claro, escuro e sistema, aplica a classe e guarda a escolha', async () => {
    montar();
    const botao = await screen.findByRole('button', { name: /tema: claro/i });

    act(() => fireEvent.click(botao));
    expect(await screen.findByRole('button', { name: /tema: escuro/i })).toBeTruthy();
    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(localStorage.getItem(CHAVE_TEMA)).toBe('dark');

    act(() => fireEvent.click(screen.getByRole('button', { name: /tema: escuro/i })));
    expect(await screen.findByRole('button', { name: /tema: igual ao sistema/i })).toBeTruthy();
    expect(localStorage.getItem(CHAVE_TEMA)).toBe('system');

    act(() => fireEvent.click(screen.getByRole('button', { name: /tema: igual ao sistema/i })));
    expect(await screen.findByRole('button', { name: /tema: claro/i })).toBeTruthy();
    expect(document.documentElement.classList.contains('dark')).toBe(false);
  });
});
