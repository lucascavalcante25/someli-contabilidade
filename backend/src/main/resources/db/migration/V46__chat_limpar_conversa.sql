-- Chat: limpar e apagar conversa só para quem pediu. Nada é excluído; a pessoa deixa de ver
-- as mensagens até limpa_ate_id. "escondida" tira a conversa da lista até chegar mensagem nova.
-- Idempotente e só acrescenta.

ALTER TABLE chat_participante ADD COLUMN IF NOT EXISTS limpa_ate_id BIGINT;
ALTER TABLE chat_participante ADD COLUMN IF NOT EXISTS escondida BOOLEAN NOT NULL DEFAULT FALSE;

-- Arquivo do chat: guarda o que some da tela de alguém (texto antes de editar, mensagem e arquivo
-- apagados para todos, conversa limpa ou apagada). Só o administrador consulta, e cada consulta vai
-- para o log de auditoria.
CREATE TABLE IF NOT EXISTS chat_historico (
    id                  BIGSERIAL    PRIMARY KEY,
    conversa_id         BIGINT       NOT NULL REFERENCES chat_conversa (id) ON DELETE CASCADE,
    mensagem_id         BIGINT,
    usuario_id          BIGINT       NOT NULL,
    acao                VARCHAR(20)  NOT NULL,
    texto               TEXT,
    anexo_nome_original VARCHAR(255),
    anexo_nome_gerado   VARCHAR(255),
    anexo_tipo          VARCHAR(120),
    anexo_tamanho       BIGINT,
    registrado_em       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_chat_historico_conversa ON chat_historico (conversa_id, id);
CREATE INDEX IF NOT EXISTS idx_chat_historico_mensagem ON chat_historico (mensagem_id);

INSERT INTO permissao (codigo, modulo, descricao, sensivel) VALUES
 ('CHAT_ARQUIVO_VER', 'CHAT', 'Ver o arquivo do chat (conversas apagadas e mensagens editadas)', TRUE)
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO perfil_permissao (perfil, permissao_id)
SELECT 'ADMIN', p.id FROM permissao p WHERE p.codigo = 'CHAT_ARQUIVO_VER'
ON CONFLICT DO NOTHING;
