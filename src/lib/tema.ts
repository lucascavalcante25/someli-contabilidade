/** Chave do localStorage com a escolha de tema (também lida no index.html antes de pintar a tela). */
export const CHAVE_TEMA = 'someli-tema';

export type Tema = 'light' | 'dark' | 'system';

export const ROTULO_TEMA: Record<Tema, string> = {
  light: 'Claro',
  dark: 'Escuro',
  system: 'Igual ao sistema',
};

/** Ordem do botão: claro → escuro → igual ao sistema → claro. */
export function proximoTema(atual: string | undefined): Tema {
  if (atual === 'light') return 'dark';
  if (atual === 'dark') return 'system';
  return 'light';
}
