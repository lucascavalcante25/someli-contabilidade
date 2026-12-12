package br.com.someli.chat.controller;

import br.com.someli.chat.service.ChatMensagemAcoesService;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatMensagemController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ChatMensagemControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private ChatMensagemAcoesService acoes;

    private List<RequestBuilder> todos() {
        return List.of(
                post("/chat/mensagens/5/reacoes").contentType(MediaType.APPLICATION_JSON).content("{\"emoji\":\"👍\"}"),
                put("/chat/mensagens/5").contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"novo\"}"),
                delete("/chat/mensagens/5"),
                post("/chat/mensagens/5/encaminhar").contentType(MediaType.APPLICATION_JSON).content("{\"conversaIds\":[2]}"));
    }

    @Test
    void semToken_403_semChegarNoService() throws Exception {
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
        verifyNoInteractions(acoes);
    }

    @Test
    @WithMockUser
    void semPermissaoOuForaDaConversa_403() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Você não participa desta conversa");
        when(acoes.reagir(anyLong(), any())).thenThrow(negado);
        when(acoes.editar(anyLong(), any())).thenThrow(negado);
        when(acoes.apagar(anyLong())).thenThrow(negado);
        when(acoes.encaminhar(anyLong(), anyList())).thenThrow(negado);
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Você não participa desta conversa"));
        }
    }

    @Test
    @WithMockUser
    void entradaInvalida_400_semChegarNoService() throws Exception {
        mockMvc.perform(post("/chat/mensagens/5/reacoes").contentType(MediaType.APPLICATION_JSON).content("{\"emoji\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/chat/mensagens/5").contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/chat/mensagens/5/encaminhar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"conversaIds\":[1,2,3,4,5,6]}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/chat/mensagens/5/encaminhar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"conversaIds\":[]}")).andExpect(status().isBadRequest());
        verifyNoInteractions(acoes);
    }
}
