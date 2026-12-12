package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatRecibo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ChatReciboRepository extends JpaRepository<ChatRecibo, Long> {

    List<ChatRecibo> findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(Long usuarioId, Collection<Long> mensagemIds);

    @Query("select r from ChatRecibo r, ChatMensagem m where m.id = r.mensagemId and r.usuarioId = :usuarioId "
            + "and m.conversaId = :conversaId and r.mensagemId <= :ateMensagemId and r.lidaEm is null")
    List<ChatRecibo> findNaoLidosAte(@Param("usuarioId") Long usuarioId,
                                     @Param("conversaId") Long conversaId,
                                     @Param("ateMensagemId") Long ateMensagemId);

    /** [conversaId, quantidade de não lidas, id da primeira não lida] por conversa do usuário. */
    @Query("select m.conversaId, count(r), min(r.mensagemId) from ChatRecibo r, ChatMensagem m "
            + "where m.id = r.mensagemId and r.usuarioId = :usuarioId and r.lidaEm is null and m.apagadaEm is null "
            + "group by m.conversaId")
    List<Object[]> contarNaoLidasPorConversa(@Param("usuarioId") Long usuarioId);

    /** [mensagemId, destinatários, entregues, lidas]. */
    @Query("select r.mensagemId, count(r), count(r.entregueEm), count(r.lidaEm) from ChatRecibo r "
            + "where r.mensagemId in :mensagemIds group by r.mensagemId")
    List<Object[]> resumirPorMensagem(@Param("mensagemIds") Collection<Long> mensagemIds);
}
