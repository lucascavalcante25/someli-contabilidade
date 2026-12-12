-- Chat interno entre os usuários do escritório (docs/CHAT_INTERNO.md).
-- Só cria tabelas novas: nenhum dado existente é alterado. IF NOT EXISTS deixa a migration segura para reexecução.
-- Datas em TIMESTAMPTZ (Instant na entidade): o front mostra no fuso de quem lê.

CREATE TABLE IF NOT EXISTS chat_conversa (
    id                  BIGSERIAL PRIMARY KEY,
    tipo                VARCHAR(10)  NOT NULL CHECK (tipo IN ('DIRETA', 'GRUPO')),
    nome                VARCHAR(120),
    foto_url            VARCHAR(500),
    -- Grupo por setor (FISCAL, PESSOAL, CONTABIL, FINANCEIRO): no máximo um grupo por setor.
    setor               VARCHAR(30),
    -- Conversa 1 a 1: "menorId:maiorId", garante uma única conversa por par de usuários.
    chave_direta        VARCHAR(50),
    criado_por_id       BIGINT REFERENCES usuario (id),
    criado_em           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    ultima_mensagem_em  TIMESTAMPTZ
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_chat_conversa_chave_direta ON chat_conversa (chave_direta) WHERE chave_direta IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_chat_conversa_setor ON chat_conversa (setor) WHERE setor IS NOT NULL;

CREATE TABLE IF NOT EXISTS chat_participante (
    id                          BIGSERIAL PRIMARY KEY,
    conversa_id                 BIGINT      NOT NULL REFERENCES chat_conversa (id) ON DELETE CASCADE,
    usuario_id                  BIGINT      NOT NULL REFERENCES usuario (id),
    papel                       VARCHAR(10) NOT NULL DEFAULT 'MEMBRO' CHECK (papel IN ('DONO', 'MEMBRO')),
    silenciado_ate              TIMESTAMPTZ,
    ultima_leitura_mensagem_id  BIGINT,
    ultima_leitura_em           TIMESTAMPTZ,
    entrou_em                   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    saiu_em                     TIMESTAMPTZ,
    CONSTRAINT ux_chat_participante UNIQUE (conversa_id, usuario_id)
);
-- Listar as conversas de um usuário.
CREATE INDEX IF NOT EXISTS idx_chat_participante_usuario ON chat_participante (usuario_id, conversa_id);

CREATE TABLE IF NOT EXISTS chat_mensagem (
    id                BIGSERIAL PRIMARY KEY,
    conversa_id       BIGINT      NOT NULL REFERENCES chat_conversa (id) ON DELETE CASCADE,
    remetente_id      BIGINT      NOT NULL REFERENCES usuario (id),
    tipo              VARCHAR(20) NOT NULL DEFAULT 'TEXTO'
                      CHECK (tipo IN ('TEXTO', 'ANEXO', 'CLIENTE', 'DOCUMENTO', 'SISTEMA')),
    texto             TEXT,
    resposta_a_id     BIGINT REFERENCES chat_mensagem (id) ON DELETE SET NULL,
    encaminhada       BOOLEAN     NOT NULL DEFAULT FALSE,
    cliente_id        BIGINT REFERENCES cliente (id) ON DELETE SET NULL,
    documento_id      BIGINT REFERENCES cliente_documento (id) ON DELETE SET NULL,
    -- Identificador gerado no navegador: reenviar após falha de rede não duplica a mensagem.
    id_envio          VARCHAR(40),
    enviada_em        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    editada_em        TIMESTAMPTZ,
    apagada_em        TIMESTAMPTZ
);
-- Paginar o histórico de uma conversa (mais novas primeiro).
CREATE INDEX IF NOT EXISTS idx_chat_mensagem_conversa ON chat_mensagem (conversa_id, id DESC);
CREATE UNIQUE INDEX IF NOT EXISTS ux_chat_mensagem_envio ON chat_mensagem (remetente_id, id_envio) WHERE id_envio IS NOT NULL;
-- Seção "Conversas" da ficha do cliente.
CREATE INDEX IF NOT EXISTS idx_chat_mensagem_cliente ON chat_mensagem (cliente_id, id DESC) WHERE cliente_id IS NOT NULL;
-- Limpeza por tempo de guarda.
CREATE INDEX IF NOT EXISTS idx_chat_mensagem_enviada ON chat_mensagem (enviada_em);

-- Entrega e leitura por destinatário (o remetente não tem linha).
CREATE TABLE IF NOT EXISTS chat_recibo (
    id           BIGSERIAL PRIMARY KEY,
    mensagem_id  BIGINT NOT NULL REFERENCES chat_mensagem (id) ON DELETE CASCADE,
    usuario_id   BIGINT NOT NULL REFERENCES usuario (id),
    entregue_em  TIMESTAMPTZ,
    lida_em      TIMESTAMPTZ,
    CONSTRAINT ux_chat_recibo UNIQUE (mensagem_id, usuario_id)
);
CREATE INDEX IF NOT EXISTS idx_chat_recibo_nao_lido ON chat_recibo (usuario_id, mensagem_id) WHERE lida_em IS NULL;

CREATE TABLE IF NOT EXISTS chat_anexo (
    id              BIGSERIAL PRIMARY KEY,
    conversa_id     BIGINT       NOT NULL REFERENCES chat_conversa (id) ON DELETE CASCADE,
    mensagem_id     BIGINT REFERENCES chat_mensagem (id) ON DELETE CASCADE,
    enviado_por_id  BIGINT       NOT NULL REFERENCES usuario (id),
    -- Nome original já sanitizado; nunca entra em caminho de disco.
    nome_original   VARCHAR(255) NOT NULL,
    nome_gerado     VARCHAR(100) NOT NULL,
    tipo            VARCHAR(120) NOT NULL,
    tamanho         BIGINT       NOT NULL,
    miniatura       VARCHAR(100),
    largura         INTEGER,
    altura          INTEGER,
    enviado_em      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
-- Galeria "Mídia e arquivos" da conversa.
CREATE INDEX IF NOT EXISTS idx_chat_anexo_conversa ON chat_anexo (conversa_id, id DESC);
CREATE INDEX IF NOT EXISTS idx_chat_anexo_mensagem ON chat_anexo (mensagem_id);

CREATE TABLE IF NOT EXISTS chat_reacao (
    id           BIGSERIAL PRIMARY KEY,
    mensagem_id  BIGINT      NOT NULL REFERENCES chat_mensagem (id) ON DELETE CASCADE,
    usuario_id   BIGINT      NOT NULL REFERENCES usuario (id),
    emoji        VARCHAR(16) NOT NULL,
    criado_em    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ux_chat_reacao UNIQUE (mensagem_id, usuario_id, emoji)
);

-- Status escolhido, frase e privacidade. A foto continua em usuario.foto_url.
CREATE TABLE IF NOT EXISTS usuario_presenca (
    usuario_id                BIGINT PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    status                    VARCHAR(12) NOT NULL DEFAULT 'DISPONIVEL'
                              CHECK (status IN ('DISPONIVEL', 'OCUPADO', 'AUSENTE', 'INVISIVEL')),
    frase                     VARCHAR(140),
    visto_por_ultimo          TIMESTAMPTZ,
    ocultar_visto_por_ultimo  BOOLEAN     NOT NULL DEFAULT FALSE,
    som_ativo                 BOOLEAN     NOT NULL DEFAULT TRUE,
    atualizado_em             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Permissão de uso do chat: todos os perfis internos (o ADMIN pode retirar de alguém pela tela de permissões).
INSERT INTO permissao (codigo, modulo, descricao, sensivel) VALUES
 ('CHAT_USAR', 'CHAT', 'Usar o chat interno do escritório', FALSE)
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO perfil_permissao (perfil, permissao_id)
SELECT perfil, p.id
FROM permissao p
CROSS JOIN (VALUES ('ADMIN'), ('SOCIO'), ('GERENTE'), ('SUPERVISOR_FISCAL'), ('FISCAL'), ('SUPERVISOR_DP'),
                   ('DEPARTAMENTO_PESSOAL'), ('CONTABIL'), ('FINANCEIRO'), ('ATENDIMENTO'), ('ESTAGIARIO'),
                   ('CONTADOR'), ('OPERADOR')) AS perfis(perfil)
WHERE p.codigo = 'CHAT_USAR'
ON CONFLICT DO NOTHING;
