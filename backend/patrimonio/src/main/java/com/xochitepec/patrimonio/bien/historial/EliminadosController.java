package com.xochitepec.patrimonio.bien.historial;

import java.time.Instant;
import java.util.List;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.xochitepec.patrimonio.common.ApiException;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.traspaso.TraspasoDtos.UsuarioRef;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/** Bitácora de bienes eliminados definitivamente. Solo ADMINISTRADOR (ruta /api/admin). */
@RestController
@RequestMapping("/api/admin/bienes-eliminados")
@RequiredArgsConstructor
public class EliminadosController {

    private final BienEliminadoRepository eliminados;
    private final HistorialService historial;

    /** Cuerpo de la petición de eliminación definitiva. */
    public record EliminarRequest(
            @NotBlank(message = "La justificación es obligatoria")
            @Size(min = 10, max = 2000, message = "La justificación debe tener entre 10 y 2000 caracteres") String justificacion) {
    }

    public record DatoResponse(String campo, String valor) {
    }

    public record EliminadoResponse(Long id, TipoBienContable tipoBien, Long bienId, String identificador,
            String descripcion, String area, String justificacion, UsuarioRef eliminadoPor, Instant eliminadoEn,
            UsuarioRef creadoPor, Instant creadoEn, List<DatoResponse> datos) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<EliminadoResponse> listar() {
        return eliminados.findAllByOrderByEliminadoEnDesc().stream()
                .map(e -> new EliminadoResponse(e.getId(), e.getTipoBien(), e.getBienId(), e.getIdentificador(),
                        e.getDescripcion(), e.getArea(), e.getJustificacion(), UsuarioRef.of(e.getEliminadoPor()),
                        e.getEliminadoEn(), UsuarioRef.of(e.getCreadoPor()), e.getCreadoEn(),
                        e.getDatos().stream().map(d -> new DatoResponse(d.getCampo(), d.getValor())).toList()))
                .toList();
    }

    /** Historial que tenía el bien antes de eliminarse (se conserva). */
    @GetMapping("/{id}/historial")
    @Transactional(readOnly = true)
    public List<HistorialService.HistorialResponse> historialDe(@PathVariable Long id) {
        BienEliminado e = eliminados.findById(id).orElseThrow(() -> ApiException.noEncontrado("Registro de eliminación"));
        return historial.listar(e.getTipoBien(), e.getBienId());
    }
}
