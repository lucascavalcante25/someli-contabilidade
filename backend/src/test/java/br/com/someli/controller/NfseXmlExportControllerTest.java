package br.com.someli.controller;

import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.security.JwtAuthenticationFilter;
import br.com.someli.security.JwtService;
import br.com.someli.service.NfseXmlExportService;
import br.com.someli.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = NfseXmlExportController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NfseXmlExportControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtService jwtService;
    @MockBean private UsuarioService usuarioService;
    @MockBean private NfseXmlExportService service;

    @Test
    void semToken_doCliente_nega() throws Exception {
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void semToken_daCompetencia_nega() throws Exception {
        mockMvc.perform(get("/nfse-xml/zip").param("competencia", "2026-11")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void semAlcada_doCliente_403() throws Exception {
        when(service.doCliente(anyLong(), anyString())).thenThrow(new AcessoNegadoException("Sem alçada sobre este cliente"));
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void semPermissao_daCompetencia_403() throws Exception {
        when(service.daCompetencia(anyString())).thenThrow(new AcessoNegadoException("Sem permissão"));
        mockMvc.perform(get("/nfse-xml/zip").param("competencia", "2026-11")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void semCompetencia_400() throws Exception {
        mockMvc.perform(get("/nfse-xml/zip")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void semNotas_204() throws Exception {
        when(service.doCliente(7L, "2026-11")).thenReturn(new NfseXmlExportService.Exportacao("x.zip", List.of()));
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser
    void comNotas_devolveZip() throws Exception {
        NfseXmlExportService.Exportacao exp = new NfseXmlExportService.Exportacao("nfse-2026-11-clientes.zip",
                List.of(new NfseXmlExportService.Item("prestadas/a.xml", Path.of("a.xml"))));
        when(service.daCompetencia("2026-11")).thenReturn(exp);
        when(service.zip(any())).thenReturn(new byte[]{80, 75});
        mockMvc.perform(get("/nfse-xml/zip").param("competencia", "2026-11"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"nfse-2026-11-clientes.zip\""));
    }
}
