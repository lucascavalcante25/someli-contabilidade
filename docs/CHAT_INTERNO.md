# Chat interno

Chat entre os usuários internos do escritório (o portal do cliente não tem acesso). Fica na barra lateral direita em todas as telas; no celular abre em tela cheia.

## Situação

| Fase | O que entrega | Situação |
|------|---------------|----------|
| 1 | Tempo real, presença, status, foto, conversa 1 a 1, ✓/✓✓/azul, digitando, histórico | No ar |
| 2 | Emojis, reações, responder, editar, apagar, encaminhar, busca, grupos livres e por setor | No ar |
| 3 | Anexos (fotos, vídeos, PDF, arquivos), áudio gravado, câmera, galeria, visualizador, tempo de guarda | Pronta, falta subir |
| 4 | Cartão de cliente, citação com #, Conversas na ficha, documento da aba Docs | Pronta, falta subir |
| 5 | Som, título da aba, notificação do navegador, silenciar, menções com @, fixar/arquivar conversa, fixar e favoritar mensagem, prévia de link | Pronta, falta subir |

Migrations: V43 (fase 1), V44 (fase 3), V45 (fase 5) e V46 (limpar e apagar conversa). A fase 4 usa colunas que a V43 já criou.

Fora do escopo: ligação de voz e vídeo, status (stories), localização, contatos e mensagens temporárias. Próximo passo anotado: push com o app fechado.

## Como funciona

- **Tempo real:** STOMP sobre WebSocket em `/ws`. O token JWT vai no frame CONNECT (nunca na URL) e é validado ali (`StompAutenticacaoInterceptor`). Cada usuário só assina a própria fila `/user/queue/chat`. Origens permitidas: as mesmas do CORS (`ALLOWED_ORIGINS`).
- **Broker em memória:** vale para uma única instância da API. Com mais de uma instância, seria preciso um broker externo.
- **Reconexão:** automática, com espera crescente até 15 s. No celular, ao voltar para o app (ou quando a rede volta), reconecta na hora. Depois de reconectar, o front busca o que chegou enquanto a conexão estava fora.
- **Envio:** sempre por REST (`POST /chat/conversas/{id}/mensagens`), com `idEnvio` gerado no navegador: reenviar após falha de rede não duplica a mensagem.

## Nginx (obrigatório em produção)

