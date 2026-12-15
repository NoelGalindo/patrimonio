package com.xochitepec.patrimonio.importacion;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;

/**
 * Lee el formato de inventario de bienes muebles de la Dirección de Patrimonio ("INVENTARIO BIENES
 * MUEBLES / &lt;ÁREA&gt;"): encabezado institucional, encabezados en dos filas, datos y bloque de firmas.
 * Las columnas se reconocen por el texto del encabezado (no por su letra) y las celdas combinadas
 * se expanden. Las hojas TRASPASOS y BAJAS se ignoran. Lógica pura, sin Spring.
 */
public final class LectorInventarioMuebles {

    public static final int MAX_FILAS = 2000;

    /** Un bien leído del archivo, ya interpretado. */
    public record Fila(int fila, String noControlInventario, String descripcion, String marca, String modelo,
            String serie, String especificaciones, String ubicacion, String estado, String servidorPublico,
            String cargo, LocalDate fechaResguardo, String documentoSoporte, String noFactura, String expedidaPor,
            LocalDate fechaFactura, BigDecimal costo, String datosCompra, List<String> avisos) {
    }

    /** Fila del archivo que no se puede cargar y por qué. */
    public record Omitida(int fila, String noControlInventario, String descripcion, String motivo) {
    }

    public record Resultado(String hoja, String titulo, String areaEnTitulo, String ubicacionFrecuente,
            List<Fila> filas, List<Omitida> omitidas) {
    }

    /** Error de formato del archivo (se muestra tal cual al usuario). */
    public static class FormatoInvalido extends RuntimeException {
        public FormatoInvalido(String mensaje) {
            super(mensaje);
        }
    }

    private enum Columna {
        INVENTARIO, DESCRIPCION, MARCA_MODELO, SERIE, ESPECIFICACIONES, UBICACION, ESTADO, SERVIDOR, CARGO,
        FECHA_RESGUARDO, DATOS_COMPRA, COSTO
    }

    private static final Pattern FECHA = Pattern.compile("(\\d{1,2})/(\\d{1,2})/(\\d{2,4})");
    private static final Pattern FACTURA = Pattern.compile("\\b(FACTURA|FACT|FAC|FOLIO)\\.?\\s*(?:NO\\.?\\s*)?:?\\s*([A-Z0-9][A-Z0-9-]*)");
    private static final Pattern FIN_PROVEEDOR = Pattern.compile("\\b(FACTURA|FACT|FAC|FOLIO|RESGUARDO|VALE|TRASPASO|ALTA)\\b");

    private LectorInventarioMuebles() {
    }

    public static Resultado leer(InputStream entrada) {
        try (Workbook libro = WorkbookFactory.create(entrada)) {
            Sheet hoja = hojaDeInventario(libro);
            return leerHoja(hoja);
        } catch (IOException | org.apache.poi.EmptyFileException | org.apache.poi.UnsupportedFileFormatException e) {
            throw new FormatoInvalido("No se pudo leer el archivo: debe ser un Excel (.xlsx o .xls) válido");
        }
    }

    private static Sheet hojaDeInventario(Workbook libro) {
        for (Sheet h : libro) {
            String n = normalizar(h.getSheetName());
            if (!n.contains("TRASPASO") && !n.contains("BAJA")) {
                return h;
            }
        }
        throw new FormatoInvalido("El archivo no tiene una hoja de inventario (solo TRASPASOS o BAJAS)");
    }

