package com.xochitepec.patrimonio.importacion;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Libro de Excel que imita el formato real de inventario de bienes muebles (sin datos reales). */
public final class LibroDePrueba {

    private LibroDePrueba() {
    }

    public static byte[] inventario(String area, Object[]... filas) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("REVISION");
            s.createRow(0).createCell(3).setCellValue("DIRECCIÓN DE PATRIMONIO MUNICIPAL  2025-2027");
            s.createRow(3).createCell(3).setCellValue("INVENTARIO  BIENES MUEBLES /" + area + " (SEPTIEMBRE DEL 2026 )");
            s.addMergedRegion(new CellRangeAddress(3, 4, 3, 9));
            s.createRow(5).createCell(0).setCellValue("FORMATO DE BIENES MUEBLES CON RESPONSABILIDAD DE RESGUARDO");
            Row h1 = s.createRow(9);
            String[] titulos = { "N. DE CONTROL DE INVENTARIO", "DESCRIPCIÓN DEL          ARTÍCULO", "MARCA Y MODELO",
                    "SERIE", "ESPECIFICACIONES DEL BIEN", "UBICACIÓN", "ESTADO", "ASIGNADO A:", null, null,
                    "VALOR HISTÓRICO" };
            for (int c = 0; c < titulos.length; c++) {
                if (titulos[c] != null) {
                    h1.createCell(c).setCellValue(titulos[c]);
                }
            }
            for (int c = 0; c <= 6; c++) {
                s.addMergedRegion(new CellRangeAddress(9, 10, c, c));
            }
            s.addMergedRegion(new CellRangeAddress(9, 9, 7, 9));
            s.addMergedRegion(new CellRangeAddress(9, 9, 10, 11));
            Row h2 = s.createRow(10);
            h2.createCell(7).setCellValue("NOMBRE DEL SERVIDOR PÚBLICO");
            h2.createCell(8).setCellValue("CARGO");
            h2.createCell(9).setCellValue("FECHA DE RESGUARDO");
            h2.createCell(10).setCellValue("DATOS DE COMPRA");
            h2.createCell(11).setCellValue("COSTO DEL BIEN ");
            int r = 11;
            for (Object[] f : filas) {
                Row row = s.createRow(r++);
                for (int c = 0; c < f.length; c++) {
                    if (f[c] instanceof Number n) {
                        row.createCell(c).setCellValue(n.doubleValue());
                    } else if (f[c] != null) {
                        row.createCell(c).setCellValue(f[c].toString());
                    }
                }
            }
            s.createRow(r + 10).createCell(1).setCellValue("1) Al firmar el presente inventario, acepto la responsabilidad…");
            // Hojas que se ignoran
            wb.createSheet("TRASPASOS").createRow(2).createCell(0).setCellValue("0999-Z");
            wb.createSheet("BAJAS").createRow(2).createCell(0).setCellValue("0998-Z");
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Fila con las 12 columnas del formato (fecha de resguardo como número de serie de Excel). */
    public static Object[] fila(String inventario, String descripcion, String marcaModelo, String serie, String estado,
            String datosCompra, Object costo) {
        return new Object[] { inventario, descripcion, marcaModelo, serie, "COLOR NEGRO", "REGIDURÍA", estado,
                "GABRIELA PRUEBA", "REGIDORA", 46269, datosCompra, costo };
    }
}
