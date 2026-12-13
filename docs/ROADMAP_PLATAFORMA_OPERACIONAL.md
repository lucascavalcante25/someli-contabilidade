# Roadmap — Plataforma Operacional SOMELI

Documento vivo. Integrações: [INTEGRACOES_GRATUITAS.md](./INTEGRACOES_GRATUITAS.md). Serpro: [INTEGRA_CONTADOR.md](./INTEGRA_CONTADOR.md).

## Feito nesta evolução (ciclo obrigações + tags)

| Entrega | Status |
|---------|--------|
| Templates de obrigações por regime (MEI / Simples / Presumido) + aplicar em massa | ✅ |
| Checklist mínimo na ocorrência (docs → apurado → transmitido → guia) | ✅ API + UI |
| Documentos por cliente + competência (+ categoria) | ✅ |
| Import XML NFe/NFSe (parse básico, vínculo, lote) | ✅ |
| Integra Contador Serpro | ✅ Stub + doc (não finge API free) |
| Tags inteligentes NOVO_CLIENTE / INADIMPLENTE | ✅ Sync + scheduler + UI |
| Regime tributário no cliente | ✅ Campo + templates |

## Feito — ciclo Emitte-inspired (orquestrador, sem NF / sem Fortes)

| Entrega | Status |
|---------|--------|
| Certificado digital (vencimento, A1/A3, obs.) — Flyway V27 + API + UI + filtro/badge | ✅ |
| Alertas de certificado no Meu Trabalho / Dashboard (30 dias) | ✅ |
| Central de alertas operacionais (`/alertas-operacionais`) | ✅ |
| Ficha 360° no `ClienteDetalhe` (honorário/régua, obrigações, ocorrências, docs, tags, cert.) | ✅ |
| Radar fiscal leve por competência (XML já importado; upload continua atrás de flag) | ✅ |
| Spike Asaas: [ASAAS_COBRANCA.md](./ASAAS_COBRANCA.md) + webhook stub + régua UX local | ✅ parcial |

## Automação e integrações (gratuitas primeiro)

**Já no produto:** BrasilAPI, ReceitaWS, Sintegra, obrigações/ocorrências, massa, tags (agora com regras auto), templates, XML import, certificado, central de alertas, radar XML.

**Adiado:** importador OFX/CSV Nubank / Open Finance pago; WhatsApp Business; Asaas/Iugu live (Trilha B — ver ASAAS_COBRANCA.md).

## Alta prioridade (próximos ciclos)

1. Importador **OFX/CSV** (após XML).
2. Substituição temporária de responsável / férias (`substituto_de_id` já preparado).
3. Filtros avançados + paginação.
4. Solicitações ao cliente + `compartilhado_com_cliente` na UI do portal.
5. Alertas e-mail (mailto/SMTP) antes de WhatsApp pago.
6. Cliente HTTP real Integra Contador **somente** após contrato Serpro.
7. Asaas live (customer + charge + baixa via webhook validado).

## Radar de automações (anotado em 13/12/2026)

Ideias para automatizar o máximo possível do escritório. Nada disso foi começado ainda.

