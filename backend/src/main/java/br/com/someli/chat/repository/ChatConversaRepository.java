package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatConversa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ChatConversaRepository extends JpaRepository<ChatConversa, Long> {
    Optional<ChatConversa> findByChaveDireta(String chaveDireta);
}
