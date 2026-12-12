package br.com.someli.chat.repository;

import br.com.someli.chat.domain.ChatReacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ChatReacaoRepository extends JpaRepository<ChatReacao, Long> {

    List<ChatReacao> findByMensagemIdInOrderByIdAsc(Collection<Long> mensagemIds);

    List<ChatReacao> findByMensagemIdAndUsuarioId(Long mensagemId, Long usuarioId);

    void deleteByMensagemId(Long mensagemId);
}
