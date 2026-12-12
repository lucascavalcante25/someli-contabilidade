import { useState } from 'react';
import { toast } from 'sonner';
import { Crown, Loader2, LogOut, UserMinus, UserPlus } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { useAuth } from '@/contexts/AuthContext';
import { useChat } from '@/contexts/ChatContext';
import { chatApi, classificarErroChat, nomeExibido } from '@/lib/chat';
import { souDono, type ChatConversa } from '@/lib/chatEstado';
import ChatAvatar from './ChatAvatar';
import ChatSeletorPessoas from './ChatSeletorPessoas';

/** Participantes do grupo; o dono renomeia, adiciona e remove. Grupo de setor só mostra quem está. */
export default function ChatGrupoInfo({ conversa, aberto, onFechar }: { conversa: ChatConversa; aberto: boolean; onFechar: () => void }) {
  const { user } = useAuth();
  const { usuarios, aplicarConversa, removerConversa } = useChat();
  const dono = souDono(conversa, user?.id);
  const [nome, setNome] = useState(conversa.nome ?? '');
  const [adicionando, setAdicionando] = useState(false);
  const [novos, setNovos] = useState<number[]>([]);
  const [ocupado, setOcupado] = useState(false);
  const [confirmarSaida, setConfirmarSaida] = useState(false);

  const executar = async (acao: () => Promise<void>) => {
    setOcupado(true);
    try {
      await acao();
    } catch (e) {
      toast.error(classificarErroChat(e).mensagem);
    } finally {
      setOcupado(false);
    }
  };

  const foraDoGrupo = usuarios.filter((u) => !conversa.participantes.some((p) => p.usuarioId === u.id));

  return (
    <>
      {/* Enquanto a confirmação de saída está aberta, esta janela sai da frente (duas janelas empilhadas confundem). */}
      <Dialog open={aberto && !confirmarSaida} onOpenChange={(a) => !a && onFechar()}>
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>{conversa.nome ?? 'Grupo'}</DialogTitle>
            <DialogDescription>
              {conversa.setor
                ? 'Grupo do setor: quem participa vem do perfil de cada pessoa e é atualizado sozinho.'
                : `${conversa.participantes.length} participantes`}
            </DialogDescription>
          </DialogHeader>

          {dono && (
            <form
              className="flex gap-2"
              onSubmit={(e) => {
                e.preventDefault();
                void executar(async () => {
                  aplicarConversa(await chatApi.renomearGrupo(conversa.id, nome.trim()));
                  toast.success('Nome do grupo alterado');
                });
              }}
            >
              <Input value={nome} maxLength={80} onChange={(e) => setNome(e.target.value)} aria-label="Nome do grupo" />
              <Button type="submit" variant="outline" disabled={ocupado || !nome.trim() || nome.trim() === conversa.nome}>Salvar</Button>
            </form>
          )}

          {adicionando ? (
            <div className="space-y-2">
              <ChatSeletorPessoas pessoas={foraDoGrupo} selecionadas={novos} onMudar={setNovos} vazio="Todos já estão no grupo." />
              <div className="flex justify-end gap-2">
                <Button variant="outline" onClick={() => { setAdicionando(false); setNovos([]); }}>Cancelar</Button>
                <Button
                  disabled={ocupado || novos.length === 0}
                  onClick={() => void executar(async () => {
                    aplicarConversa(await chatApi.adicionarAoGrupo(conversa.id, novos));
                    setAdicionando(false);
                    setNovos([]);
                  })}
                >
                  {ocupado && <Loader2 size={14} className="mr-1 animate-spin" />} Adicionar
                </Button>
              </div>
            </div>
          ) : (
            <>
              {dono && (
                <Button variant="outline" size="sm" onClick={() => setAdicionando(true)} className="justify-self-start">
                  <UserPlus size={14} className="mr-1" /> Adicionar pessoas
                </Button>
              )}
              <ul className="max-h-72 overflow-y-auto rounded-md border">
                {conversa.participantes.map((p) => (
                  <li key={p.usuarioId} className="flex items-center gap-3 px-3 py-2">
                    <ChatAvatar usuarioId={p.usuarioId} nome={p.nome} temFoto={p.temFoto} tamanho="sm" />
                    <span className="min-w-0 flex-1 truncate text-sm">
                      {p.usuarioId === user?.id ? 'Você' : nomeExibido(p.nome, p.inativo)}
                    </span>
                    {p.papel === 'DONO' && (
                      <span className="flex items-center gap-1 text-[11px] text-muted-foreground"><Crown size={12} /> Dono</span>
                    )}
                    {dono && p.usuarioId !== user?.id && (
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-8 w-8"
                        disabled={ocupado}
                        aria-label={`Remover ${p.nome} do grupo`}
                        onClick={() => void executar(async () => {
                          aplicarConversa(await chatApi.removerDoGrupo(conversa.id, p.usuarioId));
                        })}
                      >
                        <UserMinus size={15} />
                      </Button>
                    )}
                  </li>
                ))}
              </ul>
            </>
          )}

          {!conversa.setor && (
            <Button variant="ghost" className="justify-self-start text-destructive hover:text-destructive" onClick={() => setConfirmarSaida(true)}>
              <LogOut size={14} className="mr-1" /> Sair do grupo
            </Button>
          )}
        </DialogContent>
      </Dialog>

      <AlertDialog open={confirmarSaida} onOpenChange={setConfirmarSaida}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Sair do grupo?</AlertDialogTitle>
            <AlertDialogDescription>Você deixa de receber as mensagens. Para voltar, o dono precisa adicionar você de novo.</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              onClick={() => void executar(async () => {
                await chatApi.sairDoGrupo(conversa.id);
                onFechar();
                removerConversa(conversa.id);
              })}
            >
              Sair
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
