package com.xochitepec.patrimonio.bien.mueble;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.xochitepec.patrimonio.bien.mueble.BienMuebleDtos.BienMuebleRequest;
import com.xochitepec.patrimonio.bien.mueble.BienMuebleDtos.BienMuebleResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import com.xochitepec.patrimonio.archivo.ArchivoService;
import com.xochitepec.patrimonio.archivo.Descargas;
import com.xochitepec.patrimonio.bien.historial.EliminadosController.EliminarRequest;
import com.xochitepec.patrimonio.bien.historial.HistorialService;
import com.xochitepec.patrimonio.common.PageResponse;
import com.xochitepec.patrimonio.depreciacion.CalculadoraDepreciacion.PeriodoAnual;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/bienes/muebles")
@RequiredArgsConstructor
public class BienMuebleController {

    private final BienMuebleService service;

    @GetMapping
    public PageResponse<BienMuebleResponse> listar(@RequestParam(required = false) String q,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Boolean activo,
            @PageableDefault(size = 20, sort = "noControlInventario", direction = Sort.Direction.ASC) Pageable pageable) {
        var pagina = service.listar(q, areaId, activo, pageable);
        return PageResponse.of(pagina, service.respuestas(pagina.getContent(), BienMuebleResponse::from));
    }

    @GetMapping("/{id}")
    public BienMuebleResponse obtener(@PathVariable Long id) {
        return service.respuesta(service.obtener(id), BienMuebleResponse::from);
    }

    /** Alta con su foto (obligatoria): multipart con la parte "datos" (JSON) y la parte "foto". */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PATRIMONIO')")
    public BienMuebleResponse crear(@Valid @RequestPart("datos") BienMuebleRequest req,
            @RequestPart(value = "foto", required = false) MultipartFile foto) {
        BienMueble b = new BienMueble();
        req.aplicar(b);
        return service.respuesta(service.crearConArchivo(b, req.areaId(), req.cuentaContableId(), foto),
                BienMuebleResponse::from);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PATRIMONIO')")
    public BienMuebleResponse actualizar(@PathVariable Long id, @Valid @RequestBody BienMuebleRequest req) {
        return service.respuesta(service.actualizar(id, req.areaId(), req.cuentaContableId(), req::aplicar), BienMuebleResponse::from);
    }

    /** Foto del bien (mismas reglas de visibilidad que el detalle). */
    @GetMapping("/{id}/foto")
    public ResponseEntity<Resource> foto(@PathVariable Long id) {
        return Descargas.enLinea(service.descargarArchivo(id));
    }

    /** Reemplaza la foto; queda en el historial. */
    @PostMapping(path = "/{id}/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('PATRIMONIO')")
    public ArchivoService.ArchivoRef subirFoto(@PathVariable Long id, @RequestPart("archivo") MultipartFile archivo) {
        return service.subirArchivo(id, archivo);
    }

    /** Calendario anual de depreciación (mismas reglas de visibilidad que el detalle). */
    @GetMapping("/{id}/depreciacion")
    public List<PeriodoAnual> depreciacion(@PathVariable Long id) {
        return service.calendario(id);
    }

    /** Historial de cambios del bien: alta, ediciones campo por campo, bajas y traspasos. */
    @GetMapping("/{id}/historial")
    public List<HistorialService.HistorialResponse> historial(@PathVariable Long id) {
        return service.historial(id);
    }

    /** Eliminación definitiva de un bien dado de baja, con justificación. Solo el administrador. */
    @PostMapping("/{id}/eliminar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public void eliminarDefinitivamente(@PathVariable Long id, @Valid @RequestBody EliminarRequest req) {
        service.eliminarDefinitivamente(id, req.justificacion());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('PATRIMONIO')")
    public void darDeBaja(@PathVariable Long id) {
        service.darDeBaja(id);
    }
}
