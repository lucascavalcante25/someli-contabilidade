-- Chat, fase 5: fixar e arquivar conversa (de cada pessoa), mensagem fixada no topo, favoritas e menções.
-- Idempotente e só acrescenta: nada existente muda.

ALTER TABLE chat_participante ADD COLUMN IF NOT EXISTS fixada_em TIMESTAMPTZ;
ALTER TABLE chat_participante ADD COLUMN IF NOT EXISTS arquivada_em TIMESTAMPTZ;

ALTER TABLE chat_conversa ADD COLUMN IF NOT EXISTS mensagem_fixada_id BIGINT;
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_chat_conversa_mensagem_fixada') THEN
        ALTER TABLE chat_conversa
            ADD CONSTRAINT fk_chat_conversa_mensagem_fixada
            FOREIGN KEY (mensagem_fixada_id) REFERENCES chat_mensagem (id) ON DELETE SET NULL;
    END IF;
END $$;

-- Ids dos mencionados com @, separados por vírgula ("3,8"). Só participantes da conversa.
ALTER TABLE chat_mensagem ADD COLUMN IF NOT EXISTS mencoes VARCHAR(500);

CREATE TABLE IF NOT EXISTS chat_favorita (
    id           BIGSERIAL PRIMARY KEY,
    usuario_id   BIGINT      NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    mensagem_id  BIGINT      NOT NULL REFERENCES chat_mensagem (id) ON DELETE CASCADE,
    criado_em    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ux_chat_favorita UNIQUE (usuario_id, mensagem_id)
);
CREATE INDEX IF NOT EXISTS idx_chat_favorita_usuario ON chat_favorita (usuario_id, id DESC);
