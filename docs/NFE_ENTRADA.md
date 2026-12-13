# NF-e de entrada (SEFAZ, sem ciência)

Busca na SEFAZ as NF-e em que o cliente é destinatário e mostra o resumo na ficha do cliente, aba **Notas → NF-e de entrada**.

## Regra principal: nenhuma manifestação

O Someli **nunca** envia evento de manifestação (ciência, confirmação, desconhecimento ou operação não realizada). Foi pedido da Karol: a ciência dada pelo Fortes já dá trabalho, e o sistema não pode interferir. Por isso a SEFAZ entrega só o **resumo** (`resNFe`): chave, emitente, data, valor, protocolo e situação. O XML completo continua vindo pelo Fortes.

O código só monta o pedido `distNSU` (`NfeDistribuicaoXml.pedido`); há teste garantindo que nenhum evento sai na mensagem.

## Como funciona

- Web service: NFeDistribuicaoDFe do Ambiente Nacional (NT 2014.002 v1.40), SOAP com mTLS.
  - Produção: `https://www1.nfe.fazenda.gov.br/NFeDistribuicaoDFe/NFeDistribuicaoDFe.asmx`
  - Homologação: `https://hom1.nfe.fazenda.gov.br/NFeDistribuicaoDFe/NFeDistribuicaoDFe.asmx` com ambiente 2.
- Certificado: o **A1 do próprio cliente**, o mesmo já enviado na aba NFS-e. O da matriz serve para as filiais (mesmo CNPJ base). Procuração não vale para esse serviço.
- O servidor da SEFAZ usa a cadeia GlobalSign Root R46, que o Java 17 do container não traz. A raiz vai no projeto em `backend/src/main/resources/certificados/globalsign-root-r46.pem` (SHA-256 `4F:A3:12:6D:...:3C:40:C9`) e é somada às raízes normais do Java só nessa conexão.
- Controle de NSU por cliente em `nfe_dfe_estado`. Cada consulta usa o `ultNSU` devolvido pela anterior.
- Notas em `nfe_entrada` (uma por cliente e chave; reentrega não duplica). Evento de cancelamento (110111) marca a nota como cancelada.

## Limites da SEFAZ (respeitados pelo sistema)

| Situação | O que a SEFAZ exige | O que o sistema faz |
| --- | --- | --- |
| 137 (nenhum documento) ou `ultNSU == maxNSU` | Esperar 1 hora | Próxima consulta em 1 hora; "Buscar agora" responde "em dia" até lá |
| 656 (consumo indevido) | CNPJ bloqueado por 1 hora | Status "Aguardando a SEFAZ"; "Buscar agora" recusado até a hora liberada |
| Erro (certificado, rede, rejeição) | — | Mensagem clara; novo "Buscar agora" só depois de 5 minutos |
| Mais de 20 lotes de 50 | — | Continua na próxima rodada, 5 minutos depois |

A SEFAZ guarda os documentos por **90 dias**. Quem fica mais de 60 dias sem consultar deixa de ter NSU gerado, então convém deixar a busca automática ligada.

## Endpoints

Todos exigem login; a alçada sobre o cliente é checada no `NfeEntradaService`.

| Método | Caminho | Permissão |
| --- | --- | --- |
| GET | `/clientes/{id}/nfe-entrada` | `CLIENTES_VISUALIZAR` |
| GET | `/clientes/{id}/nfe-entrada/notas?competencia=AAAA-MM` | `CLIENTES_VISUALIZAR` |
| PUT | `/clientes/{id}/nfe-entrada/ativo` | `CLIENTES_EDITAR` |
| POST | `/clientes/{id}/nfe-entrada/sincronizar` | `CLIENTES_EDITAR` |

## Variáveis de ambiente

| Variável | Padrão | Uso |
| --- | --- | --- |
| `NFE_DISTRIBUICAO_URL` | produção | Endereço do web service |
| `NFE_DISTRIBUICAO_AMBIENTE` | `1` | 1 produção, 2 homologação |
| `NFE_DISTRIBUICAO_AGENDAMENTO` | `false` | Liga o job de hora em hora |
| `NFE_DISTRIBUICAO_CRON` | `0 37 * * * *` | Horário do job |

`CERTIFICADO_CHAVE_MESTRA` é a mesma da NFS-e (cifra o A1 guardado).

## Testado

- Testes de unidade, de serviço e de controller (401/403, alçada, permissão).
- App real com a API local: permissão e alçada (403 para quem não tem), competência inválida, envio do A1 de teste, ligar a busca e consulta de verdade na SEFAZ de homologação. O A1 de teste não é ICP-Brasil, e a SEFAZ responde HTTP 403; a tela mostra "A SEFAZ recusou a conexão com este certificado".
- Conexão TLS com a SEFAZ conferida no Java 17: sem a raiz do projeto dá erro de handshake; com ela, conecta.

**Falta:** consulta com o A1 real de um cliente (só ele traz notas de verdade).
