package com.xochitepec.patrimonio.importacion;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.xochitepec.patrimonio.importacion.ImportacionDtos.AnalisisResponse;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.ConfirmarRequest;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.ResultadoImportacion;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Carga de inventario desde Excel. Solo PATRIMONIO (quien captura bienes). */
@RestController
@RequestMapping("/api/importaciones/muebles")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PATRIMONIO')")
public class ImportacionController {

    private final ImportacionService service;

    /** Lee el archivo y devuelve la vista previa. No guarda nada. */
    @PostMapping(path = "/analizar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AnalisisResponse analizar(@RequestParam("archivo") MultipartFile archivo) {
        return service.analizar(archivo);
    }

    /** Crea los bienes revisados en una sola transacción. */
    @PostMapping("/confirmar")
    public ResultadoImportacion confirmar(@Valid @RequestBody ConfirmarRequest req) {
        return service.confirmar(req);
    }
}
