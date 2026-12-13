package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NfeDfeEstado;
import br.com.someli.domain.NfeEntrada;
import br.com.someli.integration.CertificadoA1Reader;
import br.com.someli.integration.CertificadoRecusadoException;
import br.com.someli.integration.NfeDistribuicaoClient;
import br.com.someli.integration.NfeDistribuicaoResposta;
import br.com.someli.integration.NfeDistribuicaoXml;
import br.com.someli.integration.NfeResumo;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.NfeDfeEstadoRepository;
import br.com.someli.repository.NfeEntradaRepository;
import br.com.someli.security.CertificadoCrypto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Busca na SEFAZ (NFeDistribuicaoDFe) as NF-e em que o cliente é destinatário e guarda o resumo.
 * Nunca manifesta ciência: com isso a SEFAZ só entrega o resumo (resNFe), e o Fortes segue livre para
 * tratar a nota. Usa o A1 do próprio cliente (o da matriz vale para as filiais: mesmo CNPJ base).
 * Sem autorização de usuário: chamado pelo job ou por NfeEntradaService, que já autorizou.
 */
@Service
public class NfeEntradaSyncService {

    public record Resultado(String status, String mensagem, int novas, int canceladas) {
    }

    static final int MAX_PAGINAS = 20;
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Logger log = LoggerFactory.getLogger(NfeEntradaSyncService.class);

    private final NfeDfeEstadoRepository estadoRepository;
    private final ClienteCertificadoArquivoRepository certificadoRepository;
    private final NfeEntradaRepository notaRepository;
    private final CertificadoCrypto crypto;
    private final NfeDistribuicaoClient sefaz;
    private final Clock clock;
    private final Set<Long> emAndamento = ConcurrentHashMap.newKeySet();

    public NfeEntradaSyncService(NfeDfeEstadoRepository estadoRepository,
                                 ClienteCertificadoArquivoRepository certificadoRepository,
                                 NfeEntradaRepository notaRepository,
                                 CertificadoCrypto crypto,
                                 NfeDistribuicaoClient sefaz,
                                 Clock clock) {
        this.estadoRepository = estadoRepository;
        this.certificadoRepository = certificadoRepository;
        this.notaRepository = notaRepository;
        this.crypto = crypto;
        this.sefaz = sefaz;
        this.clock = clock;
    }

    public Resultado sincronizar(Long clienteId) {
        if (!emAndamento.add(clienteId)) {
            return new Resultado("EM_ANDAMENTO", "Já existe uma busca em andamento para este cliente.", 0, 0);
        }
        try {
            return executar(clienteId);
        } finally {
            emAndamento.remove(clienteId);
        }
    }

    private Resultado executar(Long clienteId) {
        NfeDfeEstado estado = estadoRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new IllegalStateException("Busca de NF-e não configurada para o cliente"));
        LocalDateTime agora = LocalDateTime.now(clock);
        estado.setUltimaConsulta(agora);
        // Qualquer desfecho sem documentos pendentes obriga a esperar 1 hora (NT 2014.002, 137 e 656).
        estado.setProximaConsulta(agora.plusHours(1));

        Cliente cliente = estado.getCliente();
        String cnpj = cliente.getCnpj() != null ? cliente.getCnpj().replaceAll("[^0-9A-Za-z]", "").toUpperCase() : "";
        if (cnpj.length() != 14) {
            return encerrar(estado, "ERRO", "O cliente precisa ter CNPJ cadastrado para buscar as NF-e.", 0, 0);
        }
        ClienteCertificadoArquivo cert = certificadoRepository.findByClienteId(clienteId).orElse(null);
        if (cert == null) {
            return encerrar(estado, "SEM_CERTIFICADO", "Envie o certificado A1 do cliente para buscar as NF-e.", 0, 0);
        }
        String contexto = NfseAdnSyncService.contexto(clienteId);
        byte[] pfx;
        char[] senha;
        try {
            pfx = crypto.decifrar(cert.getPfxCifrado(), contexto);
            senha = paraChars(crypto.decifrar(cert.getSenhaCifrada(), contexto));
        } catch (IllegalStateException e) {
            log.warn("NF-e SEFAZ: certificado não abre com a chave mestra atual (cliente {})", clienteId);
            return encerrar(estado, "ERRO",
                    "O certificado guardado não pôde ser aberto no servidor. Envie o certificado A1 de novo.", 0, 0);
        }

