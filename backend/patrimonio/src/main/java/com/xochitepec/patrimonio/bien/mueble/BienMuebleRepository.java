package com.xochitepec.patrimonio.bien.mueble;

import com.xochitepec.patrimonio.bien.BienRepository;

public interface BienMuebleRepository extends BienRepository<BienMueble> {

    /** Números de inventario (en minúsculas y sin espacios a los lados) que ya existen, activos o de baja. */
    @org.springframework.data.jpa.repository.Query(
            "select lower(trim(b.noControlInventario)) from BienMueble b where lower(trim(b.noControlInventario)) in :numeros")
    java.util.List<String> numerosExistentes(
            @org.springframework.data.repository.query.Param("numeros") java.util.Collection<String> numeros);
}
