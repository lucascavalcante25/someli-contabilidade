package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatArquivoConversaDTO;
import br.com.someli.chat.service.ChatAnexoService;
import br.com.someli.chat.service.ChatArquivoService;
import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.security.JwtAuthenticationFilter;
import br.com.someli.security.JwtService;
import br.com.someli.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatArquivoController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ChatArquivoControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private ChatArquivoService arquivo;

    private List<RequestBuilder> todos() {
        return List.of(
                get("/admin/chat/conversas"),
                get("/admin/chat/conversas/10"),
                get("/admin/chat/anexos/5"),
                get("/admin/chat/historico/7/arquivo"));
    }

    @Test
    void semToken_403_semChegarNoService() throws Exception {
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
        verifyNoInteractions(arquivo);
    }

    @Test
    @WithMockUser
    void semPermissao_403() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Sem permissão: CHAT_ARQUIVO_VER");
        when(arquivo.conversas(any())).thenThrow(negado);
        when(arquivo.detalhe(anyLong(), any())).thenThrow(negado);
        when(arquivo.baixarAnexo(anyLong())).thenThrow(negado);
        when(arquivo.baixarApagado(anyLong())).thenThrow(negado);
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Sem permissão: CHAT_ARQUIVO_VER"));
        }
    }

    @Test
    @WithMockUser
    void conversas_repassaABusca() throws Exception {
        when(arquivo.conversas("bru")).thenReturn(List.of(
                new ChatArquivoConversaDTO(10L, "DIRETA", "Ana e Bruno", List.of("Ana", "Bruno"), null, true)));
        mockMvc.perform(get("/admin/chat/conversas").param("busca", "bru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Ana e Bruno"))
                .andExpect(jsonPath("$[0].temHistorico").value(true));
    }

    @Test
    @WithMockUser
    void baixarApagado_sempreComoAnexo_semCache(@TempDir Path dir) throws Exception {
        Path f = Files.writeString(dir.resolve("x.pdf"), "%PDF-1.4");
        when(arquivo.baixarApagado(7L))
                .thenReturn(new ChatAnexoService.Download(f, "application/pdf", "nota\r\n\".pdf", false));
        mockMvc.perform(get("/admin/chat/historico/7/arquivo"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("nota___.pdf")))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
