package br.com.someli.repository;

import br.com.someli.domain.NotaFiscalImport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NotaFiscalImportRepository extends JpaRepository<NotaFiscalImport, Long> {

    boolean existsByChaveAcesso(String chaveAcesso);

    Optional<NotaFiscalImport> findByChaveAcesso(String chaveAcesso);

    List<NotaFiscalImport> findByClienteIdOrderByDataEmissaoDescCreatedAtDesc(Long clienteId);

    List<NotaFiscalImport> findByClienteIdAndCompetenciaOrderByDataEmissaoDesc(Long clienteId, String competencia);

    long countByClienteIdAndOrigem(Long clienteId, String origem);

    /** NFS-e da competência que ainda têm o XML em Docs (exportação em ZIP). */
    @Query("select n from NotaFiscalImport n join fetch n.cliente c join fetch n.documento d "
            + "where n.tipo = 'NFSE' and n.competencia = :competencia and c.id = :clienteId "
            + "order by n.dataEmissao, n.id")
    List<NotaFiscalImport> findNfseComArquivoPorClienteECompetencia(@Param("clienteId") Long clienteId,
                                                                   @Param("competencia") String competencia);

    @Query("select n from NotaFiscalImport n join fetch n.cliente c join fetch n.documento d "
            + "where n.tipo = 'NFSE' and n.competencia = :competencia "
            + "order by c.razaoSocial, c.id, n.dataEmissao, n.id")
    List<NotaFiscalImport> findNfseComArquivoPorCompetencia(@Param("competencia") String competencia);
}