Desde a fase 3 nada mudou no nginx: os anexos (até 25 MB) cabem no `client_max_body_size 55m` e a prévia de link é uma chamada de saída da API.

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
- **Anexos:** clipe, câmera (no celular), colar imagem (Ctrl+V) ou arrastar para a conversa. Antes de enviar aparece a prévia, com legenda opcional; cada arquivo vai como uma mensagem. Tipos aceitos: imagens (JPG, PNG, GIF, WEBP; o iPhone converte a foto da câmera para JPG), áudio, vídeo MP4/MOV, PDF, planilhas, documentos, apresentações, XML, CSV, TXT, OFX e ZIP. O servidor confere a extensão **e** o conteúdo (assinatura do arquivo); o que não bate é recusado. Limite: `app.chat.anexos.tamanho-maximo-mb` (padrão 25; o nginx aceita até 55). O nome guardado em disco é gerado pelo servidor (`{upload}/chat/{conversa}/{uuid}.ext`); o nome original só aparece limpo no download. Fotos ganham miniatura de 480 px.
- **Download:** só quem participa da conversa, sempre com o token (o navegador baixa e mostra do próprio blob). Respostas com `nosniff` e `Content-Security-Policy: sandbox`, para um arquivo nunca rodar como página.
- **Áudio:** botão do microfone com o campo vazio. Grava até 5 min, mostra o tempo, deixa descartar ou ouvir antes de enviar. Tocador com 1x, 1,5x e 2x. O microfone exige HTTPS (ou localhost); se a permissão for negada, a tela explica como liberar.
- **Apagar ou encaminhar anexo:** apagar remove o arquivo do disco depois de gravar no banco. Encaminhar faz uma cópia própria do arquivo na conversa de destino.
- **Galeria:** botão "Mídia e arquivos" no topo da conversa, com abas Mídia, Áudios e Arquivos (até 300 itens).
- **Cliente com # (fase 4):** ao digitar `#` aparecem os clientes da alçada de quem escreve. A mensagem leva um cartão só com o nome do cliente, que abre a ficha. Citar, ver as "Conversas" da ficha e enviar um documento da aba Docs exigem alçada sobre o cliente (`requireCompanyAccess`). Quem recebe vê o cartão mesmo sem alçada, mas a ficha só abre com ela. Encaminhar mantém o cliente. Cliente excluído do cadastro: o cartão some.
- **Conversas na ficha (fase 4):** no Resumo do cliente, as últimas 50 mensagens que citam o cliente, só das conversas de que a pessoa participa.
- **Documento da aba Docs (fase 4):** "Enviar no chat" copia o arquivo para a conversa escolhida, com o cliente ligado. Valem o limite de tamanho e a checagem de tipo dos anexos.
- **Avisos (fase 5):** contador de não lidas no título da aba ("(3) SOMELI Contabilidade"), som curto gerado no navegador e notificação do navegador quando o Someli está em outra aba. A permissão de notificação é pedida no menu de status (precisa de um clique). Ocupado e "Som de nova mensagem" desligado só tiram o som. No Android Chrome a notificação de página não aparece sem service worker; ficam o contador e o som.
- **Silenciar (fase 5):** por 8 horas, 1 semana ou sempre; vale só para quem silenciou. Conversa silenciada não toca nem notifica, a não ser que mencionem a pessoa. O contador da conversa fica cinza.
- **Menções com @ (fase 5):** em grupo, `@` sugere os participantes ativos. Só ficam as menções de quem participa da conversa (o servidor descarta o resto e a própria pessoa). O nome aparece destacado; quem foi mencionado vê um @ na lista.
- **Fixar e arquivar conversa (fase 5):** cada pessoa fixa até 3 conversas no topo da própria lista. Arquivar tira a conversa da lista principal e a põe em "Arquivadas"; ela continua recebendo mensagens e aparece na busca.
- **Mensagem fixada (fase 5):** uma por conversa, para todos os participantes. Qualquer participante fixa ou desafixa. Mensagem apagada sai do topo.
- **Favoritas (fase 5):** estrela em qualquer mensagem; só quem marcou vê. Lista em "Favoritas", com até 200 mensagens das conversas de que a pessoa ainda participa.
- **Prévia de link (fase 5):** o servidor busca título, descrição e nome do site do primeiro link da mensagem; o navegador não fala com o site e nenhuma imagem de terceiros é carregada. Contra SSRF: só http/https nas portas 80 e 443, sem usuário na URL, todo endereço resolvido precisa ser público (rede interna, loopback, link-local, CGNAT e metadados de nuvem são recusados), cada redirecionamento é conferido de novo (até 3), lê no máximo 256 KB em até 4 s. Limite de `app.chat.previas-por-minuto` (padrão 20) por pessoa e cache de 500 links. Risco que sobra: um DNS que troca de endereço entre a checagem e a conexão (DNS rebinding); o impacto fica limitado a ler o título de uma página.
- **Limpar e apagar conversa:** valem só para quem pede; nada é excluído do banco e os outros participantes continuam vendo tudo (o histórico fica no arquivo do chat, para o administrador). "Limpar" esconde as mensagens até a última e mantém a conversa na lista. "Apagar" também tira a conversa da lista e desfaz fixar e arquivar; se chegar mensagem nova, ela volta mostrando só o que veio depois. O escondido some também da busca, das favoritas, da galeria, da mensagem fixada e das "Conversas" da ficha do cliente, e para de contar como não lido. Pedem confirmação. Abrir de novo uma conversa 1 a 1 apagada a traz de volta, vazia.
- **Usuário desativado:** as mensagens ficam e o nome aparece com "(inativo)".
- **Logs:** nunca registram texto de mensagem, termo de busca, CPF/CNPJ ou nome de arquivo. A conexão recusada registra só o tipo do erro.

## Arquivo do chat (só administrador)

Tela **Arquivo do chat** (`/arquivo-chat`), liberada pela permissão sensível `CHAT_ARQUIVO_VER`, que a V46 dá só ao perfil ADMIN. Mostra todas as conversas do escritório, somente leitura, sem nenhum filtro de limpeza, e guarda na tabela `chat_historico`:

- o texto anterior de cada edição;
- o texto de mensagem apagada para todos (a conversa continua mostrando só "Mensagem apagada");
- o arquivo de mensagem apagada: sai da conversa e da galeria, mas continua no disco (só a miniatura é apagada) e o administrador baixa pelo histórico;
- quem limpou ou apagou a conversa para si, quando e até qual mensagem.

