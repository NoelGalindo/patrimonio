package com.xochitepec.patrimonio.archivo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.xochitepec.patrimonio.archivo.BienArchivo.Categoria;
import com.xochitepec.patrimonio.bien.BienBase;
import com.xochitepec.patrimonio.bien.historial.AccionHistorial;
import com.xochitepec.patrimonio.bien.historial.BienHistorial.Cambio;
import com.xochitepec.patrimonio.bien.historial.HistorialService;
import com.xochitepec.patrimonio.common.ApiException;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.traspaso.TraspasoDtos.UsuarioRef;

import lombok.RequiredArgsConstructor;

/**
 * Foto de los bienes muebles y PDF de documentación de inmuebles y vehículos: uno por bien; subir
 * otro lo reemplaza. El tipo se valida por el contenido del archivo, no por su nombre.
 */
@Service
@RequiredArgsConstructor
public class ArchivoService {

    public static final long MAX_FOTO = 10L * 1024 * 1024;
    public static final long MAX_PDF = 25L * 1024 * 1024;

    private final BienArchivoRepository archivos;
    private final AlmacenArchivos almacen;
    private final HistorialService historial;

    /** Resumen del archivo que viaja en la respuesta de cada bien. */
    public record ArchivoRef(String nombre, String contentType, long tamanoBytes, Instant subidoEn, UsuarioRef subidoPor) {

        static ArchivoRef de(BienArchivo a) {
            return a == null ? null
                    : new ArchivoRef(a.getNombreOriginal(), a.getContentType(), a.getTamanoBytes(), a.getSubidoEn(),
                            UsuarioRef.of(a.getSubidoPor()));
        }
    }

    /** Archivo listo para enviarse al navegador. */
    public record Descarga(Resource contenido, String nombre, String contentType, long tamanoBytes) {
    }

    /**
     * Guarda (o reemplaza) el archivo del bien. Con {@code registrarEnHistorial} queda una EDICION con
     * el nombre anterior y el nuevo (en el alta no hace falta: ya hay un ALTA).
     */
    @Transactional
    public ArchivoRef guardar(BienBase bien, TipoBienContable tipo, Categoria categoria, MultipartFile archivo,
            boolean registrarEnHistorial) {
        Validado v = validar(categoria, archivo);
        String ruta = tipo.name().toLowerCase(Locale.ROOT) + "/" + bien.getId() + "/" + UUID.randomUUID() + "." + v.extension();
        almacen.guardar(ruta, v.bytes());

        Optional<BienArchivo> anterior = archivos.findByTipoBienAndBienIdAndCategoria(tipo, bien.getId(), categoria);
        String nombreAnterior = anterior.map(BienArchivo::getNombreOriginal).orElse(null);
        BienArchivo a = anterior.orElseGet(BienArchivo::new);
        anterior.ifPresent(x -> almacen.borrarAlConfirmar(x.getRuta()));
        a.setTipoBien(tipo);
        a.setBienId(bien.getId());
        a.setCategoria(categoria);
        a.setNombreOriginal(v.nombre());
        a.setContentType(v.contentType());
        a.setTamanoBytes(v.bytes().length);
        a.setSha256(sha256(v.bytes()));
        a.setRuta(ruta);
        a.setSubidoPor(historial.usuarioActual());
        a.setSubidoEn(Instant.now());
        archivos.save(a);

        if (registrarEnHistorial) {
            String campo = categoria == Categoria.FOTO ? "foto" : "documento";
            historial.registrar(bien, tipo, AccionHistorial.EDICION,
                    categoria == Categoria.FOTO ? "Fotografía actualizada" : "Documentación PDF actualizada",
                    List.of(new Cambio(campo, nombreAnterior, v.nombre())));
        }
        return ArchivoRef.de(a);
    }

