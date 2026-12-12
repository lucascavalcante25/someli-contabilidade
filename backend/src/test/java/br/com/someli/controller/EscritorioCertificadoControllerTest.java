package br.com.someli.controller;

import br.com.someli.config.SecurityConfig;
import br.com.someli.dto.EscritorioCertificadoDTO;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.security.JwtAuthenticationFilter;
import br.com.someli.security.JwtService;
import br.com.someli.service.EscritorioCertificadoService;
import br.com.someli.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = EscritorioCertificadoController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class EscritorioCertificadoControllerTest {

    private static final String URL = "/configuracoes/certificado-escritorio";

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private EscritorioCertificadoService service;

    private static final MockMultipartFile ARQUIVO =
            new MockMultipartFile("arquivo", "a.pfx", "application/x-pkcs12", new byte[]{1, 2, 3});

    @Test
    void semToken_status_nega() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void semToken_enviar_nega() throws Exception {
        mockMvc.perform(multipart(URL).file(ARQUIVO).param("senha", "x")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void semToken_remover_nega() throws Exception {
        mockMvc.perform(delete(URL)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void logadoSemPermissao_status_403() throws Exception {
        when(service.status()).thenThrow(new AcessoNegadoException("Sem permissão: CERTIFICADO_A1_GERENCIAR"));
        mockMvc.perform(get(URL)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void logadoSemPermissao_enviar_403() throws Exception {
        when(service.salvar(any(), anyString())).thenThrow(new AcessoNegadoException("Sem permissão: CERTIFICADO_A1_GERENCIAR"));
        mockMvc.perform(multipart(URL).file(ARQUIVO).param("senha", "x")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void logadoSemPermissao_remover_403() throws Exception {
        when(service.remover()).thenThrow(new AcessoNegadoException("Sem permissão: CERTIFICADO_A1_GERENCIAR"));
        mockMvc.perform(delete(URL)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void enviar_semSenha_400() throws Exception {
        mockMvc.perform(multipart(URL).file(ARQUIVO)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void status_naoExpoeArquivoNemSenha() throws Exception {
        when(service.status()).thenReturn(new EscritorioCertificadoDTO(true,
                new EscritorioCertificadoDTO.Certificado("E_CPF", "***.982.247-**", "PATRICIA TESTE", null, false, null), 2));
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificado.titular").value("PATRICIA TESTE"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("pfx"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("senha"))));
    }
}
