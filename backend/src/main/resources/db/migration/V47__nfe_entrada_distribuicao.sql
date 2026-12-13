-- NF-e de entrada pela SEFAZ (NFeDistribuicaoDFe, NT 2014.002): só o resumo da nota, sem evento de
-- manifestação (ciência). Usa o A1 do cliente já guardado para a NFS-e. Idempotente e só acrescenta.

CREATE TABLE IF NOT EXISTS nfe_dfe_estado (
    id                BIGSERIAL    PRIMARY KEY,
    cliente_id        BIGINT       NOT NULL UNIQUE REFERENCES cliente (id) ON DELETE CASCADE,
    ativo             BOOLEAN      NOT NULL DEFAULT FALSE,
    ultimo_nsu        BIGINT       NOT NULL DEFAULT 0,
    maior_nsu         BIGINT       NOT NULL DEFAULT 0,
    ultima_consulta   TIMESTAMP,
    proxima_consulta  TIMESTAMP,
    ultimo_status     VARCHAR(30),
    ultima_mensagem   VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_nfe_dfe_proxima ON nfe_dfe_estado (proxima_consulta) WHERE ativo = TRUE;

CREATE TABLE IF NOT EXISTS nfe_entrada (
    id                BIGSERIAL     PRIMARY KEY,
    cliente_id        BIGINT        NOT NULL REFERENCES cliente (id) ON DELETE CASCADE,
    chave             VARCHAR(44)   NOT NULL,
    nsu               BIGINT,
    cnpj_emitente     VARCHAR(14),
    nome_emitente     VARCHAR(120),
    ie_emitente       VARCHAR(20),
    data_emissao      TIMESTAMPTZ,
    tipo_operacao     INTEGER,
    valor_total       NUMERIC(15, 2),
    protocolo         VARCHAR(20),
    data_autorizacao  TIMESTAMPTZ,
    situacao          VARCHAR(15)   NOT NULL,
    competencia       VARCHAR(7),
    recebida_em       TIMESTAMP     NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_nfe_entrada_cliente_chave UNIQUE (cliente_id, chave)
);

CREATE INDEX IF NOT EXISTS idx_nfe_entrada_cliente_competencia ON nfe_entrada (cliente_id, competencia);
