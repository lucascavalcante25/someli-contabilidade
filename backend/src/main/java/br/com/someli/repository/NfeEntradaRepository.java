package br.com.someli.repository;

import br.com.someli.domain.NfeEntrada;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NfeEntradaRepository extends JpaRepository<NfeEntrada, Long> {

    Optional<NfeEntrada> findByClienteIdAndChave(Long clienteId, String chave);

    List<NfeEntrada> findByClienteIdAndCompetenciaOrderByDataEmissaoDescIdDesc(Long clienteId, String competencia);
}
