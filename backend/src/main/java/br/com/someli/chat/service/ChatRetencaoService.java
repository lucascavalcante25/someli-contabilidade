package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.repository.ChatAnexoRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Tempo de guarda do chat. Zero desliga (padrão: nada é apagado sozinho).
 * anexos-dias: o arquivo sai do disco e a mensagem fica, mostrando "arquivo não disponível".
 * mensagens-dias: a mensagem sai inteira, com reações, recibos e anexos.
 */
@Service
public class ChatRetencaoService {

    private static final Logger log = LoggerFactory.getLogger(ChatRetencaoService.class);

    private final ChatAnexoRepository anexoRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatArquivos arquivos;
    private final Clock clock;
    private final int anexosDias;
    private final int mensagensDias;

    public ChatRetencaoService(ChatAnexoRepository anexoRepository,
                               ChatMensagemRepository mensagemRepository,
                               ChatArquivos arquivos,
                               Clock clock,
                               @Value("${app.chat.retencao.anexos-dias:0}") int anexosDias,
                               @Value("${app.chat.retencao.mensagens-dias:0}") int mensagensDias) {
        this.anexoRepository = anexoRepository;
        this.mensagemRepository = mensagemRepository;
        this.arquivos = arquivos;
        this.clock = clock;
        this.anexosDias = anexosDias;
        this.mensagensDias = mensagensDias;
    }

    @Scheduled(cron = "${app.chat.retencao.cron:0 30 3 * * *}", zone = "America/Sao_Paulo")
    @Transactional
    public int limpar() {
        int anexosApagados = 0;
        int mensagensApagadas = 0;
        Instant agora = Instant.now(clock);
        if (anexosDias > 0) {
            anexosApagados += apagarAnexosAntesDe(agora.minus(Duration.ofDays(anexosDias)));
        }
        if (mensagensDias > 0) {
            Instant limite = agora.minus(Duration.ofDays(mensagensDias));
            anexosApagados += apagarAnexosAntesDe(limite);
            mensagensApagadas = mensagemRepository.apagarAntesDe(limite);
        }
        if (anexosApagados > 0 || mensagensApagadas > 0) {
            log.info("Tempo de guarda do chat: {} anexo(s) e {} mensagem(ns) apagados", anexosApagados, mensagensApagadas);
        }
        return anexosApagados;
    }

    private int apagarAnexosAntesDe(Instant limite) {
        int total = 0;
        List<ChatAnexo> lote;
        while (!(lote = anexoRepository.findTop500ByEnviadoEmBeforeOrderByIdAsc(limite)).isEmpty()) {
            lote.forEach(a -> arquivos.apagar(a.getConversaId(), a.getNomeGerado(), a.getMiniatura()));
            anexoRepository.deleteAll(lote);
            total += lote.size();
        }
        return total;
    }
}
