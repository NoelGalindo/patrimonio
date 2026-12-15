package com.xochitepec.patrimonio.importacion;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.xochitepec.patrimonio.bien.mueble.BienMueble;
import com.xochitepec.patrimonio.bien.mueble.BienMuebleDtos.BienMuebleRequest;
import com.xochitepec.patrimonio.bien.mueble.BienMuebleRepository;
import com.xochitepec.patrimonio.bien.mueble.BienMuebleService;
import com.xochitepec.patrimonio.catalogo.Area;
import com.xochitepec.patrimonio.catalogo.AreaRepository;
import com.xochitepec.patrimonio.catalogo.CatalogoDtos.AreaRef;
import com.xochitepec.patrimonio.common.ApiException;
import com.xochitepec.patrimonio.depreciacion.CuentaContable;
import com.xochitepec.patrimonio.depreciacion.CuentaContableRepository;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.AnalisisResponse;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.ConfirmarRequest;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.FilaConfirmar;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.FilaPrevia;
import com.xochitepec.patrimonio.importacion.ImportacionDtos.ResultadoImportacion;
import com.xochitepec.patrimonio.importacion.LectorInventarioMuebles.Fila;
import com.xochitepec.patrimonio.importacion.LectorInventarioMuebles.Omitida;
import com.xochitepec.patrimonio.importacion.LectorInventarioMuebles.Resultado;

import lombok.RequiredArgsConstructor;

/**
 * Carga de inventario de bienes muebles desde Excel en dos pasos: analizar (no guarda nada) y
 * confirmar (crea todo en una transacción). Un inventario que ya existe se omite y se reporta.
 */
@Service
@RequiredArgsConstructor
public class ImportacionService {

    private final BienMuebleRepository muebles;
    private final BienMuebleService muebleService;
    private final AreaRepository areas;
    private final CuentaContableRepository cuentas;

    public AnalisisResponse analizar(MultipartFile archivo) {
        String nombre = nombreValido(archivo);
        Resultado r;
        try (InputStream in = archivo.getInputStream()) {
            r = LectorInventarioMuebles.leer(in);
        } catch (IOException e) {
            throw ApiException.solicitudInvalida("No se pudo leer el archivo");
        } catch (LectorInventarioMuebles.FormatoInvalido e) {
            throw ApiException.solicitudInvalida(e.getMessage());
        }

        Map<String, Long> cuentaPorClave = new HashMap<>();
        for (CuentaContable c : cuentas.findByTipoBienAndActivoTrueAndVidaUtilAniosNotNullOrderByClaveAsc(TipoBienContable.MUEBLE)) {
            cuentaPorClave.put(c.getClave(), c.getId());
        }

        List<Omitida> omitidas = new ArrayList<>(r.omitidas());
        Set<String> existentes = new HashSet<>(existentes(r.filas().stream().map(Fila::noControlInventario).toList()));
        Map<String, Integer> vistos = new HashMap<>();
        List<FilaPrevia> filas = new ArrayList<>();
        for (Fila f : r.filas()) {
            String clave = clave(f.noControlInventario());
            if (existentes.contains(clave)) {
                omitidas.add(new Omitida(f.fila(), f.noControlInventario(), f.descripcion(), "Ya existe en el sistema"));
                continue;
            }
            Integer primera = vistos.putIfAbsent(clave, f.fila());
            if (primera != null) {
                omitidas.add(new Omitida(f.fila(), f.noControlInventario(), f.descripcion(),
                        "Número repetido en el archivo (ya viene en la fila " + primera + ")"));
                continue;
            }
            String sugerida = SugerenciaCuenta.sugerir(f.descripcion());
            BienMuebleRequest datos = new BienMuebleRequest(f.noControlInventario(), f.descripcion(), f.marca(),
                    f.modelo(), f.serie(), f.especificaciones(), f.ubicacion(), f.estado(), f.servidorPublico(),
                    f.cargo(), f.fechaResguardo(), f.documentoSoporte(), f.noFactura(), f.expedidaPor(),
                    f.fechaFactura(), f.costo(), null, sugerida == null ? null : cuentaPorClave.get(sugerida));
            filas.add(new FilaPrevia(f.fila(), datos, f.datosCompra(), f.avisos()));
        }
        omitidas.sort(Comparator.comparingInt(Omitida::fila));

        Area sugerida = areaSugerida(r.areaEnTitulo(), r.ubicacionFrecuente());
        return new AnalisisResponse(nombre, r.hoja(), r.titulo(), r.areaEnTitulo(),
                sugerida == null ? null : AreaRef.from(sugerida), filas, omitidas);
    }

