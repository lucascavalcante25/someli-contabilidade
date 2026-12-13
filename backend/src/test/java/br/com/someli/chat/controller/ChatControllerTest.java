package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.service.ChatPresencaService;
import br.com.someli.chat.service.ChatService;
import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.LimiteRequisicoesException;
import br.com.someli.security.JwtAuthenticationFilter;
import br.com.someli.security.JwtService;
import br.com.someli.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ChatControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private ChatService chatService;
    @MockBean private ChatPresencaService presencaService;

    private static final String MSG = "{\"texto\":\"Bom dia\",\"idEnvio\":\"abc-1\"}";

    private List<RequestBuilder> todos() {
        return List.of(
                get("/chat/usuarios"),
                get("/chat/presenca/me"),
                put("/chat/presenca/me").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"OCUPADO\"}"),
                get("/chat/conversas"),
                post("/chat/conversas/diretas").contentType(MediaType.APPLICATION_JSON).content("{\"usuarioId\":2}"),
                get("/chat/conversas/10/mensagens"),
                post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON).content(MSG),
                post("/chat/conversas/10/leitura").contentType(MediaType.APPLICATION_JSON).content("{\"ateMensagemId\":5}"),
                post("/chat/mensagens/entregues").contentType(MediaType.APPLICATION_JSON).content("{\"mensagemIds\":[5]}"),
                get("/chat/busca").param("q", "boleto"),
                get("/chat/conversas/10/mensagens").param("aoRedorDe", "5"),
                get("/chat/clientes/77/mensagens"));
    }

    @Test
    void semToken_nenhumEndpointChegaNoService() throws Exception {
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
        verifyNoInteractions(chatService, presencaService);
    }

    @Test
    @WithMockUser
    void semPermissaoDoChat_403EmTodos() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Sem permissão: CHAT_USAR");
        when(chatService.listarUsuarios()).thenThrow(negado);
        when(chatService.minhaPresenca()).thenThrow(negado);
        when(chatService.atualizarMinhaPresenca(any())).thenThrow(negado);
        when(chatService.listarConversas()).thenThrow(negado);
        when(chatService.abrirDireta(anyLong())).thenThrow(negado);
        when(chatService.historico(anyLong(), any(), any(), any())).thenThrow(negado);
        when(chatService.enviar(anyLong(), any())).thenThrow(negado);
        doThrow(negado).when(chatService).marcarLida(anyLong(), anyLong());
        doThrow(negado).when(chatService).marcarEntreguesDoAtual(anyList());
        when(chatService.buscar(any(), any())).thenThrow(negado);
        when(chatService.historicoAoRedor(anyLong(), anyLong())).thenThrow(negado);
        when(chatService.mensagensDoCliente(anyLong())).thenThrow(negado);

        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser
    void usuarioForaDaConversa_403() throws Exception {
        AcessoNegadoException fora = new AcessoNegadoException("Você não participa desta conversa");
        when(chatService.historico(eq(99L), any(), any(), any())).thenThrow(fora);
        when(chatService.enviar(eq(99L), any())).thenThrow(fora);
        doThrow(fora).when(chatService).marcarLida(eq(99L), anyLong());

        mockMvc.perform(get("/chat/conversas/99/mensagens")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Você não participa desta conversa"));
        mockMvc.perform(post("/chat/conversas/99/mensagens").contentType(MediaType.APPLICATION_JSON).content(MSG))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/chat/conversas/99/leitura").contentType(MediaType.APPLICATION_JSON)
                .content("{\"ateMensagemId\":5}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void enviar_textoVazio_400_semChegarNoService() throws Exception {
        mockMvc.perform(post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"texto\":\"   \",\"idEnvio\":\"x\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"texto\":\"oi\",\"idEnvio\":\"../x\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(chatService);
    }

    @Test
    @WithMockUser
    void jsonMalformado_400_naoErroInterno() throws Exception {
        mockMvc.perform(post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON)
                .content(new byte[]{'{', '"', 't', 'e', 'x', 't', 'o', '"', ':', '"', (byte) 0xE1, ' ', '"', '}'}))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Não foi possível ler os dados enviados"));
        verifyNoInteractions(chatService);
    }

    @Test
    @WithMockUser
    void enviar_acimaDoLimite_429() throws Exception {
        when(chatService.enviar(eq(10L), any())).thenThrow(new LimiteRequisicoesException("Muitas mensagens"));
        mockMvc.perform(post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON).content(MSG))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @WithMockUser
    void enviar_devolveAMensagemGravada() throws Exception {
        when(chatService.enviar(eq(10L), any())).thenReturn(new ChatMensagemDTO(500L, 10L, 1L, "Ana", false,
                "TEXTO", "Bom dia", Instant.parse("2026-12-11T15:30:00Z"), null, false, "abc-1", "ENVIADA", null, false,
                List.of(), null, null, List.of()));
        mockMvc.perform(post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON).content(MSG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(500))
                .andExpect(jsonPath("$.status").value("ENVIADA"))
                .andExpect(jsonPath("$.enviadaEm").value("2026-12-11T15:30:00Z"));
    }

    @Test
    @WithMockUser
    void conversasDoCliente_semAlcada_403() throws Exception {
        when(chatService.mensagensDoCliente(77L)).thenThrow(new AcessoNegadoException("Sem alçada sobre este cliente"));
        mockMvc.perform(get("/chat/clientes/77/mensagens"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Sem alçada sobre este cliente"));
    }

    @Test
    @WithMockUser
    void enviar_clienteIdInvalido_400() throws Exception {
        mockMvc.perform(post("/chat/conversas/10/mensagens").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"texto\":\"oi\",\"idEnvio\":\"a\",\"clienteId\":-1}"))
                .andExpect(status().isBadRequest());
    }
}
