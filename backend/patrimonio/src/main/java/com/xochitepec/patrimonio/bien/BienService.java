package com.xochitepec.patrimonio.bien;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.multipart.MultipartFile;

import com.xochitepec.patrimonio.archivo.ArchivoService;
import com.xochitepec.patrimonio.archivo.BienArchivo;
import com.xochitepec.patrimonio.bien.historial.AccionHistorial;
import com.xochitepec.patrimonio.bien.historial.BienHistorial;
import com.xochitepec.patrimonio.bien.historial.HistorialService;
import com.xochitepec.patrimonio.catalogo.Area;
import com.xochitepec.patrimonio.catalogo.AreaRepository;
import com.xochitepec.patrimonio.common.ApiException;
import com.xochitepec.patrimonio.depreciacion.CalculadoraDepreciacion.PeriodoAnual;
import com.xochitepec.patrimonio.depreciacion.DepreciacionDtos.DepreciacionResumen;
import com.xochitepec.patrimonio.depreciacion.DepreciacionService;
import com.xochitepec.patrimonio.depreciacion.ReglaInicioDepreciacion;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.security.CurrentUser;
import com.xochitepec.patrimonio.security.UsuarioActual;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/**
 * Lógica común de los tres tipos de bien. Aquí se aplica la regla de visibilidad:
 * un USUARIO solo ve bienes de su propia área, sin importar los filtros que envíe el cliente.
 */
public abstract class BienService<E extends BienBase> {

    protected final BienRepository<E> repo;
    protected final AreaRepository areas;
    protected final CurrentUser currentUser;
    protected final DepreciacionService depreciacion;
    protected final HistorialService historial;
    protected final ArchivoService archivos;

    protected BienService(BienRepository<E> repo, AreaRepository areas, CurrentUser currentUser,
            DepreciacionService depreciacion, HistorialService historial, ArchivoService archivos) {
        this.repo = repo;
        this.areas = areas;
        this.currentUser = currentUser;
        this.depreciacion = depreciacion;
        this.historial = historial;
        this.archivos = archivos;
    }

    /** Arma la respuesta de un bien con su depreciación y su archivo (foto o PDF). */
    @FunctionalInterface
    public interface Mapeo<E, R> {
        R aplicar(E bien, DepreciacionResumen depreciacion, ArchivoService.ArchivoRef archivo);
    }

    /** Archivo propio del tipo: FOTO para muebles, DOCUMENTO (PDF) para inmuebles y vehículos. */
    protected abstract BienArchivo.Categoria categoriaArchivo();

    /** Nombre para mensajes de error ("Bien mueble", "Vehículo"...). */
    protected abstract String nombreRecurso();

    /** Atributos de texto en los que busca el parámetro `q`. */
    protected abstract List<String> camposBusqueda();

    /** Tipo de bien para validar que la cuenta contable le corresponda. */
    protected abstract TipoBienContable tipoContable();