        int novas = 0;
        int canceladas = 0;
        try {
            CertificadoA1Reader.Info info = CertificadoA1Reader.ler(pfx, senha);
            if (info.cnpj() == null || !info.cnpj().regionMatches(0, cnpj, 0, 8)) {
                return encerrar(estado, "ERRO", "O certificado guardado é de outro CNPJ. A SEFAZ só entrega as NF-e "
                        + "com o A1 do próprio cliente (o da matriz vale para as filiais).", 0, 0);
            }
            if (info.vencido()) {
                return encerrar(estado, "ERRO", "O certificado A1 do cliente está vencido. Envie o novo certificado.", 0, 0);
            }
            KeyStore ks = CertificadoA1Reader.abrir(pfx, senha);

            for (int pagina = 0; pagina < MAX_PAGINAS; pagina++) {
                NfeDistribuicaoResposta resp = sefaz.consultar(ks, senha, cnpj, estado.getUltimoNsu());
                if (resp.consumoIndevido()) {
                    avancarNsu(estado, resp);
                    return encerrar(estado, "LIMITE", "A SEFAZ bloqueou novas consultas por 1 hora. "
                            + "A busca volta sozinha depois disso.", novas, canceladas);
                }
                if (resp.semDocumentos()) {
                    avancarNsu(estado, resp);
                    return encerrar(estado, "EM_DIA", mensagemEmDia(novas, canceladas), novas, canceladas);
                }
                if (!resp.comDocumentos()) {
                    return encerrar(estado, "ERRO", "SEFAZ recusou a consulta (" + resp.cStat() + " - "
                            + resp.xMotivo() + ").", novas, canceladas);
                }
                for (NfeDistribuicaoResposta.Documento doc : resp.documentos()) {
                    if (doc.nsu() > 0 && doc.nsu() <= estado.getUltimoNsu()) continue;
                    String schema = doc.schema() == null ? "" : doc.schema();
                    if (schema.startsWith("resNFe") || schema.startsWith("procNFe")) {
                        int r = gravar(cliente, doc);
                        if (r > 0) novas++;
                        if (r < 0) canceladas++;
                    } else if (schema.startsWith("resEvento") || schema.startsWith("procEvento")) {
                        if (cancelar(cliente, NfeDistribuicaoXml.chaveCancelada(doc.xml()))) canceladas++;
                    }
                }
                avancarNsu(estado, resp);
                estadoRepository.save(estado);
                if (resp.emDia()) {
                    return encerrar(estado, "EM_DIA", mensagemEmDia(novas, canceladas), novas, canceladas);
                }
            }
            // Ainda há documentos: segue na próxima rodada do job, com o ultNSU já guardado.
            estado.setProximaConsulta(agora.plusMinutes(5));
            return encerrar(estado, "EM_DIA", "Muitas notas: a busca continua na próxima rodada. "
                    + mensagemEmDia(novas, canceladas), novas, canceladas);
        } catch (IOException e) {
            boolean tls = causadoPorTls(e);
            log.warn("NF-e SEFAZ: falha de {} (cliente {}): {}", tls ? "TLS" : "conexão", clienteId,
                    e.getClass().getSimpleName());
            return encerrar(estado, "ERRO", tls
                    ? "A SEFAZ recusou a conexão com este certificado. Confira se é o A1 ICP-Brasil válido do cliente."
                    : "Sem conexão com a SEFAZ. Nova tentativa em 1 hora.", novas, canceladas);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return encerrar(estado, "ERRO", "Busca interrompida.", novas, canceladas);
        } catch (RuntimeException e) {
            log.warn("NF-e SEFAZ: falha na busca (cliente {}): {}", clienteId, e.getClass().getSimpleName());
            String msg = e instanceof br.com.someli.exception.RegraNegocioException ? e.getMessage()
                    : "Falha ao processar a resposta da SEFAZ. Nova tentativa em 1 hora.";
            return encerrar(estado, "ERRO", msg, novas, canceladas);
        } finally {
            Arrays.fill(senha, '\0');
            Arrays.fill(pfx, (byte) 0);
        }
    }

    /** 1 = nota nova; -1 = nota já conhecida que agora veio cancelada; 0 = nada mudou. */
    private int gravar(Cliente cliente, NfeDistribuicaoResposta.Documento doc) {
        Optional<NfeResumo> lido = NfeDistribuicaoXml.resumo(doc.xml());
        if (lido.isEmpty() || lido.get().chave() == null || !lido.get().chave().matches("[0-9A-Z]{44}")) {
            return 0;
        }
        NfeResumo r = lido.get();
        Optional<NfeEntrada> existente = notaRepository.findByClienteIdAndChave(cliente.getId(), r.chave());
        if (existente.isPresent()) {
            NfeEntrada n = existente.get();
            if (NfeResumo.CANCELADA.equals(r.situacao()) && !NfeResumo.CANCELADA.equals(n.getSituacao())) {
                n.setSituacao(NfeResumo.CANCELADA);
                notaRepository.save(n);
                return -1;
            }
            return 0;
        }
        NfeEntrada n = new NfeEntrada();
        n.setCliente(cliente);
        n.setChave(r.chave());
        n.setNsu(doc.nsu());
        n.setCnpjEmitente(corta(r.cnpjEmitente(), 14));
        n.setNomeEmitente(corta(r.nomeEmitente(), 120));
        n.setIeEmitente(corta(r.ieEmitente(), 20));
        n.setDataEmissao(r.dataEmissao());
        n.setTipoOperacao(r.tipoOperacao());
        n.setValorTotal(r.valorTotal());
        n.setProtocolo(corta(r.protocolo(), 20));
        n.setDataAutorizacao(r.dataAutorizacao());
        n.setSituacao(r.situacao());
        n.setCompetencia(r.dataEmissao() == null ? null
                : r.dataEmissao().atZoneSameInstant(FUSO).format(DateTimeFormatter.ofPattern("yyyy-MM")));
        n.setRecebidaEm(LocalDateTime.now(clock));
        notaRepository.save(n);
        return 1;
    }

    private boolean cancelar(Cliente cliente, Optional<String> chave) {
        return chave.flatMap(c -> notaRepository.findByClienteIdAndChave(cliente.getId(), c))
                .filter(n -> !NfeResumo.CANCELADA.equals(n.getSituacao()))
                .map(n -> {
                    n.setSituacao(NfeResumo.CANCELADA);
                    notaRepository.save(n);
                    return true;
                })
                .orElse(false);
    }

    private static void avancarNsu(NfeDfeEstado estado, NfeDistribuicaoResposta resp) {
        if (resp.ultNsu() > estado.getUltimoNsu()) estado.setUltimoNsu(resp.ultNsu());
        if (resp.maxNsu() > estado.getMaiorNsu()) estado.setMaiorNsu(resp.maxNsu());
    }

    private Resultado encerrar(NfeDfeEstado estado, String status, String mensagem, int novas, int canceladas) {
        estado.setUltimoStatus(status);
        estado.setUltimaMensagem(corta(mensagem, 500));
        estadoRepository.save(estado);
        return new Resultado(status, mensagem, novas, canceladas);
    }

    private static String mensagemEmDia(int novas, int canceladas) {
        if (novas == 0 && canceladas == 0) return "Nenhuma nota nova.";
        String texto = novas == 1 ? "1 nota nova" : novas + " notas novas";
        return canceladas > 0 ? texto + ", " + canceladas + " cancelada(s)." : texto + ".";
    }

    private static boolean causadoPorTls(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof javax.net.ssl.SSLException || t instanceof CertificadoRecusadoException) return true;
        }
        return false;
    }

    private static String corta(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    private static char[] paraChars(byte[] utf8) {
        CharBuffer cb = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(utf8));
        char[] out = Arrays.copyOf(cb.array(), cb.limit());
        Arrays.fill(utf8, (byte) 0);
        Arrays.fill(cb.array(), '\0');
        return out;
    }
}
