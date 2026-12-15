package com.xochitepec.patrimonio.bien.inmueble;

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

import com.xochitepec.patrimonio.bien.inmueble.BienInmuebleDtos.BienInmuebleRequest;
import com.xochitepec.patrimonio.bien.inmueble.BienInmuebleDtos.BienInmuebleResponse;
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
@RequestMapping("/api/bienes/inmuebles")
@RequiredArgsConstructor
public class BienInmuebleController {

    private final BienInmuebleService service;

    @GetMapping
    public PageResponse<BienInmuebleResponse> listar(@RequestParam(required = false) String q,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Boolean activo,
            @PageableDefault(size = 20, sort = "noExpediente", direction = Sort.Direction.ASC) Pageable pageable) {
        var pagina = service.listar(q, areaId, activo, pageable);
        return PageResponse.of(pagina, service.respuestas(pagina.getContent(), BienInmuebleResponse::from));
    }

    @GetMapping("/{id}")
    public BienInmuebleResponse obtener(@PathVariable Long id) {
        return service.respuesta(service.obtener(id), BienInmuebleResponse::from);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PATRIMONIO')")
    public BienInmuebleResponse crear(@Valid @RequestBody BienInmuebleRequest req) {
        BienInmueble b = new BienInmueble();
        req.aplicar(b);
        return service.respuesta(service.crear(b, req.areaId(), req.cuentaContableId()), BienInmuebleResponse::from);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PATRIMONIO')")
    public BienInmuebleResponse actualizar(@PathVariable Long id, @Valid @RequestBody BienInmuebleRequest req) {
        return service.respuesta(service.actualizar(id, req.areaId(), req.cuentaContableId(), req::aplicar), BienInmuebleResponse::from);
    }

    /** PDF con la documentación del bien (mismas reglas de visibilidad que el detalle). */
    @GetMapping("/{id}/documento")
    public ResponseEntity<Resource> documento(@PathVariable Long id) {
        return Descargas.enLinea(service.descargarArchivo(id));
    }

    /** Sube o reemplaza el PDF de documentación; queda en el historial. */
    @PostMapping(path = "/{id}/documento", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('PATRIMONIO')")
    public ArchivoService.ArchivoRef subirDocumento(@PathVariable Long id, @RequestPart("archivo") MultipartFile archivo) {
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