    private static Resultado leerHoja(Sheet hoja) {
        Map<Long, Object> combinadas = celdasCombinadas(hoja);
        int filaEncabezado = -1;
        for (int r = hoja.getFirstRowNum(); r <= Math.min(hoja.getLastRowNum(), 40) && filaEncabezado < 0; r++) {
            Row fila = hoja.getRow(r);
            if (fila == null) {
                continue;
            }
            for (Cell c : fila) {
                if (normalizar(texto(valor(hoja, combinadas, r, c.getColumnIndex()))).contains("CONTROLDEINVENTARIO")) {
                    filaEncabezado = r;
                    break;
                }
            }
        }
        if (filaEncabezado < 0) {
            throw new FormatoInvalido(
                    "No se encontró la fila de encabezados (\"N. DE CONTROL DE INVENTARIO\"); revisa que sea el formato de inventario de bienes muebles");
        }

        Map<Columna, Integer> columnas = mapearColumnas(hoja, combinadas, filaEncabezado);
        if (!columnas.containsKey(Columna.INVENTARIO) || !columnas.containsKey(Columna.DESCRIPCION)) {
            throw new FormatoInvalido("Faltan las columnas de número de inventario o de descripción del artículo");
        }

        String titulo = titulo(hoja, combinadas, filaEncabezado);
        List<Fila> filas = new ArrayList<>();
        List<Omitida> omitidas = new ArrayList<>();
        Map<String, Integer> ubicaciones = new HashMap<>();
        int vacias = 0;
        for (int r = filaEncabezado + 1; r <= hoja.getLastRowNum(); r++) {
            if (esFirmas(hoja, combinadas, r)) {
                break;
            }
            String inventario = limpio(texto(dato(hoja, combinadas, r, columnas, Columna.INVENTARIO)));
            String descripcion = limpio(texto(dato(hoja, combinadas, r, columnas, Columna.DESCRIPCION)));
            if (inventario == null && descripcion == null) {
                // La segunda fila de encabezados y filas en blanco se saltan; muchas seguidas = fin
                if (++vacias >= 10 && !filas.isEmpty()) {
                    break;
                }
                continue;
            }
            vacias = 0;
            if (normalizar(inventario).contains("CONTROLDEINVENTARIO")) {
                continue; // segunda fila de encabezados (celda combinada con la de arriba)
            }
            int numero = r + 1; // número de fila como lo ve el usuario en Excel
            if (inventario == null) {
                omitidas.add(new Omitida(numero, null, descripcion, "Falta el número de control de inventario"));
                continue;
            }
            if (descripcion == null) {
                omitidas.add(new Omitida(numero, inventario, null, "Falta la descripción del artículo"));
                continue;
            }
            if (filas.size() >= MAX_FILAS) {
                throw new FormatoInvalido("El archivo tiene más de " + MAX_FILAS + " bienes; divídelo en varios archivos");
            }
            Fila f = interpretar(numero, inventario, descripcion, hoja, combinadas, r, columnas);
            if (f.ubicacion() != null) {
                ubicaciones.merge(f.ubicacion(), 1, Integer::sum);
            }
            filas.add(f);
        }
        String ubicacionFrecuente = ubicaciones.entrySet().stream().max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey).orElse(null);
        return new Resultado(hoja.getSheetName(), titulo, areaDelTitulo(titulo), ubicacionFrecuente, filas, omitidas);
    }

    private static Fila interpretar(int numero, String inventario, String descripcion, Sheet hoja,
            Map<Long, Object> combinadas, int r, Map<Columna, Integer> columnas) {
        List<String> avisos = new ArrayList<>();

        String marca = null;
        String modelo = null;
        String marcaModelo = sinDato(limpio(texto(dato(hoja, combinadas, r, columnas, Columna.MARCA_MODELO))));
        if (marcaModelo != null) {
            String[] partes = marcaModelo.split("\\s+", 2);
            if (partes.length == 1 && marcaModelo.indexOf('-') > 0) {
                partes = marcaModelo.split("-", 2);
            }
            marca = partes[0];
            modelo = partes.length > 1 ? limpio(partes[1]) : null;
        }

        String estadoTexto = limpio(texto(dato(hoja, combinadas, r, columnas, Columna.ESTADO)));
        String estado = estado(estadoTexto);
        if (estadoTexto != null && estado == null) {
            avisos.add("Estado \"" + estadoTexto + "\" no reconocido");
            estado = estadoTexto.toUpperCase(Locale.ROOT);
        }

        LocalDate fechaResguardo = fecha(dato(hoja, combinadas, r, columnas, Columna.FECHA_RESGUARDO));

        Object compraCelda = dato(hoja, combinadas, r, columnas, Columna.DATOS_COMPRA);
        String datosCompra = limpio(texto(compraCelda));
        String documentoSoporte = null;
        String noFactura = null;
        String expedidaPor = null;
        LocalDate fechaFactura = compraCelda instanceof Double ? fecha(compraCelda) : null;
        if (datosCompra != null && fechaFactura == null) {
            String m = datosCompra.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (m.contains("SIN FACTURA")) {
                documentoSoporte = "SIN FACTURA";
            } else {
                Matcher fm = FECHA.matcher(m);
                int finFecha = 0;
                if (fm.find() && fm.start() < 3) {
                    fechaFactura = fechaDeTexto(fm.group());
                    finFecha = fm.end();
                }
                Matcher fac = FACTURA.matcher(m);
                if (fac.find()) {
                    noFactura = fac.group(2);
                }
                expedidaPor = proveedor(m, finFecha, fac);
                documentoSoporte = (fechaFactura != null || noFactura != null) ? "FACTURA" : null;
            }
        }
        if (fechaFactura == null) {
            avisos.add(fechaResguardo != null ? "Sin fecha de factura: se deprecia desde la fecha de resguardo"
                    : "Sin fecha de factura ni de resguardo: no calculará depreciación");
        }

        BigDecimal costo = importe(dato(hoja, combinadas, r, columnas, Columna.COSTO));
        if (costo == null) {
            avisos.add("Sin costo");
        }

        // Lo que no se pudo separar de "datos de compra" se conserva en las especificaciones
        String especificaciones = limpio(texto(dato(hoja, combinadas, r, columnas, Columna.ESPECIFICACIONES)));
        if (datosCompra != null && !"SIN FACTURA".equals(documentoSoporte)) {
            especificaciones = (especificaciones == null ? "" : especificaciones + " · ") + "Datos de compra: " + datosCompra;
        }

        return new Fila(numero, corto(inventario, 60, avisos), corto(descripcion, 300, avisos),
                corto(marca, 120, avisos), corto(modelo, 120, avisos),
                corto(sinDato(limpio(texto(dato(hoja, combinadas, r, columnas, Columna.SERIE)))), 120, avisos),
                especificaciones,
                corto(limpio(texto(dato(hoja, combinadas, r, columnas, Columna.UBICACION))), 250, avisos),
                estado,
                corto(limpio(texto(dato(hoja, combinadas, r, columnas, Columna.SERVIDOR))), 200, avisos),
                corto(limpio(texto(dato(hoja, combinadas, r, columnas, Columna.CARGO))), 200, avisos),
                fechaResguardo, documentoSoporte, corto(noFactura, 60, avisos), corto(expedidaPor, 200, avisos),
                fechaFactura, costo, datosCompra, List.copyOf(avisos));
    }

    /** Nombre del proveedor: el texto entre la fecha y "FAC/FOLIO", o el que sigue al número de factura. */
    private static String proveedor(String m, int finFecha, Matcher fac) {
        String antes = fac.find(0) ? m.substring(finFecha, fac.start()) : m.substring(finFecha);
        antes = antes.replaceAll("[^A-ZÁÉÍÓÚÑ ]", " ").trim();
        if (antes.length() >= 3) {
            return antes.replaceAll("\\s+", " ");
        }
        if (fac.find(0)) {
            String despues = m.substring(fac.end());
            Matcher fin = FIN_PROVEEDOR.matcher(despues);
            if (fin.find()) {
                despues = despues.substring(0, fin.start());
            }
            despues = despues.replaceAll("[^A-ZÁÉÍÓÚÑ ]", " ").trim().replaceAll("\\s+", " ");
            return despues.length() >= 3 ? despues : null;
        }
        return null;
    }

    private static Map<Columna, Integer> mapearColumnas(Sheet hoja, Map<Long, Object> combinadas, int r) {
        Map<Columna, Integer> mapa = new HashMap<>();
        Row arriba = hoja.getRow(r);
        int ultima = Math.max(arriba.getLastCellNum(), hoja.getRow(r + 1) == null ? 0 : hoja.getRow(r + 1).getLastCellNum());
        for (int c = 0; c < ultima; c++) {
            String sub = normalizar(texto(valor(hoja, combinadas, r + 1, c)));
            String principal = normalizar(texto(valor(hoja, combinadas, r, c)));
            // El subencabezado (fila de abajo) es más específico cuando existe y es distinto
            String h = !sub.isEmpty() && !sub.equals(principal) ? sub : principal;
            Columna col = columnaDe(h);
            if (col != null) {
                mapa.putIfAbsent(col, c);
            }
        }
        return mapa;
    }

    private static Columna columnaDe(String h) {
        if (h.isEmpty()) {
            return null;
        }
        if (h.contains("CONTROLDEINVENTARIO") || h.equals("NOINVENTARIO") || h.contains("NUMERODEINVENTARIO")) {
            return Columna.INVENTARIO;
        }
        if (h.contains("DESCRIPCION")) return Columna.DESCRIPCION;
        if (h.contains("MARCA")) return Columna.MARCA_MODELO;
        if (h.contains("SERIE")) return Columna.SERIE;
        if (h.contains("ESPECIFICACION")) return Columna.ESPECIFICACIONES;
        if (h.contains("UBICACION")) return Columna.UBICACION;
        if (h.contains("ESTADO")) return Columna.ESTADO;
        if (h.contains("SERVIDOR") || h.contains("NOMBRE")) return Columna.SERVIDOR;
        if (h.contains("CARGO")) return Columna.CARGO;
        if (h.contains("RESGUARDO")) return Columna.FECHA_RESGUARDO;
        if (h.contains("COMPRA")) return Columna.DATOS_COMPRA;
        if (h.contains("COSTO") || h.contains("IMPORTE")) return Columna.COSTO;
        return null;
    }

    /** Título del formato, p. ej. "INVENTARIO BIENES MUEBLES /REGIDURÍA DE …". */
    private static String titulo(Sheet hoja, Map<Long, Object> combinadas, int hasta) {
        for (int r = hoja.getFirstRowNum(); r < hasta; r++) {
            Row fila = hoja.getRow(r);
            if (fila == null) {
                continue;
            }
            for (Cell c : fila) {
                String t = limpio(texto(valor(hoja, combinadas, r, c.getColumnIndex())));
                if (t != null && t.toUpperCase(Locale.ROOT).contains("INVENTARIO") && t.contains("/")) {
                    return t.replaceAll("\\s+", " ");
                }
            }
        }
        return null;
    }

    /** "INVENTARIO BIENES MUEBLES /REGIDURÍA DE X (SEPTIEMBRE DEL 2026)" → "REGIDURÍA DE X". */
    static String areaDelTitulo(String titulo) {
        if (titulo == null || !titulo.contains("/")) {
            return null;
        }
        String a = titulo.substring(titulo.indexOf('/') + 1).replaceAll("\\(.*?\\)", "").trim();
        return a.isEmpty() ? null : a;
    }

    private static boolean esFirmas(Sheet hoja, Map<Long, Object> combinadas, int r) {
        Row fila = hoja.getRow(r);
        if (fila == null) {
            return false;
        }
        for (Cell c : fila) {
            String t = normalizar(texto(valor(hoja, combinadas, r, c.getColumnIndex())));
            if (t.startsWith("1ALFIRMAR") || t.startsWith("ALFIRMAR")) {
                return true;
            }
        }
        return false;
    }

    // ---------- Celdas ----------

    private static Object dato(Sheet hoja, Map<Long, Object> combinadas, int r, Map<Columna, Integer> cols, Columna col) {
        Integer c = cols.get(col);
        return c == null ? null : valor(hoja, combinadas, r, c);
    }

    /** Valor de una celda; si está dentro de un rango combinado, el de su celda superior izquierda. */
    private static Object valor(Sheet hoja, Map<Long, Object> combinadas, int r, int c) {
        Long clave = ((long) r << 20) | c;
        if (combinadas.containsKey(clave)) {
            return combinadas.get(clave);
        }
        Row fila = hoja.getRow(r);
        return fila == null ? null : leerCelda(fila.getCell(c));
    }

    private static Map<Long, Object> celdasCombinadas(Sheet hoja) {
        Map<Long, Object> mapa = new HashMap<>();
        for (CellRangeAddress rango : hoja.getMergedRegions()) {
            Row primera = hoja.getRow(rango.getFirstRow());
            Object v = primera == null ? null : leerCelda(primera.getCell(rango.getFirstColumn()));
            if (rango.getNumberOfCells() > 5000) {
                continue; // rangos enormes (decorativos) no afectan los datos
            }
            for (int r = rango.getFirstRow(); r <= rango.getLastRow(); r++) {
                for (int c = rango.getFirstColumn(); c <= rango.getLastColumn(); c++) {
                    mapa.put(((long) r << 20) | c, v);
                }
            }
        }
        return mapa;
    }

    private static Object leerCelda(Cell celda) {
        if (celda == null) {
            return null;
        }
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType() : celda.getCellType();
        return switch (tipo) {
            case STRING -> celda.getStringCellValue();
            case NUMERIC -> celda.getNumericCellValue();
            case BOOLEAN -> String.valueOf(celda.getBooleanCellValue());
            default -> null;
        };
    }

    private static String texto(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Double d) {
            // 664 y no 664.0
            return d == Math.rint(d) ? String.valueOf(d.longValue()) : BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
        }
        return v.toString();
    }

    private static LocalDate fecha(Object v) {
        if (v instanceof Double d) {
            // Número de serie de Excel (días desde 1900); fuera de rango razonable no es fecha
            if (d > 1000 && d < 80000) {
                return DateUtil.getLocalDateTime(d).toLocalDate();
            }
            return null;
        }
        String t = limpio(texto(v));
        if (t == null) {
            return null;
        }
        if (t.matches("\\d{4,5}(\\.0+)?")) {
            return fecha(Double.valueOf(t));
        }
        Matcher m = FECHA.matcher(t);
        return m.find() ? fechaDeTexto(m.group()) : null;
    }

    private static LocalDate fechaDeTexto(String ddmmaaaa) {
        Matcher m = FECHA.matcher(ddmmaaaa);
        if (!m.matches()) {
            return null;
        }
        int anio = Integer.parseInt(m.group(3));
        if (anio < 100) {
            anio += anio > 50 ? 1900 : 2000;
        }
        try {
            return LocalDate.of(anio, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    private static BigDecimal importe(Object v) {
        if (v instanceof Double d) {
            return BigDecimal.valueOf(d).setScale(2, RoundingMode.HALF_UP);
        }
        String t = limpio(texto(v));
        if (t == null) {
            return null;
        }
        t = t.replaceAll("[$,\\s]", "");
        try {
            return new BigDecimal(t).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String estado(String t) {
        if (t == null) {
            return null;
        }
        return switch (normalizar(t)) {
            case "BIEN", "BUENO", "BUENA", "B" -> "BUENO";
            case "REGULAR", "R" -> "REGULAR";
            case "MAL", "MALO", "MALA", "M" -> "MALO";
            default -> null;
        };
    }

    /** "S.M", "S/M", "S.S", "N/A"… significan que no hay dato. */
    private static String sinDato(String t) {
        if (t == null) {
            return null;
        }
        String n = normalizar(t);
        return n.equals("SM") || n.equals("SS") || n.equals("NA") || n.equals("SD") || n.equals("SINMARCA")
                || n.equals("SINSERIE") || n.equals("SINMODELO") ? null : t;
    }

    private static String limpio(String t) {
        if (t == null) {
            return null;
        }
        String s = t.replace(' ', ' ').trim().replaceAll("[ \\t]+", " ");
        return s.isEmpty() ? null : s;
    }

    private static String corto(String t, int max, List<String> avisos) {
        if (t == null || t.length() <= max) {
            return t;
        }
        avisos.add("Texto recortado a " + max + " caracteres: \"" + t.substring(0, Math.min(30, t.length())) + "…\"");
        return t.substring(0, max);
    }

    /** Mayúsculas, sin acentos ni signos: para comparar encabezados y textos. */
    static String normalizar(String t) {
        if (t == null) {
            return "";
        }
        String s = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }
}
