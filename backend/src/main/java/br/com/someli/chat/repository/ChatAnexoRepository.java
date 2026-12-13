package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatAnexo;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface ChatAnexoRepository extends JpaRepository<ChatAnexo, Long> {

    List<ChatAnexo> findByMensagemIdIn(Collection<Long> mensagemIds);

    List<ChatAnexo> findByMensagemId(Long mensagemId);

    /** Galeria da conversa: só anexos de mensagens que não foram apagadas, do mais novo para o mais antigo. */
    @Query("select a from ChatAnexo a where a.conversaId = :conversaId and a.mensagemId is not null "
            + "and exists (select 1 from ChatMensagem m where m.id = a.mensagemId and m.apagadaEm is null) "
            + "order by a.id desc")
    List<ChatAnexo> galeria(@Param("conversaId") Long conversaId, Pageable pageable);

    List<ChatAnexo> findTop500ByEnviadoEmBeforeOrderByIdAsc(Instant limite);
}
