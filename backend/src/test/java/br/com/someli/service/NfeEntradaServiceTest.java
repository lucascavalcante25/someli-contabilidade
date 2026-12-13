package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NfeDfeEstado;
import br.com.someli.domain.NfeEntrada;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.dto.NfeEntradaDTO;
import br.com.someli.dto.NfeEntradaStatusDTO;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.NfeDfeEstadoRepository;
import br.com.someli.repository.NfeEntradaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NfeEntradaServiceTest {

    @Mock private ClienteRepository clienteRepository;
    @Mock private ClienteCertificadoArquivoRepository certificadoRepository;
    @Mock private NfeDfeEstadoRepository estadoRepository;
    @Mock private NfeEntradaRepository notaRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private AuditLogService auditLogService;
    @Mock private NfeEntradaSyncService syncService;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-13T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final LocalDateTime agora = LocalDateTime.now(clock);
    private NfeEntradaService service;
    private Cliente cliente;

    @BeforeEach
    void setUp() {
        service = new NfeEntradaService(clienteRepository, certificadoRepository, estadoRepository, notaRepository,
                authorizationService, auditLogService, syncService, clock, true);
        cliente = new Cliente();
        cliente.setId(7L);
        cliente.setCnpj("11222333000181");
        when(clienteRepository.findById(7L)).thenReturn(Optional.of(cliente));
        when(estadoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(certificadoRepository.findByClienteId(7L)).thenReturn(Optional.of(new ClienteCertificadoArquivo()));
    }

    private NfeDfeEstado estado(String status, LocalDateTime proxima) {
        NfeDfeEstado e = new NfeDfeEstado();
        e.setCliente(cliente);
        e.setAtivo(true);
        e.setUltimoStatus(status);
        e.setProximaConsulta(proxima);
        when(estadoRepository.findByClienteId(7L)).thenReturn(Optional.of(e));
        return e;
    }

    @Test
    void status_exigeAlcadaEPermissaoDeVer() {
        doThrow(new AcessoNegadoException("Sem alçada")).when(authorizationService).requireCompanyAccess(7L);
        assertThatThrownBy(() -> service.status(7L)).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(notaRepository);
    }

    @Test
    void status_semEstado_mostraDesligada() {
        NfeEntradaStatusDTO s = service.status(7L);
        verify(authorizationService).requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        assertThat(s.ativo()).isFalse();
        assertThat(s.temCertificado()).isTrue();
        assertThat(s.agendamentoLigado()).isTrue();
    }

    @Test
    void ligar_semCertificado_recusa() {
        when(certificadoRepository.findByClienteId(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.alterarAtivo(7L, true)).isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("certificado A1");
    }

    @Test
    void ligar_criaEstado_eAudita() {
        NfeEntradaStatusDTO s = service.alterarAtivo(7L, true);
        verify(authorizationService).requirePermission(PermissaoCodigo.CLIENTES_EDITAR);
        verify(authorizationService).requireCompanyAccess(7L);
        verify(auditLogService).registrar(eq("NFE_ENTRADA_LIGADA"), eq("Cliente"), eq("7"), any(), any());
        assertThat(s.ativo()).isTrue();
    }

    @Test
    void buscarAgora_dentroDaHoraDeEsperaDaSefaz_naoConsulta() {
        estado("EM_DIA", agora.plusMinutes(40));
        NfeEntradaSyncService.Resultado r = service.sincronizarAgora(7L);
        assertThat(r.status()).isEqualTo("EM_DIA");
        assertThat(r.mensagem()).contains("12:40");
        verify(syncService, never()).sincronizar(anyLong());
    }

    @Test
    void buscarAgora_bloqueadoPelaSefaz_recusa() {
        estado("LIMITE", agora.plusMinutes(30));
        assertThatThrownBy(() -> service.sincronizarAgora(7L)).isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("12:30");
        verify(syncService, never()).sincronizar(anyLong());
    }

    @Test
    void buscarAgora_depoisDaEspera_consulta() {
        estado("EM_DIA", agora.minusMinutes(1));
        when(syncService.sincronizar(7L)).thenReturn(new NfeEntradaSyncService.Resultado("EM_DIA", "ok", 2, 0));
        assertThat(service.sincronizarAgora(7L).novas()).isEqualTo(2);
    }

    @Test
    void buscarAgora_aposErro_consultaMesmoAntesDaHora() {
        estado("ERRO", agora.plusMinutes(50));
        when(syncService.sincronizar(7L)).thenReturn(new NfeEntradaSyncService.Resultado("EM_DIA", "ok", 0, 0));
        service.sincronizarAgora(7L);
        verify(syncService).sincronizar(7L);
    }

    @Test
    void buscarAgora_aposErroHaPoucosMinutos_esperaCincoMinutos() {
        NfeDfeEstado e = estado("ERRO", agora.plusMinutes(58));
        e.setUltimaConsulta(agora.minusMinutes(2));
        assertThatThrownBy(() -> service.sincronizarAgora(7L)).isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("12:03");
        verify(syncService, never()).sincronizar(anyLong());
    }

    @Test
    void buscarAgora_semPermissao_naoConsulta() {
        doThrow(new AcessoNegadoException("Sem permissão")).when(authorizationService)
                .requirePermission(PermissaoCodigo.CLIENTES_EDITAR);
        assertThatThrownBy(() -> service.sincronizarAgora(7L)).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(syncService);
    }

    @Test
    void notas_daCompetencia() {
        NfeEntrada n = new NfeEntrada();
        n.setId(3L);
        n.setChave("35261299999999000191550010000012341000012345");
        n.setNomeEmitente("FORNECEDOR");
        n.setValorTotal(new BigDecimal("10.00"));
        n.setSituacao("AUTORIZADA");
        when(notaRepository.findByClienteIdAndCompetenciaOrderByDataEmissaoDescIdDesc(7L, "2026-12")).thenReturn(List.of(n));

        List<NfeEntradaDTO> lista = service.notas(7L, "2026-12");

        verify(authorizationService).requireCompanyAccess(7L);
        assertThat(lista).singleElement().satisfies(d -> {
            assertThat(d.numero()).isEqualTo("1234");
            assertThat(d.serie()).isEqualTo("1");
            assertThat(d.nomeEmitente()).isEqualTo("FORNECEDOR");
        });
    }

    @Test
    void notas_competenciaInvalida_recusa() {
        assertThatThrownBy(() -> service.notas(7L, "2026-13' or 1=1")).isInstanceOf(RegraNegocioException.class);
        verify(notaRepository, never()).findByClienteIdAndCompetenciaOrderByDataEmissaoDescIdDesc(anyLong(), anyString());
    }
}
