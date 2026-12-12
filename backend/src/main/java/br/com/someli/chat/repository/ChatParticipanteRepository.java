package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatParticipante;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatParticipanteRepository extends JpaRepository<ChatParticipante, Long> {

    Optional<ChatParticipante> findByConversaIdAndUsuarioIdAndSaiuEmIsNull(Long conversaId, Long usuarioId);

    List<ChatParticipante> findByUsuarioIdAndSaiuEmIsNull(Long usuarioId);

    List<ChatParticipante> findByConversaIdAndSaiuEmIsNull(Long conversaId);

    List<ChatParticipante> findByConversaIdInAndSaiuEmIsNull(Collection<Long> conversaIds);
}
