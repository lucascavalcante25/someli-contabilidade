package br.com.someli.controller;

import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.security.JwtAuthenticationFilter;
import br.com.someli.security.JwtService;
import br.com.someli.service.NfeEntradaService;
import br.com.someli.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = NfeEntradaController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NfeEntradaControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private NfeEntradaService service;

    @Test
    void semToken_nenhumEndpointChegaAoService() throws Exception {
        mockMvc.perform(get("/clientes/7/nfe-entrada")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfe-entrada/notas").param("competencia", "2026-12")).andExpect(status().isForbidden());
        mockMvc.perform(post("/clientes/7/nfe-entrada/sincronizar")).andExpect(status().isForbidden());
        mockMvc.perform(put("/clientes/7/nfe-entrada/ativo").contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":true}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void semAlcada_status_403() throws Exception {
        when(service.status(anyLong())).thenThrow(new AcessoNegadoException("Sem alçada sobre este cliente"));
        mockMvc.perform(get("/clientes/7/nfe-entrada")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void semAlcada_notas_403() throws Exception {
        when(service.notas(anyLong(), anyString())).thenThrow(new AcessoNegadoException("Sem alçada sobre este cliente"));
        mockMvc.perform(get("/clientes/7/nfe-entrada/notas").param("competencia", "2026-12")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void semPermissao_sincronizar_403() throws Exception {
        when(service.sincronizarAgora(anyLong())).thenThrow(new AcessoNegadoException("Sem permissão: CLIENTES_EDITAR"));
        mockMvc.perform(post("/clientes/7/nfe-entrada/sincronizar")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void semPermissao_alterarAtivo_403() throws Exception {
        when(service.alterarAtivo(anyLong(), anyBoolean())).thenThrow(new AcessoNegadoException("Sem permissão: CLIENTES_EDITAR"));
        mockMvc.perform(put("/clientes/7/nfe-entrada/ativo").contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void alterarAtivo_semCampo_400() throws Exception {
        mockMvc.perform(put("/clientes/7/nfe-entrada/ativo").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void notas_semCompetencia_400() throws Exception {
        mockMvc.perform(get("/clientes/7/nfe-entrada/notas")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
