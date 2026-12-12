package br.com.someli.service;

import br.com.someli.domain.EscritorioCertificado;
import br.com.someli.domain.NfseSyncEstado;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.domain.Usuario;
import br.com.someli.dto.EscritorioCertificadoDTO;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.integration.CertificadoA1ReaderTest;
import br.com.someli.repository.EscritorioCertificadoRepository;
import br.com.someli.repository.NfseSyncEstadoRepository;
import br.com.someli.security.CertificadoCrypto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EscritorioCertificadoServiceTest {

    @Mock private EscritorioCertificadoRepository repository;
    @Mock private NfseSyncEstadoRepository estadoRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private AuditLogService auditLogService;

    private final CertificadoCrypto crypto = new CertificadoCrypto(NfseAdnSyncServiceTest.CHAVE_MESTRA);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-11T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private EscritorioCertificadoService service;

    @BeforeEach
    void setUp() {
        service = novoService(crypto);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findById(EscritorioCertificado.ID_UNICO)).thenReturn(Optional.empty());
        Usuario u = new Usuario();
        u.setId(3L);
        when(authorizationService.currentUser()).thenReturn(u);
    }

    private EscritorioCertificadoService novoService(CertificadoCrypto c) {
        return new EscritorioCertificadoService(repository, estadoRepository, authorizationService, auditLogService, c, clock);
    }

    private static MockMultipartFile pfx(String fixture, String nome) throws IOException {
        return new MockMultipartFile("arquivo", nome, "application/x-pkcs12", CertificadoA1ReaderTest.fixture(fixture));
    }

    private EscritorioCertificado salvo() {
        ArgumentCaptor<EscritorioCertificado> captor = ArgumentCaptor.forClass(EscritorioCertificado.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    // ---------- autorização ----------

    @Test
    void salvar_semPermissao_negaSemLerArquivo() {
        doThrow(new AcessoNegadoException("Sem permissão"))
                .when(authorizationService).requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        assertThatThrownBy(() -> service.salvar(pfx("ecpf-52998224725.p12", "paty.pfx"), "teste123"))
                .isInstanceOf(AcessoNegadoException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void remover_semPermissao_nega() {
        doThrow(new AcessoNegadoException("Sem permissão"))
                .when(authorizationService).requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        assertThatThrownBy(() -> service.remover()).isInstanceOf(AcessoNegadoException.class);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void status_semPermissao_nega() {
        doThrow(new AcessoNegadoException("Sem permissão"))
                .when(authorizationService).requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        assertThatThrownBy(() -> service.status()).isInstanceOf(AcessoNegadoException.class);
    }

    // ---------- envio ----------

    @Test
    void salvarECpf_guardaCifradoComContextoProprio() throws IOException {
        EscritorioCertificadoDTO dto = service.salvar(pfx("ecpf-52998224725.p12", "paty.pfx"), "teste123");

        EscritorioCertificado c = salvo();
        assertThat(c.getTipo()).isEqualTo(EscritorioCertificado.E_CPF);
        assertThat(c.getDocumento()).isEqualTo("52998224725");
        assertThat(c.getTitular()).isEqualTo("PATRICIA TESTE");
        assertThat(c.getEnviadoPorId()).isEqualTo(3L);
        assertThat(new String(crypto.decifrar(c.getSenhaCifrada(), "escritorio"), StandardCharsets.UTF_8)).isEqualTo("teste123");
        assertThat(crypto.decifrar(c.getPfxCifrado(), "escritorio"))
                .isEqualTo(CertificadoA1ReaderTest.fixture("ecpf-52998224725.p12"));
        // Cifrado com outro contexto não abre como certificado de cliente.
        assertThatThrownBy(() -> crypto.decifrar(c.getPfxCifrado(), "cliente:1")).isInstanceOf(IllegalStateException.class);

        assertThat(dto.certificado().titular()).isEqualTo("PATRICIA TESTE");
        assertThat(dto.certificado().documento()).isEqualTo("***.982.247-**");
        assertThat(dto.certificado().tipo()).isEqualTo("E_CPF");
    }

    @Test
    void salvarECnpj_aceitaECnpjDoEscritorio() throws IOException {
        EscritorioCertificadoDTO dto = service.salvar(pfx("valido-11222333000181.p12", "escritorio.p12"), "teste123");

        assertThat(salvo().getTipo()).isEqualTo(EscritorioCertificado.E_CNPJ);
        assertThat(dto.certificado().documento()).isEqualTo("11.222.333/0001-81");
    }

    @Test
    void salvar_registraAuditoriaSemSenhaNemCpf() throws IOException {
        service.salvar(pfx("ecpf-52998224725.p12", "paty.pfx"), "teste123");

        ArgumentCaptor<String> detalhe = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).registrar(eq("CERTIFICADO_ESCRITORIO_ENVIADO"), eq("Escritorio"), eq("1"), isNull(),
                detalhe.capture());
        assertThat(detalhe.getValue()).contains("PATRICIA TESTE").doesNotContain("teste123").doesNotContain("52998224725");
    }

    @Test
    void salvarDeNovo_registraSubstituicao() throws IOException {
        EscritorioCertificado antigo = new EscritorioCertificado();
        when(repository.findById(EscritorioCertificado.ID_UNICO)).thenReturn(Optional.of(antigo));

        service.salvar(pfx("valido-11222333000181.p12", "escritorio.p12"), "teste123");

        verify(auditLogService).registrar(eq("CERTIFICADO_ESCRITORIO_SUBSTITUIDO"), anyString(), anyString(), any(), anyString());
    }

    @Test
    void salvarVencido_recusa() {
        assertThatThrownBy(() -> service.salvar(pfx("vencido-11222333000181.p12", "v.pfx"), "teste123"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("vencido");
        verify(repository, never()).save(any());
    }

    @Test
    void salvarSenhaErrada_recusa() {
        assertThatThrownBy(() -> service.salvar(pfx("ecpf-52998224725.p12", "paty.pfx"), "errada"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Senha incorreta ou arquivo de certificado inválido");
    }

    @Test
    void salvarExtensaoErrada_recusa() {
        assertThatThrownBy(() -> service.salvar(pfx("ecpf-52998224725.p12", "paty.txt"), "teste123"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining(".pfx");
    }

    @Test
    void salvarSemChaveMestra_recusa() {
        EscritorioCertificadoService semChave = novoService(new CertificadoCrypto(""));
        assertThatThrownBy(() -> semChave.salvar(pfx("ecpf-52998224725.p12", "paty.pfx"), "teste123"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("CERTIFICADO_CHAVE_MESTRA");
    }

    // ---------- remoção e situação ----------

    @Test
    void remover_apagaERegistra() {
        when(repository.existsById(EscritorioCertificado.ID_UNICO)).thenReturn(true);

        EscritorioCertificadoDTO dto = service.remover();

        verify(repository).deleteById(EscritorioCertificado.ID_UNICO);
        verify(auditLogService).registrar(eq("CERTIFICADO_ESCRITORIO_REMOVIDO"), eq("Escritorio"), eq("1"), isNull(), isNull());
        assertThat(dto.certificado()).isNull();
    }

    @Test
    void status_informaQuantosClientesUsamProcuracao() {
        when(estadoRepository.countByModoBusca(NfseSyncEstado.MODO_PROCURACAO)).thenReturn(4L);

        EscritorioCertificadoDTO dto = service.status();

        assertThat(dto.habilitado()).isTrue();
        assertThat(dto.certificado()).isNull();
        assertThat(dto.clientesPorProcuracao()).isEqualTo(4L);
    }
}
