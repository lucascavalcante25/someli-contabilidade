# NFS-e automática pelo Portal Nacional (ADN)

Busca as NFS-e em que o cliente é prestador, tomador ou intermediário, usando o certificado A1 do próprio cliente
ou, por procuração eletrônica, o certificado do escritório, e guarda o XML em Docs na competência da nota. Não emite nota e não manifesta nada (NFS-e não tem "ciência").

## Como funciona

1. Na ficha do cliente, aba **Docs**, quem tem a permissão **Gerenciar certificado A1** envia o `.pfx`/`.p12` e a senha.
2. O servidor valida a senha, a validade e se o CNPJ do certificado tem a **mesma raiz** do CNPJ do cliente
   (o ADN aceita o certificado da matriz para consultar a filial).
3. Arquivo e senha ficam cifrados com AES-256-GCM (`cliente_certificado_arquivo`). A chave mestra só existe na
   variável `CERTIFICADO_CHAVE_MESTRA`. A API nunca devolve arquivo nem senha.
4. A busca chama `GET {NFSE_ADN_BASE_URL}/contribuintes/DFe/{ultimoNSU}?lote=true&cnpjConsulta={cnpj}` com mTLS
   (lotes de até 50 documentos, ArquivoXml em GZip+Base64) e guarda o último NSU em `nfse_sync_estado`.
5. Cada NFS-e vira `nota_fiscal_import` (origem `ADN`) e um XML em Docs. Evento de cancelamento
   (e101101, e105102, e105104, e305101) marca a nota como `CANCELADA`, e ela sai dos totais do radar.

## Busca por procuração (certificado do escritório)

Para clientes sem certificado digital que deram procuração à contadora ou ao escritório.

1. Em **Configurações** (bloco **Escritório**), quem tem **Gerenciar certificado A1** envia o certificado do escritório:
   e-CPF da contadora ou e-CNPJ do escritório (`.pfx`/`.p12`, até 100 KB). A tela mostra titular, tipo, validade e
   quantos clientes usam a procuração. Trocar e remover ficam no mesmo lugar.
2. Fica numa linha única de `escritorio_certificado` (V42), cifrado com AES-256-GCM e contexto `escritorio`
   (diferente do `cliente:{id}` dos certificados de cliente). O CPF do e-CPF sai mascarado na API (`***.982.247-**`).
3. Na ficha do cliente, aba **Notas** (seção Certificado A1 e busca automática), ligar **Usar procuração (certificado
   do escritório)**. O modo fica em `nfse_sync_estado.modo_busca` (`CERTIFICADO_CLIENTE` ou `PROCURACAO`). Na
   procuração não há checagem de raiz de CNPJ; o cliente precisa ter CNPJ cadastrado. Enviar o A1 do próprio cliente
   volta o modo para `CERTIFICADO_CLIENTE`.
4. A busca usa o certificado do escritório na conexão mTLS e manda `cnpjConsulta` = CNPJ do cliente. O último NSU
   continua sendo de cada cliente.
5. Sem procuração o ADN devolve **E2245** (HTTP 400, "Não há procuração da inscrição {0} para a inscrição {1}").
   O sistema mostra "O cliente ainda não deu procuração de NFS-e para <titular do certificado>…", guarda o status
   `SEM_PROCURACAO` e só tenta de novo em 24 h (ou no "Buscar agora").

O que o cliente precisa fazer: no Portal de Serviços da Receita Federal (https://servicos.receitafederal.gov.br/),
cadastrar a procuração eletrônica para o **registro exato do certificado** (e-CPF → CPF da contadora; e-CNPJ →
CNPJ do escritório), incluindo o serviço da NFS-e.

Fonte: Manual de Contribuintes, APIs do ADN, v1.1 (03/11/2026), item 1.1.1 a) e 1.1.2: consulta própria (sem
`cnpjConsulta`), mesmo CNPJ base (sem procuração) e mediante procuração (`cnpjConsulta` de outra raiz ou
`cpfConsulta`); a resposta traz `TipoConsulta` = `InscricaoCertificado` | `CnpjBase` | `Procuracao`.
O sistema ainda não usa `cpfConsulta` (cliente pessoa física).

O PDF (DANFSe) de um cliente por procuração é montado a partir do XML: a rota `/danfse` do Portal não está no manual
e não foi testada com procuração.

Endpoints: `GET|POST|DELETE /configuracoes/certificado-escritorio` (permissão `CERTIFICADO_A1_GERENCIAR`, sem
alçada porque não é recurso de cliente) e `PUT /clientes/{id}/nfse-adn/modo` com `{"modo":"PROCURACAO"}`
(`CERTIFICADO_A1_GERENCIAR` + alçada). Auditoria: `CERTIFICADO_ESCRITORIO_ENVIADO|SUBSTITUIDO|REMOVIDO` (titular,
tipo e validade; nunca senha nem CPF) e `NFSE_ADN_MODO_PROCURACAO|NFSE_ADN_MODO_CERTIFICADO_CLIENTE`.

## Notas fiscais do cliente (aba Notas e modal)

- Na ficha do cliente, aba **Notas**; na tela **Clientes**, coluna Ações, ícone **Notas fiscais** (mesmo painel).
- Num só modal: certificado A1 (ver, enviar, trocar, remover, pausar), **Buscar novas notas**, ano com setas e
  os 12 meses com a quantidade de notas, totais de prestadas e tomadas, filtro Todas/Prestadas/Tomadas/Canceladas.
