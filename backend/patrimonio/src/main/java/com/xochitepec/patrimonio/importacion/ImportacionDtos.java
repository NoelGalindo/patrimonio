package com.xochitepec.patrimonio.importacion;

import java.util.List;

import com.xochitepec.patrimonio.bien.mueble.BienMuebleDtos.BienMuebleRequest;
import com.xochitepec.patrimonio.catalogo.CatalogoDtos.AreaRef;
import com.xochitepec.patrimonio.importacion.LectorInventarioMuebles.Omitida;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ImportacionDtos {

    private ImportacionDtos() {
    }

    /**
     * Fila lista para revisar. {@code datos} tiene la misma forma que el alta manual; su areaId viene
     * vacío (se elige uno para todo el archivo) y su cuentaContableId es la sugerida, o vacío.
     */
    public record FilaPrevia(int fila, BienMuebleRequest datos, String datosCompra, List<String> avisos) {
    }

    public record AnalisisResponse(String archivo, String hoja, String titulo, String areaEnTitulo,
            AreaRef areaSugerida, List<FilaPrevia> filas, List<Omitida> omitidas) {
    }

    public record FilaConfirmar(int fila, @NotNull @Valid BienMuebleRequest datos) {
    }

    public record ConfirmarRequest(
            @NotNull(message = "Elige el área a la que pertenecen los bienes") Long areaId,
            @Size(max = 250) String archivo,
            @NotEmpty(message = "No hay bienes por cargar") @Size(max = LectorInventarioMuebles.MAX_FILAS) List<@Valid FilaConfirmar> filas) {
    }

    public record ResultadoImportacion(int creados, List<Omitida> omitidas, Long areaId) {
    }
}
