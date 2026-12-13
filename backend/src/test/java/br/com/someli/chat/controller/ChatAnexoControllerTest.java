package br.com.someli.chat.controller;

import br.com.someli.chat.service.ChatAnexoService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatAnexoController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ChatAnexoControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private ChatAnexoService anexos;

    private static final MockMultipartFile ARQUIVO =
            new MockMultipartFile("arquivo", "nota.pdf", "application/pdf", "%PDF-1.4".getBytes());

    private List<RequestBuilder> todos() {
        return List.of(
                multipart("/chat/conversas/10/anexos").file(ARQUIVO),
                get("/chat/anexos/5"),
                get("/chat/conversas/10/anexos"),
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/chat/conversas/10/documentos")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"documentoId\":30,\"idEnvio\":\"d1\"}"));
    }

    @Test
    void semToken_403_semChegarNoService() throws Exception {
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden());
        }
        verifyNoInteractions(anexos);
    }

    @Test
    @WithMockUser
    void semPermissaoOuForaDaConversa_403() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Você não participa desta conversa");
        when(anexos.enviar(anyLong(), any(), any(), any(), any(), any(), any())).thenThrow(negado);
        when(anexos.baixar(anyLong(), anyBoolean())).thenThrow(negado);
        when(anexos.galeria(anyLong())).thenThrow(negado);
        when(anexos.enviarDocumento(anyLong(), anyLong(), any(), any())).thenThrow(negado);
        for (RequestBuilder r : todos()) {
            mockMvc.perform(r).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Você não participa desta conversa"));
        }
    }

    @Test
    @WithMockUser
    void baixar_cabecalhosSeguros_eNomeLimpo(@TempDir Path dir) throws Exception {
        Path f = Files.writeString(dir.resolve("x.csv"), "a;b");
        when(anexos.baixar(eq(5L), eq(false)))
                .thenReturn(new ChatAnexoService.Download(f, "text/csv", "Lista \"clientes\"\r\n.csv", false));
        mockMvc.perform(get("/chat/anexos/5"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/csv")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", containsString("sandbox")))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.not(containsString("\r"))));
    }

    @Test
    @WithMockUser
    void enviar_semArquivo_400() throws Exception {
        mockMvc.perform(multipart("/chat/conversas/10/anexos").param("legenda", "oi"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(anexos);
    }

    @Test
    @WithMockUser
    void enviarDocumento_semAlcadaSobreOCliente_403() throws Exception {
        when(anexos.enviarDocumento(eq(10L), eq(30L), any(), any()))
                .thenThrow(new AcessoNegadoException("Sem alçada sobre este cliente"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/chat/conversas/10/documentos")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"documentoId\":30,\"idEnvio\":\"d1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Sem alçada sobre este cliente"));
    }

    @Test
    @WithMockUser
    void enviarDocumento_semDocumento_400() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/chat/conversas/10/documentos")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(anexos);
    }
}
