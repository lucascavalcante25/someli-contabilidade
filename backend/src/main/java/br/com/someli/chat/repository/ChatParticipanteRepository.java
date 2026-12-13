package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatParticipante;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatParticipanteRepository extends JpaRepository<ChatParticipante, Long> {

    Optional<ChatParticipante> findByConversaIdAndUsuarioIdAndSaiuEmIsNull(Long conversaId, Long usuarioId);

    /** Inclui quem já saiu: voltar ao grupo reaproveita a linha (conversa e usuário são únicos). */
    Optional<ChatParticipante> findByConversaIdAndUsuarioId(Long conversaId, Long usuarioId);

    List<ChatParticipante> findByConversaId(Long conversaId);

    List<ChatParticipante> findByUsuarioIdAndSaiuEmIsNull(Long usuarioId);

    long countByUsuarioIdAndFixadaEmIsNotNullAndSaiuEmIsNull(Long usuarioId);

    List<ChatParticipante> findByConversaIdAndSaiuEmIsNull(Long conversaId);

    List<ChatParticipante> findByConversaIdIn(Collection<Long> conversaIds);

    List<ChatParticipante> findByConversaIdInAndSaiuEmIsNull(Collection<Long> conversaIds);
}