    @Transactional(readOnly = true)
    public Page<E> listar(String q, Long areaId, Boolean activo, Pageable pageable) {
        UsuarioActual u = currentUser.get();
        // Para USUARIO se ignora el areaId recibido y se fuerza el área propia
        Long areaFiltro = u.esUsuario() ? u.areaId() : areaId;
        boolean soloActivos = activo == null || activo;
        String patron = (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";

        Specification<E> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (u.esUsuario() && areaFiltro == null) {
                ps.add(cb.disjunction()); // USUARIO sin área: no ve nada
            } else if (areaFiltro != null) {
                ps.add(cb.equal(root.get("area").get("id"), areaFiltro));
            }
            ps.add(cb.equal(root.get("activo"), soloActivos));
            if (patron != null) {
                List<Predicate> texto = new ArrayList<>();
                for (String campo : camposBusqueda()) {
                    Expression<String> exp = root.get(campo);
                    texto.add(cb.like(cb.lower(exp), patron));
                }
                ps.add(cb.or(texto.toArray(Predicate[]::new)));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        return repo.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public E obtener(Long id) {
        E bien = repo.findById(id).orElseThrow(() -> ApiException.noEncontrado(nombreRecurso()));
        verificarVisibilidad(bien);
        return bien;
    }

    @Transactional
    public E crear(E bien, Long areaId, Long cuentaContableId) {
        return crear(bien, areaId, cuentaContableId, "Alta del bien");
    }

    /** Alta con una descripción propia en el historial (p. ej. "Alta por importación de Excel"). */
    @Transactional
    public E crear(E bien, Long areaId, Long cuentaContableId, String descripcionHistorial) {
        bien.setArea(area(areaId));
        bien.setCuentaContable(depreciacion.cuentaAsignable(cuentaContableId, tipoContable()));
        bien.setCreadoPor(historial.usuarioActual());
        bien.setActualizadoPor(bien.getCreadoPor());
        E guardado = repo.saveAndFlush(bien);
        historial.registrar(guardado, tipoContable(), AccionHistorial.ALTA, descripcionHistorial, List.of());
        return guardado;
    }

    @Transactional
    public E actualizar(Long id, Long areaId, Long cuentaContableId, Consumer<E> cambios) {
        E bien = obtener(id);
        Map<String, String> antes = HistorialService.foto(bien);
        cambios.accept(bien);
        bien.setArea(area(areaId));
        bien.setCuentaContable(depreciacion.cuentaAsignable(cuentaContableId, tipoContable()));
        List<BienHistorial.Cambio> diferencias = HistorialService.diferencias(antes, HistorialService.foto(bien));
        // Guardar sin cambios no deja rastro ni cambia la "última modificación"
        if (!diferencias.isEmpty()) {
            historial.registrar(bien, tipoContable(), AccionHistorial.EDICION, null, diferencias);
        }
        return repo.saveAndFlush(bien);
    }

    /**
     * Convierte entidades en respuestas con su depreciación a hoy y su archivo. La regla y los archivos
     * se leen una sola vez para toda la página.
     */
    public <R> Function<E, R> respuestas(Collection<E> bienes, Mapeo<E, R> from) {
        ReglaInicioDepreciacion regla = depreciacion.reglaActual();
        java.time.LocalDate hoy = depreciacion.hoy();
        Map<Long, ArchivoService.ArchivoRef> refs = archivos.refs(tipoContable(), categoriaArchivo(),
                bienes.stream().map(BienBase::getId).toList());
        return b -> from.aplicar(b, depreciacion.resumen(b, regla, hoy), refs.get(b.getId()));
    }

    public <R> R respuesta(E bien, Mapeo<E, R> from) {
        return respuestas(List.of(bien), from).apply(bien);
    }

    /** Alta con su archivo en una sola transacción (si el archivo no es válido, no se crea el bien). */
    @Transactional
    public E crearConArchivo(E bien, Long areaId, Long cuentaContableId, MultipartFile archivo) {
        E guardado = crear(bien, areaId, cuentaContableId);
        archivos.guardar(guardado, tipoContable(), categoriaArchivo(), archivo, false);
        return guardado;
    }

    /** Sube o reemplaza la foto / el PDF del bien; queda en el historial. */
    @Transactional
    public ArchivoService.ArchivoRef subirArchivo(Long id, MultipartFile archivo) {
        E bien = obtener(id);
        ArchivoService.ArchivoRef ref = archivos.guardar(bien, tipoContable(), categoriaArchivo(), archivo, true);
        repo.saveAndFlush(bien);
        return ref;
    }

    /** Foto o PDF del bien, con las mismas reglas de visibilidad que el detalle. */
    @Transactional(readOnly = true)
    public ArchivoService.Descarga descargarArchivo(Long id) {
        return archivos.descargar(tipoContable(), obtener(id).getId(), categoriaArchivo());
    }

    /** Calendario anual de depreciación del bien (vacío si le falta información). */
    @Transactional(readOnly = true)
    public List<PeriodoAnual> calendario(Long id) {
        return depreciacion.calendario(obtener(id));
    }

    /** Baja lógica: el bien deja de aparecer en el inventario activo pero se conserva el registro. */
    @Transactional
    public void darDeBaja(Long id) {
        E bien = obtener(id);
        if (!bien.isActivo()) {
            return;
        }
        bien.setActivo(false);
        historial.registrar(bien, tipoContable(), AccionHistorial.BAJA, "Baja del bien", List.of());
    }

    /**
     * Elimina para siempre un bien dado de baja (solo ADMINISTRADOR, lo controla el controlador).
     * Antes deja constancia con la justificación y la foto de sus datos; su historial se conserva.
     */
    @Transactional
    public void eliminarDefinitivamente(Long id, String justificacion) {
        E bien = obtener(id);
        if (bien.isActivo()) {
            throw ApiException.conflicto("Solo se pueden eliminar bienes dados de baja; primero dalo de baja");
        }
        validarEliminacion(bien);
        List<String> nombresArchivos = archivos.eliminarDe(tipoContable(), bien.getId());
        historial.registrarEliminacion(bien, tipoContable(), justificacion, nombresArchivos);
        repo.delete(bien);
        repo.flush();
    }

    /** Restricciones propias del tipo de bien para eliminarlo (p. ej. traspasos). */
    protected void validarEliminacion(E bien) {
    }

    /** Historial del bien, del más reciente al más antiguo (mismas reglas de visibilidad que el detalle). */
    @Transactional(readOnly = true)
    public List<HistorialService.HistorialResponse> historial(Long id) {
        return historial.listar(tipoContable(), obtener(id).getId());
    }

    /** Un bien de otra área se reporta como inexistente (404) para no revelar su existencia. */
    protected void verificarVisibilidad(E bien) {
        UsuarioActual u = currentUser.get();
        if (u.esUsuario() && (u.areaId() == null || !u.areaId().equals(bien.getArea().getId()))) {
            throw ApiException.noEncontrado(nombreRecurso());
        }
    }

    protected Area area(Long areaId) {
        if (areaId == null) {
            throw ApiException.solicitudInvalida("El área es obligatoria");
        }
        return areas.findById(areaId).orElseThrow(() -> ApiException.solicitudInvalida("El área no existe"));
    }
}
