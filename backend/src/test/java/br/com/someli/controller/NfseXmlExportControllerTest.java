package br.com.someli.controller;

import br.com.someli.config.SecurityConfig;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.security.JwtAuthenticationFilter;
import br.com.someli.security.JwtService;
import br.com.someli.service.NfseDanfseService;
import br.com.someli.service.NfseXmlExportService;
import br.com.someli.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
    @MockBean private NfseDanfseService danfseService;

    @TempDir Path tmp;

    @Test
    void semToken_todosOsEndpoints_negam() throws Exception {
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/competencias")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/notas").param("competencia", "2026-11")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/notas/1/xml")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/notas/1/pdf")).andExpect(status().isForbidden());
        verifyNoInteractions(service, danfseService);
    }

    @Test
    @WithMockUser
    void semAlcadaOuPermissao_403() throws Exception {
        AcessoNegadoException negado = new AcessoNegadoException("Sem alçada sobre este cliente");
        when(service.doCliente(anyLong(), anyString(), any())).thenThrow(negado);
        when(service.competencias(anyLong())).thenThrow(negado);
        when(service.notas(anyLong(), anyString())).thenThrow(negado);
        when(service.arquivoXml(anyLong(), anyLong(), anyBoolean())).thenThrow(negado);
        when(danfseService.pdf(anyLong(), anyLong(), anyBoolean())).thenThrow(negado);
        mockMvc.perform(get("/clientes/7/nfse/notas/1/pdf")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/competencias")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/notas").param("competencia", "2026-11")).andExpect(status().isForbidden());
        mockMvc.perform(get("/clientes/7/nfse/notas/1/xml")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void downloadDeTodosOsClientes_naoExisteMais() throws Exception {
        mockMvc.perform(get("/nfse-xml/zip").param("competencia", "2026-11"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void semCompetencia_400() throws Exception {
        mockMvc.perform(get("/clientes/7/nfse-xml/zip")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void semNotas_204() throws Exception {
        when(service.doCliente(7L, "2026-11", null)).thenReturn(new NfseXmlExportService.Exportacao("x.zip", List.of()));
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser
    void zipSoDasSelecionadas() throws Exception {
        NfseXmlExportService.Exportacao exp = new NfseXmlExportService.Exportacao("nfse-11222333000181-2026-11.zip",
                List.of(new NfseXmlExportService.Item("prestadas/a.xml", Path.of("a.xml"))));
        when(service.doCliente(7L, "2026-11", List.of(1L, 2L))).thenReturn(exp);
        when(service.zip(any())).thenReturn(new byte[]{80, 75});
        mockMvc.perform(get("/clientes/7/nfse-xml/zip").param("competencia", "2026-11").param("ids", "1,2"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"nfse-11222333000181-2026-11.zip\""));
    }

    @Test
    @WithMockUser
    void xml_visualizarInline_baixarAttachment() throws Exception {
        Path arq = Files.writeString(tmp.resolve("n.xml"), "<NFSe/>");
        when(service.arquivoXml(eq(7L), eq(1L), anyBoolean()))
                .thenReturn(new NfseXmlExportService.Item("NFSe_1.xml", arq));
        mockMvc.perform(get("/clientes/7/nfse/notas/1/xml"))
                .andExpect(status().isOk())
                .andExpect(content().string("<NFSe/>"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mockMvc.perform(get("/clientes/7/nfse/notas/1/xml").param("download", "true"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
    }

    @Test
    @WithMockUser
    void pdf_inlineParaVer_attachmentParaBaixar() throws Exception {
        when(danfseService.pdf(eq(7L), eq(1L), anyBoolean()))
                .thenReturn(new NfseDanfseService.Pdf("NFSe_69_123.pdf", "%PDF-1.7".getBytes(), "SISTEMA"));
        mockMvc.perform(get("/clientes/7/nfse/notas/1/pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                .andExpect(header().string("X-Danfse-Origem", "SISTEMA"));
        mockMvc.perform(get("/clientes/7/nfse/notas/1/pdf").param("download", "true"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
    }

    @Test
    @WithMockUser
    void pdf_portalFora_502ComMensagem() throws Exception {
        when(danfseService.pdf(anyLong(), anyLong(), anyBoolean())).thenThrow(new br.com.someli.exception.ExternalApiException(
                org.springframework.http.HttpStatus.BAD_GATEWAY, "Portal Nacional indisponível"));
        mockMvc.perform(get("/clientes/7/nfse/notas/1/pdf"))
                .andExpect(status().isBadGateway())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message")
                        .value("Portal Nacional indisponível"));
    }
}
