package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatConversa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ChatConversaRepository extends JpaRepository<ChatConversa, Long> {
    Optional<ChatConversa> findByChaveDireta(String chaveDireta);

    /** Grupo automático do setor (no máximo um por setor, garantido por índice único). */
    Optional<ChatConversa> findBySetor(String setor);
}