- **Resumo do ano**: 12 meses com prestadas, tomadas (quantidade e valor) e canceladas; clicar no mês abre as notas.
  Substituiu o antigo "Radar fiscal" da aba Docs.
- Clicar numa nota abre a **nota oficial (DANFSe em PDF)** dentro do sistema. Cada linha baixa o **PDF** ou o
  **XML** (o XML é o documento fiscal e é o que o Fortes importa). ZIP das selecionadas ou de todas: XMLs.
- PDF: `GET {NFSE_ADN_BASE_URL}{NFSE_ADN_DANFSE_PATH}{chave}` (padrão `https://adn.nfse.gov.br/danfse/{chave}`)
  com o certificado A1 do cliente. A rota não está no manual de contribuintes do ADN (só no de municípios e em
  relatos de integradores); por isso o caminho é configurável. Na primeira abertura o PDF é guardado em
  `clientes/{id}/nfse-pdf/{chave}.pdf` e depois sai do disco, sem ir ao Portal. Portal fora do ar ou certificado
  recusado: o sistema monta o DANFSe a partir do XML (`DanfseGerador`, PDFBox + ZXing), no layout do Portal,
  com QR Code de consulta e tarja "NFS-e CANCELADA" quando for o caso; a tela mostra um aviso discreto
  (cabeçalho `X-Danfse-Origem: SISTEMA`). O gerado não vai para o cache. Depois de uma falha, o Portal fica
  10 minutos sem ser chamado (ele cai em blocos: em 10/12/2026 respondeu 503). Timeout do PDF: 8 s + 15 s.
- O Portal Nacional não aceita pedido por mês: **Buscar novas notas** traz tudo o que é novo desde o último NSU
  e salva cada XML em Docs na hora, na competência da nota.
- Os XMLs de NFS-e (`categoria = XML_NFSE`) não aparecem na aba Docs nem no "Baixar todos" de Docs; ficam na aba Notas.
- Endpoints: `GET /clientes/{id}/nfse/competencias`, `GET /clientes/{id}/nfse/notas?competencia=AAAA-MM`,
  `GET /clientes/{id}/nfse/notas/{notaId}/xml[?download=true]`,
  `GET /clientes/{id}/nfse/notas/{notaId}/pdf[?download=true]` e
  `GET /clientes/{id}/nfse-xml/zip?competencia=AAAA-MM[&ids=1,2]`.
- Dentro do ZIP: `prestadas/` (o cliente emitiu), `tomadas/` (o cliente contratou), `outras/` (intermediário)
  e `canceladas/`. Entram as NFS-e do ADN e as importadas por upload que tenham o XML em Docs.
- Exige `CLIENTES_VISUALIZAR` e alçada; a nota pedida tem de ser do cliente da URL. Download (ZIP, XML ou PDF) vai para
  o `audit_log`; só abrir a nota não vai. Sem notas: resposta 204.
- O download de todos os clientes de uma vez foi retirado (10/12/2026).

## Regras de consulta

- Nota já conhecida (mesma chave) não é gravada de novo: a reentrega não duplica.
- Sem documentos novos: próxima busca em 1 hora. HTTP 429: respeita o `Retry-After`.
- "Buscar agora" exige ao menos 5 minutos desde a última busca.
- Até 20 lotes por rodada. O restante continua na rodada seguinte.

## Configuração (produção)

| Variável | Uso |
|----------|-----|
| `CERTIFICADO_CHAVE_MESTRA` | 32 bytes em Base64 (`openssl rand -base64 32`). Sem ela, o envio de certificado fica desligado |
| `NFSE_ADN_AGENDAMENTO` | `true` liga o job de hora em hora (padrão `false`) |
| `NFSE_ADN_BASE_URL` | Padrão `https://adn.nfse.gov.br`. Testes: `https://adn.producaorestrita.nfse.gov.br` |
| `NFSE_ADN_CRON` | Padrão `0 17 * * * *` (minuto 17 de cada hora) |

Se a chave mestra for perdida ou trocada, os certificados guardados não abrem mais. A tela avisa para reenviar.

## Permissões

| Ação | Permissão | Alçada |
|------|-----------|--------|
| Ver situação | `CLIENTES_VISUALIZAR` | sim |
| Enviar / remover certificado do cliente | `CERTIFICADO_A1_GERENCIAR` (ADMIN e SOCIO por padrão) | sim |
| Certificado do escritório (ver, enviar, trocar, remover) | `CERTIFICADO_A1_GERENCIAR` | não se aplica |
| Usar procuração no cliente | `CERTIFICADO_A1_GERENCIAR` | sim |
| Buscar agora / pausar / ligar | `CLIENTES_EDITAR` | sim |

Envio, troca e remoção do certificado, além de ligar e pausar a busca, vão para o `audit_log` sem a senha.

## LGPD

Usar somente com autorização por escrito do cliente para guardar o certificado. O log registra apenas o ID do cliente,
sem CNPJ, senha ou conteúdo das notas.

## O que ainda não foi validado

A chamada ao ADN foi testada contra um ADN simulado local e contra a produção restrita com um certificado de teste
autoassinado, que o ADN recusa no handshake TLS. A busca com A1 real de cliente já funcionou em produção.

Procuração (11/12/2026): testada no app local contra a produção restrita com um e-CPF de teste autoassinado. O
sistema escolheu o certificado do escritório e consultou o CNPJ do cliente; o ADN recusou no TLS, como esperado.
Falta validar com o e-CPF ou e-CNPJ real do escritório e um cliente que já deu procuração (e um que ainda não deu,
para ver o E2245 de verdade).
