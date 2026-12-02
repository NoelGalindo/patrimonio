package com.xochitepec.patrimonio.bien.historial;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BienEliminadoRepository extends JpaRepository<BienEliminado, Long> {

    List<BienEliminado> findAllByOrderByEliminadoEnDesc();
}
