package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatMensagem;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatMensagemRepository extends JpaRepository<ChatMensagem, Long> {

    Optional<ChatMensagem> findByRemetenteIdAndIdEnvio(Long remetenteId, String idEnvio);

    /** Página mais recente (ou anterior a um id), da mais nova para a mais antiga. */
    List<ChatMensagem> findByConversaIdOrderByIdDesc(Long conversaId, Pageable pageable);

    List<ChatMensagem> findByConversaIdAndIdLessThanOrderByIdDesc(Long conversaId, Long antesDe, Pageable pageable);

    /** O que chegou depois do último id visto: usado ao reconectar. */
    List<ChatMensagem> findByConversaIdAndIdGreaterThanOrderByIdAsc(Long conversaId, Long depoisDe, Pageable pageable);

    @Query("select m from ChatMensagem m where m.id in "
            + "(select max(m2.id) from ChatMensagem m2 where m2.conversaId in :conversaIds group by m2.conversaId)")
    List<ChatMensagem> findUltimasPorConversa(@Param("conversaIds") Collection<Long> conversaIds);
}
