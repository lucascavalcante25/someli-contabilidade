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

    /** Lista do modal de notas: inclui as que não têm XML em Docs. */
    @Query("select n from NotaFiscalImport n left join fetch n.documento d "
            + "where n.tipo = 'NFSE' and n.competencia = :competencia and n.cliente.id = :clienteId "
            + "order by n.dataEmissao desc, n.id desc")
    List<NotaFiscalImport> findNfsePorClienteECompetencia(@Param("clienteId") Long clienteId,
                                                          @Param("competencia") String competencia);

    List<NotaFiscalImport> findByClienteIdAndTipo(Long clienteId, String tipo);

    @Query("select n from NotaFiscalImport n join fetch n.cliente left join fetch n.documento where n.id = :id")
    Optional<NotaFiscalImport> findComDocumentoById(@Param("id") Long id);
}
