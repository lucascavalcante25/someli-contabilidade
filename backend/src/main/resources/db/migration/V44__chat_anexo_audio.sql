-- Fase 3 do chat: duração dos áudios gravados e índice para a limpeza por tempo de guarda.
ALTER TABLE chat_anexo ADD COLUMN IF NOT EXISTS duracao_segundos INTEGER;
CREATE INDEX IF NOT EXISTS idx_chat_anexo_enviado ON chat_anexo (enviado_em);
