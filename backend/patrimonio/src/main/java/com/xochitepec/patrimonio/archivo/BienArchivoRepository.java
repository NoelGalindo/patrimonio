package com.xochitepec.patrimonio.archivo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.xochitepec.patrimonio.depreciacion.TipoBienContable;

public interface BienArchivoRepository extends JpaRepository<BienArchivo, Long> {

    Optional<BienArchivo> findByTipoBienAndBienIdAndCategoria(TipoBienContable tipoBien, Long bienId,
            BienArchivo.Categoria categoria);

    List<BienArchivo> findByTipoBienAndCategoriaAndBienIdIn(TipoBienContable tipoBien, BienArchivo.Categoria categoria,
            Collection<Long> bienIds);

    List<BienArchivo> findByTipoBienAndBienId(TipoBienContable tipoBien, Long bienId);
}