**PGDAS-D 2027 pela API da Receita (Receita Integra)**
- A documentação oficial está em [docs-integrarfb.estaleiro.serpro.gov.br](https://docs-integrarfb.estaleiro.serpro.gov.br/servicos/simples-nacional/pgdasd2027/). Ela ainda está "em construção", e a primeira entrega está prevista para janeiro de 2027.
- Serviços: consultar declaração e recibo, entregar a declaração mensal e gerar o DAS. Atende só pessoa jurídica.
- Acesso: credencial OAuth 2.0 (Client ID e Secret) gerada com login gov.br do CNPJ do escritório em consumo.tributos.gov.br. O escritório age pelo cliente com procuração eletrônica, que a própria API valida.
- Diferente do Integra Contador: não exige contrato com o Serpro. A documentação lida não fala em custo.
- Para o Someli: gerar o DAS e baixar recibos dos clientes do Simples em lote, ligado à fila de obrigações. Na entrega da declaração, o sistema prepara e uma pessoa confere antes de transmitir.
- Antes de começar: confirmar se há custo, quando entra em produção e se há ambiente de testes.

**IA (Claude) nos processos de cada departamento**
- Fiscal: conferir CFOP, CST e NCM do XML de entrada e explicar rejeições de nota. Funciona como triagem, sem substituir a validação oficial.
- Contábil: cruzar o extrato (OFX/CSV) com o razão e listar o que não bateu.
- DP: revisar o cartão ponto e apontar o que está fora do padrão. Envolve dados de funcionários, então segue as regras da LGPD.
- Societário: transformar as certidões do cliente novo em lista de pendências.
- Financeiro: régua de cobrança dos honorários (já existe a base com o Asaas).
- Comercial: rascunhos de comunicados sobre a Reforma Tributária, sempre revisados.
- Ligação com o Someli: um servidor MCP do Someli para a IA consultar a fila de trabalho e os alertas ("onde preciso agir hoje?"), sempre com as permissões e a alçada de quem pergunta.
- Regras fixas: a IA prepara e para antes de enviar ou transmitir. Senha e certificado digital nunca entram na IA. Dado de cliente só vai para uma conta do escritório com controle de dados.

**Pode começar já: gratuito e com documentação oficial (levantado em 13/12/2026)**

Em ordem de retorno para o escritório:

1. **NF-e de entrada sem ciência (Fiscal).** Web service NFeDistribuicaoDFe da SEFAZ, gratuito, com o A1 do cliente que o Someli já guarda para a NFS-e. Só o resumo (resNFe), sem evento de manifestação, como a Karol pediu. Junta NF-e e NFS-e do cliente num lugar só. **Feito em 13/12/2026, sem deploy:** aba Notas → "NF-e de entrada" na ficha; detalhes em `docs/NFE_ENTRADA.md`. Falta testar com o A1 real de um cliente e ligar `NFE_DISTRIBUICAO_AGENDAMENTO` em produção.
2. **Ligar a busca de NFS-e do ADN em produção (Fiscal).** Já está pronta; falta `CERTIFICADO_CHAVE_MESTRA` na VPS e um teste com A1 real.
3. **Importar extrato OFX/CSV (Financeiro e Contábil).** Formato aberto, sem custo. Baixa dos honorários pagos e, depois, a lista do que não bateu para o contábil.
4. **Reajuste anual dos honorários (Financeiro).** Índices IPCA e IGP-M pela API SGS do Banco Central, gratuita. O sistema calcula e mostra a proposta; a pessoa aprova.
5. **Alertas por e-mail (todos).** SMTP do próprio escritório, sem custo por mensagem. Vencimentos, pendências e documentos que o cliente ainda não mandou.
6. **Guias em PDF (Fiscal e DP).** Ler vencimento e valor do DAS/DARF enviado, anexar na ocorrência e mandar ao cliente pelo link do WhatsApp que já existe.

Gratuito, mas só em 2027 (Receita Integra, mesma credencial gov.br):
- **PGDAS-D 2027**, descrito acima (janeiro de 2027).
- **Apuração Assistida da CBS**: consultar débitos e créditos das operações, pagamentos e gerar o DARF da CBS. Serve aos clientes do Lucro Presumido e Real quando a CBS começar a ser cobrada.

Fica de fora por ter custo: Integra Contador (DCTFWeb, PGMEI, caixa postal do e-CAC), Open Finance, WhatsApp Business API e a IA, que cobra por uso (barato, mas não é gratuito). A CND federal não tem API gratuita, só o site com captcha.

## Média prioridade

- Relatórios gerenciais exportáveis.
- Capacidade/produtividade por funcionário.
- Enriquecer régua de cobrança (histórico de lembretes) sem gateway.

## Futura — Portal do Cliente

- Tipo `CLIENTE` (já bloqueado em AuthorizationService).
- Central de documentos por competência/setor.
- Guias, certidões (sem senha de certificado).
- Mensagens contextualizadas.

## Princípios

- Backend é autoridade de autorização.
- Interno ≠ compartilhável com cliente.
- Não duplicar módulos; reutilizar componentes.
- Não maquiar custo de APIs oficiais (RFB/Serpro).
