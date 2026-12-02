package com.xochitepec.patrimonio.bien.historial;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.xochitepec.patrimonio.depreciacion.TipoBienContable;

public interface BienHistorialRepository extends JpaRepository<BienHistorial, Long> {

    List<BienHistorial> findByTipoBienAndBienIdOrderByFechaDescIdDesc(TipoBienContable tipoBien, Long bienId);
}
