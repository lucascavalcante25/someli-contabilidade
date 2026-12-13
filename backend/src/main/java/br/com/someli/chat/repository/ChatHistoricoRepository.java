package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatHistorico;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ChatHistoricoRepository extends JpaRepository<ChatHistorico, Long> {

    List<ChatHistorico> findByMensagemIdInAndAcaoInOrderByIdAsc(Collection<Long> mensagemIds,
                                                                Collection<String> acoes);

    @Query("select distinct h.conversaId from ChatHistorico h")
    List<Long> conversasComHistorico();

    List<ChatHistorico> findByConversaIdAndAcaoInOrderByIdAsc(Long conversaId, Collection<String> acoes);
}
