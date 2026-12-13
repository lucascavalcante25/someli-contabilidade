import { Client, ReconnectionTimeMode } from '@stomp/stompjs';

export type EstadoConexao = 'conectando' | 'conectado' | 'desconectado';

export interface EventoChat {
  tipo:
    | 'MENSAGEM_NOVA'
    | 'MENSAGEM_ATUALIZADA'
    | 'RECIBOS'
    | 'LEITURA'
    | 'DIGITANDO'
    | 'PRESENCA'
    | 'CONVERSA_ATUALIZADA'
    | 'CONVERSA_REMOVIDA'
    | 'CONVERSAS_MUDARAM'
    | 'MENSAGEM_FIXADA'
    | 'CONVERSA_LIMPA'
    | 'PREFERENCIAS';
  dados: unknown;
}

interface Opcoes {
  url: string;
  token: () => string | null;
  onEvento: (e: EventoChat) => void;
  onEstado: (e: EstadoConexao) => void;
  /** Chamado a cada reconexão (não na primeira): buscar o que chegou enquanto a conexão caiu. */
  onReconectou: () => void;
}

/**
 * Conexão STOMP do chat. O token vai no frame CONNECT (nunca na URL) e é lido de novo a cada tentativa.
 * Reconecta sozinho, com espera crescente até 15 s.
 */
export function criarChatSocket(o: Opcoes) {
  let jaConectou = false;
  const client = new Client({
    brokerURL: o.url,
    reconnectDelay: 2000,
    reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
    maxReconnectDelay: 15_000,
    heartbeatIncoming: 10_000,
    heartbeatOutgoing: 10_000,
    beforeConnect: async () => {
      const t = o.token();
      if (!t) {
        await client.deactivate();
        return;
      }
      client.connectHeaders = { Authorization: `Bearer ${t}` };
      o.onEstado('conectando');
    },
    onConnect: () => {
      client.subscribe('/user/queue/chat', (m) => {
        try {
          o.onEvento(JSON.parse(m.body) as EventoChat);
        } catch {
          /* evento malformado: ignora */
        }
      });
      o.onEstado('conectado');
      if (jaConectou) o.onReconectou();
      jaConectou = true;
    },
    onWebSocketClose: () => o.onEstado('desconectado'),
    onStompError: () => o.onEstado('desconectado'),
  });

  const publicar = (destino: string, corpo: unknown) => {
    if (client.connected) client.publish({ destination: destino, body: JSON.stringify(corpo) });
  };

  return {
    ativar: () => client.activate(),
    desativar: () => client.deactivate(),
    conectado: () => client.connected,
    /** Celular voltando do segundo plano ou rede voltando: tenta já, sem esperar o intervalo de nova tentativa. */
    reconectarJa: async () => {
      if (client.connected) return;
      await client.deactivate();
      client.activate();
    },
    digitando: (conversaId: number) => publicar('/app/chat.digitando', { conversaId }),
    entregue: (mensagemIds: number[]) => publicar('/app/chat.entregue', { mensagemIds }),
    atividade: (ativo: boolean) => publicar('/app/presenca.atividade', { ativo }),
  };
}

export type ChatSocket = ReturnType<typeof criarChatSocket>;
