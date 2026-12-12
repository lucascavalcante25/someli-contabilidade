package br.com.someli.chat.controller;

import br.com.someli.chat.service.ChatGrupoService;
import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatGrupoController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ChatGrupoControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private ChatGrupoService grupos;

    private List<RequestBuilder> todos() {
        return List.of(
                post("/chat/grupos").contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Fechamento\",\"participantes\":[2]}"),
                put("/chat/grupos/50").contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Novo\"}"),
                post("/chat/grupos/50/participantes").contentType(MediaType.APPLICATION_JSON).content("{\"usuarioIds\":[3]}"),
                delete("/chat/grupos/50/participantes/3"),
                post("/chat/grupos/50/sair"));
    }

    @Test
    void semToken_403_semChegarNoService() throws Exception {
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
        verifyNoInteractions(grupos);
    }

    @Test
    @WithMockUser
    void semPermissaoOuNaoDono_403() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Só o dono do grupo pode fazer isso");
        when(grupos.criar(any())).thenThrow(negado);
        when(grupos.renomear(anyLong(), any())).thenThrow(negado);
        when(grupos.adicionar(anyLong(), anyList())).thenThrow(negado);
        when(grupos.remover(anyLong(), anyLong())).thenThrow(negado);
        doThrow(negado).when(grupos).sair(anyLong());
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser
    void entradaInvalida_400_semChegarNoService() throws Exception {
        mockMvc.perform(post("/chat/grupos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\" \",\"participantes\":[2]}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/chat/grupos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Fechamento\",\"participantes\":[]}")).andExpect(status().isBadRequest());
        mockMvc.perform(put("/chat/grupos/50").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"" + "x".repeat(81) + "\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(grupos);
    }
}
