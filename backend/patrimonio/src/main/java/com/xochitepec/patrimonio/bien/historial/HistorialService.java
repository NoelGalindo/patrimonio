package com.xochitepec.patrimonio.bien.historial;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.xochitepec.patrimonio.bien.BienBase;
import com.xochitepec.patrimonio.bien.historial.BienHistorial.Cambio;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.security.CurrentUser;
import com.xochitepec.patrimonio.traspaso.TraspasoDtos.UsuarioRef;
import com.xochitepec.patrimonio.usuario.Usuario;
import com.xochitepec.patrimonio.usuario.UsuarioRepository;

import lombok.RequiredArgsConstructor;

/**
 * Registra el historial de cada bien y la "última modificación". Las ediciones se guardan campo por
 * campo comparando una foto del bien antes y después del cambio.
 */
@Service
@RequiredArgsConstructor
public class HistorialService {

    private final BienHistorialRepository historial;
    private final BienEliminadoRepository eliminados;
    private final UsuarioRepository usuarios;
    private final CurrentUser currentUser;

    public record CambioResponse(String campo, String anterior, String nuevo) {
    }

    public record HistorialResponse(Long id, AccionHistorial accion, Instant fecha, UsuarioRef usuario,
            String descripcion, List<CambioResponse> cambios) {
    }

    /** Usuario de la sesión actual (cargado: su nombre se lee al armar la respuesta, fuera de la transacción). */
    public Usuario usuarioActual() {
        return usuarios.findById(currentUser.get().id()).orElseThrow();
    }

    /** Marca el bien como modificado por el usuario actual y deja el evento en el historial. */
    @Transactional
    public void registrar(BienBase bien, TipoBienContable tipo, AccionHistorial accion, String descripcion,
            List<Cambio> cambios) {
        Usuario u = usuarioActual();
        bien.setActualizadoPor(u);
        BienHistorial h = new BienHistorial();
        h.setTipoBien(tipo);
        h.setBienId(bien.getId());
        h.setAccion(accion);
        h.setUsuario(u);
        h.setFecha(Instant.now());
        h.setDescripcion(descripcion);
        h.getCambios().addAll(cambios);
        historial.save(h);
    }

    /** Deja constancia de la eliminación definitiva (antes de borrar el registro del bien). */
    @Transactional
    public void registrarEliminacion(BienBase bien, TipoBienContable tipo, String justificacion, List<String> archivosBorrados) {
        BienEliminado e = new BienEliminado();
        e.setTipoBien(tipo);
        e.setBienId(bien.getId());
        e.setIdentificador(bien.identificador());
        e.setDescripcion(bien.descripcionCorta());
        e.setArea(bien.getArea() == null ? null : bien.getArea().getNombre());
        e.setJustificacion(justificacion.trim());
        e.setEliminadoPor(usuarioActual());
        e.setEliminadoEn(Instant.now());
        e.setCreadoPor(bien.getCreadoPor());
        e.setCreadoEn(bien.getCreadoEn());
        foto(bien).forEach((campo, valor) -> e.getDatos().add(new BienEliminado.Dato(campo, valor)));
        if (!archivosBorrados.isEmpty()) {
            e.getDatos().add(new BienEliminado.Dato("archivos", String.join(" · ", archivosBorrados)));
        }
        eliminados.save(e);
    }

    @Transactional(readOnly = true)
    public List<HistorialResponse> listar(TipoBienContable tipo, Long bienId) {
        return historial.findByTipoBienAndBienIdOrderByFechaDescIdDesc(tipo, bienId).stream()
                .map(h -> new HistorialResponse(h.getId(), h.getAccion(), h.getFecha(), UsuarioRef.of(h.getUsuario()),
                        h.getDescripcion(), h.getCambios().stream()
                                .map(c -> new CambioResponse(c.getCampo(), c.getAnterior(), c.getNuevo())).toList()))
                .toList();
    }

    /**
     * Foto de los datos capturables del bien como texto: área, cuenta contable y los campos propios
     * del tipo (los de auditoría y la baja quedan fuera).
     */
    public static Map<String, String> foto(BienBase entidad) {
        // Un bien cargado por relación puede ser un proxy: se leen los campos del objeto real
        BienBase bien = (BienBase) org.hibernate.Hibernate.unproxy(entidad);
        Map<String, String> f = new LinkedHashMap<>();
        f.put("area", bien.getArea() == null ? null : bien.getArea().getNombre());
        f.put("cuentaContable", bien.getCuentaContable() == null ? null
                : bien.getCuentaContable().getClave() + " — " + bien.getCuentaContable().getConcepto());
        for (Field campo : bien.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(campo.getModifiers())) {
                continue;
            }
            campo.setAccessible(true);
            try {
                f.put(campo.getName(), texto(campo.get(bien)));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return f;
    }

    /** Campos que cambiaron entre dos fotos, en el orden de la foto. */
    public static List<Cambio> diferencias(Map<String, String> antes, Map<String, String> despues) {
        List<Cambio> cambios = new ArrayList<>();
        despues.forEach((campo, nuevo) -> {
            String anterior = antes.get(campo);
            if (!Objects.equals(anterior, nuevo)) {
                cambios.add(new Cambio(campo, anterior, nuevo));
            }
        });
        return cambios;
    }

    private static String texto(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal d) {
            // 100 y 100.00 son el mismo valor
            return d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString();
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }
}
