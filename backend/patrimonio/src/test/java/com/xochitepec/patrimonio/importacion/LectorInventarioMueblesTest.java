package com.xochitepec.patrimonio.importacion;

import static com.xochitepec.patrimonio.importacion.LibroDePrueba.fila;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.xochitepec.patrimonio.importacion.LectorInventarioMuebles.Fila;
import com.xochitepec.patrimonio.importacion.LectorInventarioMuebles.Resultado;

/** Lectura del formato de inventario (pruebas puras, sin Docker). */
class LectorInventarioMueblesTest {

    private static Resultado leer(byte[] libro) {
        return LectorInventarioMuebles.leer(new ByteArrayInputStream(libro));
    }

    @Test
    void leeElFormatoConEncabezadosEnDosFilasEIgnoraTraspasosYBajas() {
        Resultado r = leer(LibroDePrueba.inventario("REGIDURÍA DE DESARROLLO URBANO, VIVIENDA Y OBRAS PUBLICAS",
                fila("0664-A", "ESCRITORIO", "S.M", "S.S", "BIEN", "SIN FACTURA DE LA COMPRA", 1198.89),
                fila("0535-C", "MONITOR", "ACER MOD. V206HQL", "MMLY6AM0015", "REGULAR",
                        "22/04/2016      FAC. 351 RESGUARDO 02/01/2019", 1018),
                fila("1236-C", "IMPRESORA", "HP SMART TANK 525", "CN3751", "MAL",
                        "12/04/2024 ESMERALDA GOMEZ POPOCA FOLIO 2D6A ", "1,760.64"),
                fila("0434-C", "CPU", "ACTECK", "S.S", "BIEN", "06/05/2016 FACT 372   SERGIO GUILLERMO ALBA TRASPASO DE EGRESOS", 1572),
                fila("0179-B", "VENTILADOR", "LASKO-CYCLONE", null, "BIEN", "08/05/2025 ESMERALDA GOMEZ POPOCA FOLIO498B", 1059)));

        assertThat(r.hoja()).isEqualTo("REVISION");
        assertThat(r.areaEnTitulo()).isEqualTo("REGIDURÍA DE DESARROLLO URBANO, VIVIENDA Y OBRAS PUBLICAS");
        assertThat(r.filas()).extracting(Fila::noControlInventario)
                .containsExactly("0664-A", "0535-C", "1236-C", "0434-C", "0179-B"); // sin 0999-Z ni 0998-Z
        assertThat(r.omitidas()).isEmpty();

        Fila escritorio = r.filas().get(0);
        assertThat(escritorio.fila()).isEqualTo(12);
        assertThat(escritorio.marca()).isNull();
        assertThat(escritorio.serie()).isNull();
        assertThat(escritorio.estado()).isEqualTo("BUENO");
        assertThat(escritorio.fechaResguardo()).isEqualTo(LocalDate.of(2026, 9, 4));
        assertThat(escritorio.documentoSoporte()).isEqualTo("SIN FACTURA");
        assertThat(escritorio.fechaFactura()).isNull();
        assertThat(escritorio.costo()).isEqualByComparingTo("1198.89");
        assertThat(escritorio.avisos()).anyMatch(a -> a.contains("fecha de resguardo"));
        assertThat(escritorio.servidorPublico()).isEqualTo("GABRIELA PRUEBA");
        assertThat(escritorio.cargo()).isEqualTo("REGIDORA");

        Fila monitor = r.filas().get(1);
        assertThat(monitor.marca()).isEqualTo("ACER");
        assertThat(monitor.modelo()).isEqualTo("MOD. V206HQL");
        assertThat(monitor.estado()).isEqualTo("REGULAR");
        assertThat(monitor.fechaFactura()).isEqualTo(LocalDate.of(2016, 4, 22));
        assertThat(monitor.noFactura()).isEqualTo("351");
        assertThat(monitor.expedidaPor()).isNull();
        assertThat(monitor.documentoSoporte()).isEqualTo("FACTURA");
        assertThat(monitor.especificaciones()).contains("COLOR NEGRO", "Datos de compra: 22/04/2016");

        Fila impresora = r.filas().get(2);
        assertThat(impresora.estado()).isEqualTo("MALO");
        assertThat(impresora.expedidaPor()).isEqualTo("ESMERALDA GOMEZ POPOCA");
        assertThat(impresora.noFactura()).isEqualTo("2D6A");
        assertThat(impresora.costo()).isEqualByComparingTo("1760.64");

        assertThat(r.filas().get(3).expedidaPor()).isEqualTo("SERGIO GUILLERMO ALBA");
        Fila ventilador = r.filas().get(4);
        assertThat(ventilador.marca()).isEqualTo("LASKO");
        assertThat(ventilador.modelo()).isEqualTo("CYCLONE");
        assertThat(ventilador.noFactura()).isEqualTo("498B");
    }

