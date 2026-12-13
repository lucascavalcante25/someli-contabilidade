import { useEffect, useMemo, useState } from 'react';
import { FileText, Mic, Video, X } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import { Label } from '@/components/ui/label';
import { categoriaDoArquivo, formatarTamanho, validarArquivo } from '@/lib/chatAnexos';

interface Props {
  /** Vazio fecha a janela. */
  arquivos: File[];
  onEnviar: (validos: File[], legenda: string) => void;
  onFechar: () => void;
}

/** Prévia antes de enviar: o que vai, o que não pode ir (tipo ou tamanho) e a legenda (vai no primeiro arquivo). */
export default function ChatAnexosPrevia({ arquivos, onEnviar, onFechar }: Props) {
  const [lista, setLista] = useState<File[]>(arquivos);
  const [legenda, setLegenda] = useState('');

  useEffect(() => {
    setLista(arquivos);
    setLegenda('');
  }, [arquivos]);

  const itens = useMemo(() => lista.map((f) => ({
    arquivo: f,
    erro: validarArquivo(f),
    categoria: categoriaDoArquivo(f.name),
    url: categoriaDoArquivo(f.name) === 'IMAGEM' ? URL.createObjectURL(f) : null,
  })), [lista]);

  useEffect(() => () => itens.forEach((i) => i.url && URL.revokeObjectURL(i.url)), [itens]);

  const validos = itens.filter((i) => !i.erro).map((i) => i.arquivo);
  const rotulo = `Enviar ${validos.length} ${validos.length === 1 ? 'arquivo' : 'arquivos'}`;

  return (
    <Dialog open={arquivos.length > 0} onOpenChange={(a) => !a && onFechar()}>
      <DialogContent className="flex max-h-[90dvh] max-w-md flex-col">
        <DialogHeader>
          <DialogTitle>Enviar arquivos</DialogTitle>
          <DialogDescription>Confira antes de enviar. Cada arquivo vai como uma mensagem.</DialogDescription>
        </DialogHeader>
        <ul className="min-h-0 flex-1 space-y-2 overflow-y-auto">
          {itens.map((i, n) => (
            <li key={`${i.arquivo.name}-${n}`} className="flex items-center gap-2 rounded-md border p-2">
              {i.url ? (
                <img src={i.url} alt={i.arquivo.name} className="h-12 w-12 shrink-0 rounded object-cover" />
              ) : (
                <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded bg-muted text-primary">
                  {i.categoria === 'AUDIO' ? <Mic size={20} /> : i.categoria === 'VIDEO' ? <Video size={20} /> : <FileText size={20} />}
                </span>
              )}
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-medium">{i.arquivo.name}</span>
                {i.erro ? (
                  <span className="block text-xs text-destructive">{i.erro}</span>
                ) : (
                  <span className="block text-xs text-muted-foreground">{formatarTamanho(i.arquivo.size)}</span>
                )}
              </span>
              <Button type="button" variant="ghost" size="icon" className="h-8 w-8 shrink-0"
                onClick={() => setLista((l) => l.filter((_, k) => k !== n))} aria-label={`Tirar ${i.arquivo.name}`}>
                <X size={16} />
              </Button>
            </li>
          ))}
        </ul>
        <div className="space-y-1">
          <Label htmlFor="chat-legenda">Legenda</Label>
          <Textarea id="chat-legenda" value={legenda} maxLength={4000} rows={2} placeholder="Opcional"
            onChange={(e) => setLegenda(e.target.value)} className="min-h-[60px]" />
        </div>
        <DialogFooter className="gap-2">
          <Button type="button" variant="outline" onClick={onFechar}>Cancelar</Button>
          <Button type="button" disabled={validos.length === 0} onClick={() => onEnviar(validos, legenda.trim())}>{rotulo}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
