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

    Optional<ChatMensagem> findTopByConversaIdOrderByIdDesc(Long conversaId);

    /** Depois de limpar: só o que veio depois do ponto limpo. */
    List<ChatMensagem> findByConversaIdAndIdGreaterThanOrderByIdDesc(Long conversaId, Long depoisDe, Pageable pageable);

    List<ChatMensagem> findByConversaIdAndIdGreaterThanAndIdLessThanOrderByIdDesc(Long conversaId, Long depoisDe,
                                                                               Long antesDe, Pageable pageable);

    List<ChatMensagem> findByConversaIdAndIdLessThanEqualOrderByIdDesc(Long conversaId, Long ateId, Pageable pageable);

    /** Busca por texto (padrão já com curingas escapados), da mais nova para a mais antiga. */
    @Query("select m from ChatMensagem m where m.conversaId in :conversaIds and m.apagadaEm is null "
            + "and m.tipo <> 'SISTEMA' and lower(m.texto) like :padrao escape '\\' order by m.id desc")
    List<ChatMensagem> buscar(@Param("conversaIds") Collection<Long> conversaIds,
                              @Param("padrao") String padrao, Pageable pageable);

    /** O que chegou depois do último id visto: usado ao reconectar. */
    List<ChatMensagem> findByConversaIdAndIdGreaterThanOrderByIdAsc(Long conversaId, Long depoisDe, Pageable pageable);

    @Query("select m from ChatMensagem m where m.id in "
            + "(select max(m2.id) from ChatMensagem m2 where m2.conversaId in :conversaIds group by m2.conversaId)")
    List<ChatMensagem> findUltimasPorConversa(@Param("conversaIds") Collection<Long> conversaIds);

    /** Mensagens que citam o cliente, nas conversas dadas, das mais novas para as mais antigas. */
    @Query("select m from ChatMensagem m where m.clienteId = :clienteId and m.conversaId in :conversaIds "
            + "and m.apagadaEm is null order by m.id desc")
    List<ChatMensagem> doCliente(@Param("clienteId") Long clienteId,
                                 @Param("conversaIds") Collection<Long> conversaIds, Pageable pageable);

    /** Tempo de guarda: reações, recibos e anexos saem junto (ON DELETE CASCADE); respostas perdem a citação. */
    @org.springframework.data.jpa.repository.Modifying
    @Query("delete from ChatMensagem m where m.enviadaEm < :limite")
    int apagarAntesDe(@Param("limite") java.time.Instant limite);
}