    @Transactional(readOnly = true)
    public Descarga descargar(TipoBienContable tipo, Long bienId, Categoria categoria) {
        BienArchivo a = archivos.findByTipoBienAndBienIdAndCategoria(tipo, bienId, categoria)
                .orElseThrow(() -> ApiException.noEncontrado(categoria == Categoria.FOTO ? "Foto" : "Documento"));
        if (!almacen.existe(a.getRuta())) {
            throw ApiException.noEncontrado("Archivo");
        }
        return new Descarga(almacen.leer(a.getRuta()), a.getNombreOriginal(), a.getContentType(), a.getTamanoBytes());
    }

    /** Archivo de cada bien de una página, en una sola consulta (bienId → archivo). */
    @Transactional(readOnly = true)
    public Map<Long, ArchivoRef> refs(TipoBienContable tipo, Categoria categoria, Collection<Long> bienIds) {
        if (bienIds.isEmpty()) {
            return Map.of();
        }
        return archivos.findByTipoBienAndCategoriaAndBienIdIn(tipo, categoria, bienIds).stream()
                .collect(Collectors.toMap(BienArchivo::getBienId, ArchivoRef::de));
    }

    /** Quita los archivos de un bien que se elimina definitivamente; devuelve sus nombres para la constancia. */
    @Transactional
    public List<String> eliminarDe(TipoBienContable tipo, Long bienId) {
        List<BienArchivo> lista = archivos.findByTipoBienAndBienId(tipo, bienId);
        lista.forEach(a -> almacen.borrarAlConfirmar(a.getRuta()));
        archivos.deleteAll(lista);
        return lista.stream().map(a -> a.getCategoria().name().toLowerCase(Locale.ROOT) + ": " + a.getNombreOriginal()).toList();
    }

    // ---------- Validación ----------

    private record Validado(byte[] bytes, String nombre, String contentType, String extension) {
    }

    private static Validado validar(Categoria categoria, MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw ApiException.solicitudInvalida(categoria == Categoria.FOTO ? "La foto del bien es obligatoria"
                    : "Selecciona el archivo PDF");
        }
        long max = categoria == Categoria.FOTO ? MAX_FOTO : MAX_PDF;
        if (archivo.getSize() > max) {
            throw ApiException.solicitudInvalida("El archivo pesa más de " + (max / (1024 * 1024)) + " MB");
        }
        byte[] bytes;
        try {
            bytes = archivo.getBytes();
        } catch (IOException e) {
            throw ApiException.solicitudInvalida("No se pudo leer el archivo");
        }
        String nombre = nombreSeguro(archivo.getOriginalFilename(), categoria);
        if (categoria == Categoria.DOCUMENTO) {
            if (!esPdf(bytes)) {
                throw ApiException.solicitudInvalida("El documento debe ser un archivo PDF");
            }
            return new Validado(bytes, nombre, "application/pdf", "pdf");
        }
        if (inicia(bytes, 0xFF, 0xD8, 0xFF)) {
            return new Validado(bytes, nombre, "image/jpeg", "jpg");
        }
        if (inicia(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return new Validado(bytes, nombre, "image/png", "png");
        }
        if (bytes.length > 12 && new String(bytes, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(bytes, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return new Validado(bytes, nombre, "image/webp", "webp");
        }
        throw ApiException.solicitudInvalida("La foto debe ser una imagen JPG, PNG o WEBP");
    }

    private static boolean esPdf(byte[] b) {
        // La firma %PDF- puede venir tras unos bytes basura al inicio (lo permite la especificación)
        int limite = Math.min(b.length, 1024);
        String inicio = new String(b, 0, limite, StandardCharsets.ISO_8859_1);
        return inicio.contains("%PDF-");
    }

    private static boolean inicia(byte[] b, int... firma) {
        if (b.length < firma.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if ((b[i] & 0xFF) != firma[i]) {
                return false;
            }
        }
        return true;
    }

    private static String nombreSeguro(String original, Categoria categoria) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (n.isEmpty()) {
            n = categoria == Categoria.FOTO ? "foto.jpg" : "documento.pdf";
        }
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
