package com.xochitepec.patrimonio.importacion;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Propone la cuenta contable CONAC de un bien mueble a partir de su descripción. Es solo una
 * sugerencia: en la vista previa de la carga se revisa y se corrige. Lógica pura, sin Spring.
 */
public final class SugerenciaCuenta {

    private record Regla(String clave, List<String> palabras) {
    }

    // Orden: lo más específico primero (p. ej. "AIRE ACONDICIONADO" antes que palabras sueltas)
    private static final List<Regla> REGLAS = List.of(
            new Regla("1.2.4.6.4", List.of("AIRE ACONDICIONADO", "MINISPLIT", "MINI SPLIT", "CLIMA", "REFRIGERADOR", "FRIGOBAR")),
            new Regla("1.2.4.1.3", List.of("COMPUTADORA", "CPU", "LAPTOP", "PORTATIL", "MONITOR", "TECLADO", "MOUSE", "RATON",
                    "IMPRESORA", "MULTIFUNCIONAL", "ESCANER", "SCANNER", "REGULADOR", "NO BREAK", "NOBREAK", "SERVIDOR",
                    "SWITCH", "ROUTER", "MODEM", "DISCO DURO", "TABLET", "ACCESS POINT")),
            new Regla("1.2.4.2.3", List.of("CAMARA", "VIDEOCAMARA")),
            new Regla("1.2.4.2.1", List.of("PROYECTOR", "PANTALLA", "TELEVISION", "TELEVISOR", "TV", "BOCINA", "BAFLE",
                    "MICROFONO", "AMPLIFICADOR", "MEZCLADORA", "GRABADORA", "ESTEREO", "DVD")),
            new Regla("1.2.4.6.5", List.of("TELEFONO", "CONMUTADOR", "RADIO", "CELULAR", "FAX")),
            new Regla("1.2.4.6.6", List.of("PLANTA DE LUZ", "GENERADOR", "EXTENSION")),
            new Regla("1.2.4.6.7", List.of("TALADRO", "ESMERIL", "PULIDORA", "ROTOMARTILLO", "CORTADORA", "ESCALERA",
                    "HERRAMIENTA", "CARRETILLA", "PODADORA", "DESBROZADORA", "MOTOSIERRA", "COMPRESOR", "SOLDADORA")),
            new Regla("1.2.4.1.1", List.of("ESCRITORIO", "SILLA", "SILLON", "ARCHIVERO", "MESA", "LIBRERO", "ESTANTE",
                    "ANAQUEL", "GABINETE", "LOCKER", "CREDENZA", "PIZARRON", "PIZARRA", "BANCA", "BANCO", "SOFA",
                    "MUEBLE", "GAVETA", "RACK", "MOSTRADOR", "PERCHERO", "BIOMBO", "ESTANTERIA", "CAJONERA", "MODULO", "BURO")),
            new Regla("1.2.4.1.2", List.of("PERSIANA", "CORTINA", "TAPETE", "ALFOMBRA", "CAMA", "LITERA", "COLCHON")),
            new Regla("1.2.4.1.9", List.of("GUILLOTINA", "ENGRAPADORA", "PERFORADORA", "ENMICADORA", "ENGARGOLADORA",
                    "VENTILADOR", "CAFETERA", "HORNO", "MICROONDAS", "DESPACHADOR", "DISPENSADOR", "ENFRIADOR", "ASPIRADORA",
                    "TRITURADORA", "DESTRUCTORA", "RELOJ", "CALCULADORA", "SUMADORA", "MAQUINA DE ESCRIBIR")));

    private SugerenciaCuenta() {
    }

    /** Clave CONAC sugerida (p. ej. "1.2.4.1.3") o null si no hay coincidencia. */
    public static String sugerir(String descripcion) {
        if (descripcion == null || descripcion.isBlank()) {
            return null;
        }
        // Palabras separadas por espacios, sin acentos ni signos, para comparar palabra completa o prefijo
        String texto = " " + Normalizer.normalize(descripcion, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").trim() + " ";
        for (Regla r : REGLAS) {
            for (String p : r.palabras()) {
                // Palabra al inicio de un término, para aceptar plurales ("SILLAS", "MONITORES")
                if (texto.contains(" " + p + " ") || texto.contains(" " + p + "S ") || texto.contains(" " + p + "ES ")) {
                    return r.clave();
                }
            }
        }
        return null;
    }
}
