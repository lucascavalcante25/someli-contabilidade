package br.com.someli.domain;

/**
 * Códigos de permissão granulares. Fonte canônica também na tabela {@code permissao}.
 */
public final class PermissaoCodigo {
    public static final String DASHBOARD_VISUALIZAR = "DASHBOARD_VISUALIZAR";
    public static final String CONSULTAS_VISUALIZAR = "CONSULTAS_VISUALIZAR";
    public static final String CLIENTES_VISUALIZAR = "CLIENTES_VISUALIZAR";
    public static final String CLIENTES_CADASTRAR = "CLIENTES_CADASTRAR";
    public static final String CLIENTES_EDITAR = "CLIENTES_EDITAR";
    public static final String CLIENTES_EXCLUIR = "CLIENTES_EXCLUIR";
    public static final String CLIENTES_RESPONSAVEIS_EDITAR = "CLIENTES_RESPONSAVEIS_EDITAR";
    /** Sensível: enviar/remover o arquivo do certificado A1 do cliente (usado na busca de NFS-e no ADN). */
    public static final String CERTIFICADO_A1_GERENCIAR = "CERTIFICADO_A1_GERENCIAR";
    /** Sensível: ver acessos de portais (a senha só sai em revelar). */
    public static final String CLIENTE_ACESSOS_VER = "CLIENTE_ACESSOS_VER";
    /** Sensível: cadastrar, alterar e desativar acessos de portais. */
    public static final String CLIENTE_ACESSOS_EDITAR = "CLIENTE_ACESSOS_EDITAR";
    public static final String OBRIGACOES_VISUALIZAR = "OBRIGACOES_VISUALIZAR";
    public static final String OBRIGACOES_CRIAR = "OBRIGACOES_CRIAR";
    public static final String OBRIGACOES_EDITAR = "OBRIGACOES_EDITAR";
    public static final String OBRIGACOES_CONCLUIR = "OBRIGACOES_CONCLUIR";
    public static final String OBRIGACOES_EXCLUIR = "OBRIGACOES_EXCLUIR";
    public static final String OBRIGACOES_REABRIR = "OBRIGACOES_REABRIR";
    public static final String OBRIGACOES_TIPOS_GERENCIAR = "OBRIGACOES_TIPOS_GERENCIAR";
    public static final String FINANCEIRO_VISUALIZAR = "FINANCEIRO_VISUALIZAR";
    public static final String FINANCEIRO_LANCAR = "FINANCEIRO_LANCAR";
    public static final String FINANCEIRO_EDITAR = "FINANCEIRO_EDITAR";
    public static final String FINANCEIRO_EXCLUIR = "FINANCEIRO_EXCLUIR";
    public static final String HONORARIO_VISUALIZAR = "HONORARIO_VISUALIZAR";
    public static final String HONORARIO_EDITAR = "HONORARIO_EDITAR";
    public static final String DESPESAS_VISUALIZAR = "DESPESAS_VISUALIZAR";
    public static final String DESPESAS_EDITAR = "DESPESAS_EDITAR";
    public static final String USUARIOS_VISUALIZAR = "USUARIOS_VISUALIZAR";
    public static final String USUARIOS_CADASTRAR = "USUARIOS_CADASTRAR";
    public static final String USUARIOS_EDITAR = "USUARIOS_EDITAR";
    public static final String USUARIOS_DESATIVAR = "USUARIOS_DESATIVAR";
    public static final String USUARIOS_PERMISSOES = "USUARIOS_PERMISSOES";
    public static final String RELATORIOS_OPERACIONAIS = "RELATORIOS_OPERACIONAIS";
    public static final String RELATORIOS_FINANCEIROS = "RELATORIOS_FINANCEIROS";
    public static final String RELATORIOS_EXPORTAR = "RELATORIOS_EXPORTAR";
    public static final String ADMINISTRACAO_VISUALIZAR = "ADMINISTRACAO_VISUALIZAR";
    /** Usar o simulador CBS/IBS (calculadoras da Receita) e os cenários salvos dos clientes na alçada. */
    public static final String SIMULADOR_RTC_USAR = "SIMULADOR_RTC_USAR";
    /** Usar o chat interno do escritório (todos os perfis internos por padrão). */
    public static final String CHAT_USAR = "CHAT_USAR";
    /** Sensível: ler o arquivo do chat (conversas limpas ou apagadas, textos editados, arquivos apagados). */
    public static final String CHAT_ARQUIVO_VER = "CHAT_ARQUIVO_VER";
    public static final String ALCADA_GLOBAL = "ALCADA_GLOBAL";
    public static final String ALCADA_SETOR = "ALCADA_SETOR";
    public static final String VISAO_GERENCIAL = "VISAO_GERENCIAL";

    private PermissaoCodigo() {
    }
}
