-- ============================================================
-- V42: Busca de NFS-e no ADN por procuração eletrônica.
-- Um certificado do escritório (e-CPF da contadora ou e-CNPJ do
-- escritório), linha única, cifrado (AES-GCM, contexto "escritorio").
-- Cada cliente escolhe o modo: certificado próprio ou procuração.
-- Idempotente: pode rodar de novo sem efeito.
-- ============================================================

CREATE TABLE IF NOT EXISTS escritorio_certificado (
    id              BIGINT       PRIMARY KEY CHECK (id = 1),
    pfx_cifrado     BYTEA        NOT NULL,
    senha_cifrada   BYTEA        NOT NULL,
    tipo            VARCHAR(10)  NOT NULL,
    documento       VARCHAR(14)  NOT NULL,
    titular         VARCHAR(200),
    valido_ate      DATE,
    enviado_por_id  BIGINT REFERENCES usuario (id) ON DELETE SET NULL,
    enviado_em      TIMESTAMP    NOT NULL DEFAULT NOW()
);

ALTER TABLE nfse_sync_estado
    ADD COLUMN IF NOT EXISTS modo_busca VARCHAR(30) NOT NULL DEFAULT 'CERTIFICADO_CLIENTE';
