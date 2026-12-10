import { useEffect, useState } from 'react';
import { Monitor, Moon, Sun } from 'lucide-react';
import { useTheme } from 'next-themes';
import HintTooltip from '@/components/shared/HintTooltip';
import { proximoTema, ROTULO_TEMA, type Tema } from '@/lib/tema';

const ICONE = { light: Sun, dark: Moon, system: Monitor } as const;

/** Botão do cabeçalho: um clique alterna claro → escuro → igual ao sistema. */
export default function SeletorTema() {
  const { theme, setTheme } = useTheme();
  const [montado, setMontado] = useState(false);
  useEffect(() => setMontado(true), []);

  const atual: Tema = theme === 'dark' || theme === 'system' ? theme : 'light';
  const Icone = ICONE[atual];
  const proximo = proximoTema(atual);
  const rotulo = `Tema: ${ROTULO_TEMA[atual]}`;

  return (
    <HintTooltip content={`${rotulo}. Clique para ${ROTULO_TEMA[proximo].toLowerCase()}.`}>
      <button
        type="button"
        onClick={() => setTheme(proximo)}
        className="p-2 rounded-md text-sidebar-foreground hover:text-sidebar-primary hover:bg-sidebar-accent/50 transition-colors"
        aria-label={rotulo}
        disabled={!montado}
      >
        <Icone size={18} />
      </button>
    </HintTooltip>
  );
}
