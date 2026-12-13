package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatFavorita;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatFavoritaRepository extends JpaRepository<ChatFavorita, Long> {

    Optional<ChatFavorita> findByUsuarioIdAndMensagemId(Long usuarioId, Long mensagemId);

    /** Ids das favoritas da pessoa nas conversas dadas (as de que ela ainda participa). */
    @Query("select f.mensagemId from ChatFavorita f, ChatMensagem m where f.mensagemId = m.id "
            + "and f.usuarioId = :usuarioId and m.conversaId in :conversaIds and m.apagadaEm is null")
    List<Long> idsDoUsuario(@Param("usuarioId") Long usuarioId, @Param("conversaIds") Collection<Long> conversaIds);

    @Query("select m from ChatFavorita f, ChatMensagem m where f.mensagemId = m.id and f.usuarioId = :usuarioId "
            + "and m.conversaId in :conversaIds and m.apagadaEm is null order by f.id desc")
    List<br.com.someli.chat.domain.ChatMensagem> mensagensDoUsuario(@Param("usuarioId") Long usuarioId,
                                                                     @Param("conversaIds") Collection<Long> conversaIds,
                                                                     Pageable pageable);
}
