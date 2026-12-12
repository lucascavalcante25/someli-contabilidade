import { useMemo, useState } from 'react';
import { Search } from 'lucide-react';
import { Input } from '@/components/ui/input';
import { Checkbox } from '@/components/ui/checkbox';
import type { ChatUsuario } from '@/lib/chat';
import ChatAvatar from './ChatAvatar';

function normalizar(s: string) {
  return s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

interface Props {
  pessoas: ChatUsuario[];
  selecionadas: number[];
  onMudar: (ids: number[]) => void;
  vazio?: string;
}

/** Lista de pessoas com busca e caixa de seleção (novo grupo, adicionar ao grupo). */
export default function ChatSeletorPessoas({ pessoas, selecionadas, onMudar, vazio = 'Ninguém para escolher.' }: Props) {
  const [busca, setBusca] = useState('');
  const termo = normalizar(busca.trim());
  const lista = useMemo(() => (termo ? pessoas.filter((p) => normalizar(p.nome).includes(termo)) : pessoas), [pessoas, termo]);
  const alternar = (id: number) =>
    onMudar(selecionadas.includes(id) ? selecionadas.filter((x) => x !== id) : [...selecionadas, id]);

  return (
    <div className="space-y-2">
      <div className="relative">
        <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-muted-foreground" />
        <Input value={busca} onChange={(e) => setBusca(e.target.value)} placeholder="Buscar por nome" className="h-9 pl-8" aria-label="Buscar pessoas" />
      </div>
      <ul className="max-h-64 overflow-y-auto rounded-md border">
        {lista.length === 0 ? (
          <li className="p-4 text-center text-sm text-muted-foreground">{termo ? 'Ninguém com esse nome.' : vazio}</li>
        ) : (
          lista.map((p) => (
            <li key={p.id}>
              <label className="flex cursor-pointer items-center gap-3 px-3 py-2 hover:bg-muted">
                <Checkbox checked={selecionadas.includes(p.id)} onCheckedChange={() => alternar(p.id)} aria-label={`Escolher ${p.nome}`} />
                <ChatAvatar usuarioId={p.id} nome={p.nome} temFoto={p.temFoto} tamanho="sm" />
                <span className="min-w-0 flex-1 truncate text-sm">{p.nome}</span>
              </label>
            </li>
          ))
        )}
      </ul>
    </div>
  );
}