    @Test
    void reportaFilasIncompletasYTerminaEnLasFirmas() {
        Resultado r = leer(LibroDePrueba.inventario("JURÍDICO",
                fila("0001-A", "SILLA", null, null, "BIEN", null, 500),
                fila(null, "MESA SIN NUMERO", null, null, "BIEN", null, 300),
                fila("0003-A", null, null, null, "BIEN", null, 300)));
        assertThat(r.filas()).hasSize(1);
        assertThat(r.omitidas()).extracting(LectorInventarioMuebles.Omitida::motivo)
                .containsExactly("Falta el número de control de inventario", "Falta la descripción del artículo");
        assertThat(r.filas().get(0).avisos()).anyMatch(a -> a.contains("fecha de resguardo"));
    }

    @Test
    void rechazaArchivosQueNoSonDelFormato() {
        assertThatThrownBy(() -> leer("no soy excel".getBytes()))
                .isInstanceOf(LectorInventarioMuebles.FormatoInvalido.class);
        // Un Excel válido pero que no es el formato (sin "N. DE CONTROL DE INVENTARIO")
        byte[] otroExcel;
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(); var out = new java.io.ByteArrayOutputStream()) {
            wb.createSheet("Hoja1").createRow(0).createCell(0).setCellValue("Reporte de trámites");
            wb.write(out);
            otroExcel = out.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        assertThatThrownBy(() -> leer(otroExcel))
                .isInstanceOf(LectorInventarioMuebles.FormatoInvalido.class)
                .hasMessageContaining("fila de encabezados");
        // El formato con encabezados pero sin bienes no truena: simplemente no trae filas
        assertThat(leer(LibroDePrueba.inventario("X")).filas()).isEmpty();
    }

    @Test
    void sacaElAreaDelTitulo() {
        assertThat(LectorInventarioMuebles.areaDelTitulo("INVENTARIO BIENES MUEBLES /JURÍDICO (ENERO 2026)"))
                .isEqualTo("JURÍDICO");
        assertThat(LectorInventarioMuebles.areaDelTitulo("INVENTARIO")).isNull();
    }

    @Test
    void sugiereLaCuentaPorLaDescripcion() {
        assertThat(SugerenciaCuenta.sugerir("Monitor 24 pulgadas")).isEqualTo("1.2.4.1.3");
        assertThat(SugerenciaCuenta.sugerir("SILLÓN EJECUTIVO")).isEqualTo("1.2.4.1.1");
        assertThat(SugerenciaCuenta.sugerir("SILLAS DE VISITA")).isEqualTo("1.2.4.1.1");
        assertThat(SugerenciaCuenta.sugerir("TELÉFONO ALÁMBRICO")).isEqualTo("1.2.4.6.5");
        assertThat(SugerenciaCuenta.sugerir("AIRE ACONDICIONADO MINISPLIT")).isEqualTo("1.2.4.6.4");
        assertThat(SugerenciaCuenta.sugerir("NO BREAK")).isEqualTo("1.2.4.1.3");
        assertThat(SugerenciaCuenta.sugerir("TROFEO CONMEMORATIVO")).isNull();
    }
}
