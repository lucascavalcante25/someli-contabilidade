# Chat interno

Chat entre os usuários internos do escritório (o portal do cliente não tem acesso). Fica na barra lateral direita em todas as telas; no celular abre em tela cheia.

## Situação

| Fase | O que entrega | Situação |
|------|---------------|----------|
| 1 | Tempo real, presença, status, foto, conversa 1 a 1, ✓/✓✓/azul, digitando, histórico | No ar |
| 2 | Emojis, reações, responder, editar, apagar, encaminhar, busca, grupos livres e por setor | Pronta, falta subir |
| 3 | Anexos (imagens, PDF, arquivos) | A fazer |
| 4 | Cartão de cliente, citação com #, Conversas na ficha, documento da aba Docs | A fazer |
| 5 | Som, título da aba, notificação do navegador, silenciar | A fazer |

Próximo passo anotado (fora do escopo): push com o app fechado.

## Como funciona

- **Tempo real:** STOMP sobre WebSocket em `/ws`. O token JWT vai no frame CONNECT (nunca na URL) e é validado ali (`StompAutenticacaoInterceptor`). Cada usuário só assina a própria fila `/user/queue/chat`. Origens permitidas: as mesmas do CORS (`ALLOWED_ORIGINS`).
- **Broker em memória:** vale para uma única instância da API. Com mais de uma instância, seria preciso um broker externo.
- **Reconexão:** automática, com espera crescente até 15 s. No celular, ao voltar para o app (ou quando a rede volta), reconecta na hora. Depois de reconectar, o front busca o que chegou enquanto a conexão estava fora.
- **Envio:** sempre por REST (`POST /chat/conversas/{id}/mensagens`), com `idEnvio` gerado no navegador: reenviar após falha de rede não duplica a mensagem.

## Nginx (obrigatório em produção)

Sem esta rota o tempo real não funciona: ninguém aparece online e o chat mostra "Sem conexão em tempo real". O deploy automático **não** aplica o nginx; o arquivo `deploy/contabo/nginx/someli-api.conf` só é copiado pelo `setup-vps.sh`. No servidor, a rota precisa existir também no bloco HTTPS criado pelo certbot:

```nginx
location /ws {
    proxy_pass http://127.0.0.1:8081;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_read_timeout 3600s;
    proxy_send_timeout 3600s;
}
```

Conferir: `curl -i --http1.1 -H "Connection: Upgrade" -H "Upgrade: websocket" -H "Sec-WebSocket-Version: 13" -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" https://someli-contabilidade.duckdns.org/ws` deve responder `101`, não `400 Can "Upgrade" only to "WebSocket"`.

## Regras

- **Acesso:** usuário ativo, interno e com a permissão `CHAT_USAR` (todos os perfis internos por padrão; o ADMIN pode retirar). Toda ação confere que a pessoa participa da conversa; mensagem ou conversa inexistente responde igual a conversa alheia (403), para não revelar ids.
- **Presença:** Disponível, Ocupado, Ausente e Invisível, com frase. Ausente automático após `app.chat.ausente-apos-minutos` (padrão 5) sem mexer. Ocupado silencia os sons (fase 5). Quem esconde o visto por último também não vê o dos outros.
- **Limite:** `app.chat.mensagens-por-minuto` (padrão 30) por pessoa; encaminhar conta uma mensagem por conversa de destino.
- **Editar:** só quem enviou, até `app.chat.editar-ate-minutos` (padrão 15) depois do envio. Aparece "editada".
- **Apagar:** só quem enviou, para todos e a qualquer momento. O texto sai do banco e as reações também; fica o aviso "Mensagem apagada".
- **Reações:** uma por pessoa em cada mensagem; o mesmo emoji de novo tira, outro emoji troca. Só emojis (o servidor recusa letras, números e caracteres de HTML).
- **Responder:** só mensagens da mesma conversa. A citação leva até a original.
- **Encaminhar:** até 5 conversas de que a pessoa participa; marca "Encaminhada". Confere tudo antes: ou vai para todas, ou para nenhuma.
- **Busca:** a partir de 2 letras, no texto das mensagens das conversas da pessoa (até 50 resultados, mais novas primeiro). Mensagens apagadas e avisos do sistema ficam de fora. Clicar abre a conversa no ponto da mensagem.
- **Grupos livres:** quem cria é o dono; só o dono renomeia, adiciona e remove. Qualquer um sai; se o último dono sair, quem está há mais tempo vira dono. Quem entra vê o histórico inteiro do grupo. Entradas, saídas e mudanças de nome aparecem como avisos dentro do grupo (não contam como não lidas).
- **Grupos por setor:** criados e mantidos sozinhos, ao subir a API e a cada `app.chat.setores.intervalo-ms` (padrão 10 min). Ninguém renomeia, entra ou sai manualmente. Quem participa vem do perfil:

  | Grupo | Perfis |
  |-------|--------|
  | Fiscal | FISCAL, SUPERVISOR_FISCAL |
  | Departamento Pessoal | DEPARTAMENTO_PESSOAL, SUPERVISOR_DP |
  | Contábil | CONTABIL, CONTADOR |
  | Financeiro | FINANCEIRO |
  | Todos os quatro | ADMIN, SOCIO, GERENTE |

  Desligar: `app.chat.setores.ativo=false`.
- **Usuário desativado:** as mensagens ficam e o nome aparece com "(inativo)".
- **Logs:** nunca registram texto de mensagem, termo de busca, CPF/CNPJ ou nome de arquivo. A conexão recusada registra só o tipo do erro.

## Tempo de guarda

Ainda não há limpeza automática: as mensagens ficam guardadas por tempo indeterminado. A limpeza configurável entra junto com os anexos (fase 3), que são o que mais ocupa espaço; o índice `idx_chat_mensagem_enviada` já existe para ela.

## Endpoints

| Método | Caminho | O quê |
|--------|---------|-------|
| GET | `/chat/usuarios` | Pessoas e presença |
| GET/PUT | `/chat/presenca/me` | Meu status, frase e privacidade |
| GET | `/chat/conversas` | Minhas conversas |
| POST | `/chat/conversas/diretas` | Abrir conversa 1 a 1 |
| GET | `/chat/conversas/{id}/mensagens` | Histórico (`antesDe`, `depoisDe`, `limite`, `aoRedorDe`) |
| POST | `/chat/conversas/{id}/mensagens` | Enviar (`texto`, `idEnvio`, `respostaAId`) |
| POST | `/chat/conversas/{id}/leitura` | Marcar como lida |
| POST | `/chat/mensagens/entregues` | Confirmar entrega |
| POST | `/chat/mensagens/{id}/reacoes` | Reagir |
| PUT | `/chat/mensagens/{id}` | Editar |
| DELETE | `/chat/mensagens/{id}` | Apagar para todos |
| POST | `/chat/mensagens/{id}/encaminhar` | Encaminhar |
| GET | `/chat/busca?q=` | Buscar mensagens (`conversaId` opcional) |
| POST | `/chat/grupos` | Criar grupo |
| PUT | `/chat/grupos/{id}` | Renomear |
| POST | `/chat/grupos/{id}/participantes` | Adicionar |
| DELETE | `/chat/grupos/{id}/participantes/{usuarioId}` | Remover |
| POST | `/chat/grupos/{id}/sair` | Sair |

Eventos na fila do usuário: `MENSAGEM_NOVA`, `MENSAGEM_ATUALIZADA`, `RECIBOS`, `LEITURA`, `DIGITANDO`, `PRESENCA`, `CONVERSA_ATUALIZADA`, `CONVERSA_REMOVIDA`, `CONVERSAS_MUDARAM`.