Abrir uma conversa ou baixar um arquivo grava `CHAT_ARQUIVO_CONSULTAR` ou `CHAT_ARQUIVO_BAIXAR` no `audit_log`. Os arquivos do administrador saem sempre como download (`no-store`). Os diálogos de limpar e apagar avisam a equipe que o histórico fica guardado no arquivo do escritório.

O tempo de guarda abaixo, quando ligado, apaga as mensagens antigas também para o administrador; os registros de `chat_historico` e os arquivos de mensagens apagadas ficam.

## Tempo de guarda

Limpeza automática todo dia às 3h30 (`app.chat.retencao.cron`, horário de Brasília), desligada por padrão (0 = guardar para sempre):

| Variável | O quê |
|----------|-------|
| `CHAT_RETENCAO_ANEXOS_DIAS` | Apaga os arquivos mais antigos que N dias. A mensagem fica, com o aviso "Arquivo não disponível". |
| `CHAT_RETENCAO_MENSAGENS_DIAS` | Apaga as mensagens (e os anexos delas) mais antigas que N dias. |
| `CHAT_ANEXO_MAX_MB` | Tamanho máximo de cada arquivo (padrão 25). |

O log da limpeza registra só quantidades.

## Endpoints

| Método | Caminho | O quê |
|--------|---------|-------|
| GET | `/chat/usuarios` | Pessoas e presença |
| GET/PUT | `/chat/presenca/me` | Meu status, frase e privacidade |
| GET | `/chat/conversas` | Minhas conversas |
| POST | `/chat/conversas/diretas` | Abrir conversa 1 a 1 |
| GET | `/chat/conversas/{id}/mensagens` | Histórico (`antesDe`, `depoisDe`, `limite`, `aoRedorDe`) |
| POST | `/chat/conversas/{id}/mensagens` | Enviar (`texto`, `idEnvio`, `respostaAId`, `clienteId`, `mencoes`) |
| PUT | `/chat/conversas/{id}/preferencias` | Silenciar (`OITO_HORAS`, `UMA_SEMANA`, `SEMPRE`, `NAO`), fixar e arquivar, só para mim |
| POST | `/chat/conversas/{id}/limpar` | Limpar conversa, só para mim (204) |
| POST | `/chat/conversas/{id}/apagar` | Apagar conversa, só para mim (204) |
| GET | `/admin/chat/conversas` | Arquivo: todas as conversas (`busca`), só `CHAT_ARQUIVO_VER` |
| GET | `/admin/chat/conversas/{id}` | Arquivo: histórico completo (`antesDe`), auditado |
| GET | `/admin/chat/anexos/{id}` | Arquivo: baixar anexo da conversa, auditado |
| GET | `/admin/chat/historico/{id}/arquivo` | Arquivo: baixar arquivo de mensagem apagada, auditado |
| PUT | `/chat/conversas/{id}/mensagem-fixada` | Fixar mensagem no topo (`mensagemId`; nulo desafixa) |
| POST | `/chat/conversas/{id}/documentos` | Enviar documento da aba Docs (`documentoId`, `idEnvio`, `legenda`) |
| GET | `/chat/clientes/{clienteId}/mensagens` | "Conversas" da ficha do cliente |
| POST | `/chat/mensagens/{id}/favorita` | Marcar ou desmarcar como favorita |
| GET | `/chat/favoritas` | Minhas favoritas (`/chat/favoritas/ids` só os ids) |
| GET | `/chat/previa-link?url=` | Prévia do link (204 quando não há) |
| POST | `/chat/conversas/{id}/leitura` | Marcar como lida |
| POST | `/chat/conversas/{id}/anexos` | Enviar arquivo (multipart: `arquivo`, `idEnvio`, `legenda`, `respostaAId`, `duracaoSegundos`) |
| GET | `/chat/conversas/{id}/anexos` | Galeria da conversa |
| GET | `/chat/anexos/{id}` | Baixar (`miniatura=true` para a miniatura) |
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

Eventos na fila do usuário: `MENSAGEM_NOVA`, `MENSAGEM_ATUALIZADA`, `RECIBOS`, `LEITURA`, `DIGITANDO`, `PRESENCA`, `CONVERSA_ATUALIZADA`, `CONVERSA_REMOVIDA`, `CONVERSAS_MUDARAM`, `MENSAGEM_FIXADA` (todos da conversa), `CONVERSA_LIMPA` e `PREFERENCIAS` (só os outros aparelhos da mesma pessoa).