    /** Crea todos los bienes en una sola transacción: si uno falla, no se guarda ninguno. */
    @Transactional
    public ResultadoImportacion confirmar(ConfirmarRequest req) {
        if (req.filas().isEmpty()) {
            throw ApiException.solicitudInvalida("No hay bienes por cargar");
        }
        String descripcion = "Alta por importación de Excel (" + recortar(req.archivo(), 200) + ")";
        Set<String> existentes = new HashSet<>(
                existentes(req.filas().stream().map(f -> f.datos().noControlInventario()).toList()));
        Set<String> vistos = new HashSet<>();
        List<Omitida> omitidas = new ArrayList<>();
        int creados = 0;
        for (FilaConfirmar f : req.filas()) {
            BienMuebleRequest d = f.datos();
            String clave = clave(d.noControlInventario());
            // Se vuelve a revisar: alguien pudo capturar el mismo número mientras se revisaba la vista previa
            if (existentes.contains(clave) || !vistos.add(clave)) {
                omitidas.add(new Omitida(f.fila(), d.noControlInventario(), d.descripcion(), "Ya existe en el sistema"));
                continue;
            }
            BienMueble b = new BienMueble();
            d.aplicar(b);
            try {
                muebleService.crear(b, req.areaId(), d.cuentaContableId(), descripcion);
            } catch (ApiException e) {
                throw new ApiException(e.getStatus(), "Fila " + f.fila() + " (" + d.noControlInventario() + "): "
                        + e.getMessage() + ". No se cargó ningún bien.");
            }
            creados++;
        }
        return new ResultadoImportacion(creados, omitidas, req.areaId());
    }

    private List<String> existentes(List<String> numeros) {
        List<String> claves = numeros.stream().map(ImportacionService::clave).distinct().toList();
        return claves.isEmpty() ? List.of() : muebles.numerosExistentes(claves);
    }

    private static String clave(String inventario) {
        return inventario == null ? "" : inventario.trim().toLowerCase(Locale.ROOT);
    }

    /** El área registrada que más se parece al título del Excel (o a la ubicación más frecuente). */
    private Area areaSugerida(String areaEnTitulo, String ubicacion) {
        Area mejor = null;
        double mejorPuntaje = 0.5;
        for (Area a : areas.findAll()) {
            double p = Math.max(parecido(a.getNombre(), areaEnTitulo), parecido(a.getNombre(), ubicacion));
            if (p > mejorPuntaje) {
                mejor = a;
                mejorPuntaje = p;
            }
        }
        return mejor;
    }

    /** Proporción de palabras del nombre del área que aparecen en el texto (sin acentos, sin palabras vacías). */
    static double parecido(String nombreArea, String texto) {
        if (nombreArea == null || texto == null) {
            return 0;
        }
        Set<String> area = palabras(nombreArea);
        Set<String> t = palabras(texto);
        if (area.isEmpty()) {
            return 0;
        }
        long comunes = area.stream().filter(t::contains).count();
        return (double) comunes / area.size();
    }

    private static Set<String> palabras(String s) {
        Set<String> vacias = Set.of("DE", "DEL", "LA", "LAS", "EL", "LOS", "Y", "E", "A", "EN", "AREA", "DIRECCION");
        Set<String> r = new HashSet<>();
        for (String p : java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).split("[^A-Z0-9]+")) {
            if (!p.isBlank() && !vacias.contains(p)) {
                r.add(p);
            }
        }
        return r;
    }

    private static String nombreValido(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw ApiException.solicitudInvalida("Selecciona un archivo de Excel");
        }
        String nombre = archivo.getOriginalFilename() == null ? "archivo.xlsx" : archivo.getOriginalFilename();
        String n = nombre.toLowerCase(Locale.ROOT);
        if (!n.endsWith(".xlsx") && !n.endsWith(".xls")) {
            throw ApiException.solicitudInvalida("El archivo debe ser de Excel (.xlsx o .xls)");
        }
        return nombre;
    }

    private static String recortar(String s, int max) {
        if (s == null) {
            return "Excel";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
