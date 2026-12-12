import { useState } from 'react';
import { toast } from 'sonner';
import { Loader2 } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { useChat } from '@/contexts/ChatContext';
import { chatApi, classificarErroChat } from '@/lib/chat';
import ChatSeletorPessoas from './ChatSeletorPessoas';

export default function ChatNovoGrupoDialog({ aberto, onFechar }: { aberto: boolean; onFechar: () => void }) {
  const { usuarios, aplicarConversa, abrirConversa } = useChat();
  const [nome, setNome] = useState('');
  const [ids, setIds] = useState<number[]>([]);
  const [salvando, setSalvando] = useState(false);

  const fechar = () => {
    setNome('');
    setIds([]);
    onFechar();
  };

  const criar = async () => {
    setSalvando(true);
    try {
      const grupo = await chatApi.criarGrupo(nome.trim(), ids);
      aplicarConversa(grupo);
      fechar();
      abrirConversa(grupo.id);
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    } finally {
      setSalvando(false);
    }
  };

  return (
    <Dialog open={aberto} onOpenChange={(a) => !a && fechar()}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>Novo grupo</DialogTitle>
          <DialogDescription>Você será o dono do grupo e poderá adicionar ou remover pessoas depois.</DialogDescription>
        </DialogHeader>
        <div className="space-y-3">
          <div className="space-y-1">
            <Label htmlFor="chat-grupo-nome">Nome do grupo</Label>
            <Input id="chat-grupo-nome" value={nome} maxLength={80} onChange={(e) => setNome(e.target.value)} placeholder="Ex.: Fechamento de dezembro" />
          </div>
          <ChatSeletorPessoas pessoas={usuarios} selecionadas={ids} onMudar={setIds} vazio="Nenhum outro usuário ativo." />
          <p className="text-xs text-muted-foreground">{ids.length} pessoa(s) escolhida(s)</p>
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={fechar}>Cancelar</Button>
          <Button onClick={() => void criar()} disabled={salvando || !nome.trim() || ids.length === 0}>
            {salvando && <Loader2 size={14} className="mr-1 animate-spin" />} Criar grupo
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
