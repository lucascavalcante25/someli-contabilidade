package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatPreferenciasDTO;
import br.com.someli.chat.dto.ChatPreviaLinkDTO;
import br.com.someli.chat.service.ChatPreferenciasService;
import br.com.someli.chat.service.ChatPreviaLinkService;
import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatPreferenciasController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ChatPreferenciasControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private ChatPreferenciasService preferenciasService;
    @MockBean private ChatPreviaLinkService previaLinkService;
    @MockBean private br.com.someli.chat.service.ChatLimpezaService limpezaService;

    private List<RequestBuilder> todos() {
        return List.of(
                put("/chat/conversas/10/preferencias").contentType(MediaType.APPLICATION_JSON).content("{\"fixada\":true}"),
                put("/chat/conversas/10/mensagem-fixada").contentType(MediaType.APPLICATION_JSON).content("{\"mensagemId\":5}"),
                post("/chat/mensagens/5/favorita"),
                get("/chat/favoritas"),
                get("/chat/favoritas/ids"),
                get("/chat/previa-link").param("url", "https://gov.br"),
                post("/chat/conversas/10/limpar"),
                post("/chat/conversas/10/apagar"));
    }

    @Test
    void semToken_nenhumEndpointChegaNoService() throws Exception {
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
        verifyNoInteractions(preferenciasService, previaLinkService, limpezaService);
    }

    @Test
    @WithMockUser
    void semPermissaoOuForaDaConversa_403EmTodos() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Você não participa desta conversa");
        when(preferenciasService.preferencias(anyLong(), any())).thenThrow(negado);
        doThrow(negado).when(preferenciasService).fixarMensagem(anyLong(), any());
        when(preferenciasService.favoritar(anyLong())).thenThrow(negado);
        when(preferenciasService.favoritas()).thenThrow(negado);
        when(preferenciasService.idsFavoritas()).thenThrow(negado);
        when(previaLinkService.previa(any())).thenThrow(negado);
        doThrow(negado).when(limpezaService).limpar(anyLong(), org.mockito.ArgumentMatchers.anyBoolean());
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser
    void preferencias_silenciarComTextoEstranho_400() throws Exception {
        mockMvc.perform(put("/chat/conversas/10/preferencias").contentType(MediaType.APPLICATION_JSON)
                .content("{\"silenciar\":\"x; drop\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(preferenciasService);
    }

    @Test
    @WithMockUser
    void preferencias_devolveOEstado() throws Exception {
        when(preferenciasService.preferencias(eq(10L), any())).thenReturn(new ChatPreferenciasDTO(10L, null, true, false));
        mockMvc.perform(put("/chat/conversas/10/preferencias").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fixada\":true}")).andExpect(status().isOk()).andExpect(jsonPath("$.fixada").value(true));
    }

    @Test
    @WithMockUser
    void desafixarMensagem_aceitaNulo() throws Exception {
        mockMvc.perform(put("/chat/conversas/10/mensagem-fixada").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNoContent());
        verify(preferenciasService).fixarMensagem(eq(10L), isNull());
    }

    @Test
    @WithMockUser
    void favoritar_devolveSeFicouMarcada() throws Exception {
        when(preferenciasService.favoritar(5L)).thenReturn(true);
        mockMvc.perform(post("/chat/mensagens/5/favorita")).andExpect(status().isOk())
                .andExpect(jsonPath("$.favorita").value(true));
    }

    @Test
    @WithMockUser
    void previaLink_enderecoInterno_409_eSemPrevia_204() throws Exception {
        when(previaLinkService.previa("http://10.0.0.1")).thenThrow(new RegraNegocioException("Este link não tem prévia"));
        mockMvc.perform(get("/chat/previa-link").param("url", "http://10.0.0.1")).andExpect(status().isConflict());
        when(previaLinkService.previa("https://gov.br/x")).thenReturn(null);
        mockMvc.perform(get("/chat/previa-link").param("url", "https://gov.br/x")).andExpect(status().isNoContent());
        when(previaLinkService.previa("https://gov.br")).thenReturn(new ChatPreviaLinkDTO("https://gov.br", "gov", null, "gov.br"));
        mockMvc.perform(get("/chat/previa-link").param("url", "https://gov.br")).andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("gov"));
    }

    @Test
    @WithMockUser
    void previaLink_urlGigante_400() throws Exception {
        mockMvc.perform(get("/chat/previa-link").param("url", "https://gov.br/" + "a".repeat(2100)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(previaLinkService);
    }

    @Test
    @WithMockUser
    void limparEApagar_soParaMim_204() throws Exception {
        mockMvc.perform(post("/chat/conversas/10/limpar")).andExpect(status().isNoContent());
        verify(limpezaService).limpar(10L, false);
        mockMvc.perform(post("/chat/conversas/10/apagar")).andExpect(status().isNoContent());
        verify(limpezaService).limpar(10L, true);
    }
}
