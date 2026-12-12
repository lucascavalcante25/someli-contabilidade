package br.com.someli.chat.repository;

import br.com.someli.chat.domain.UsuarioPresenca;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioPresencaRepository extends JpaRepository<UsuarioPresenca, Long> {
}
