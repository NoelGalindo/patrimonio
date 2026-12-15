package com.xochitepec.patrimonio.bien.mueble;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.xochitepec.patrimonio.archivo.ArchivoService.ArchivoRef;
import com.xochitepec.patrimonio.catalogo.CatalogoDtos.AreaRef;
import com.xochitepec.patrimonio.depreciacion.DepreciacionDtos.CuentaRef;
import com.xochitepec.patrimonio.depreciacion.DepreciacionDtos.DepreciacionResumen;
import com.xochitepec.patrimonio.traspaso.TraspasoDtos.UsuarioRef;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class BienMuebleDtos {

    private BienMuebleDtos() {
    }

    public record BienMuebleRequest(
            @NotBlank(message = "El número de control de inventario es obligatorio") @Size(max = 60) String noControlInventario,
            @NotBlank(message = "La descripción es obligatoria") @Size(max = 300) String descripcion,
            @Size(max = 120) String marca,
            @Size(max = 120) String modelo,
            @Size(max = 120) String serie,
            String especificaciones,
            @Size(max = 250) String ubicacion,
            @Size(max = 60) String estado,
            LocalDate fechaResguardo,
            @Size(max = 60) String documentoSoporte,
            @Size(max = 60) String noFactura,
            @Size(max = 200) String expedidaPor,
            LocalDate fechaFactura,
            @DecimalMin(value = "0", message = "El costo no puede ser negativo") BigDecimal costo,
            @NotNull(message = "El área es obligatoria") Long areaId,
            @NotNull(message = "La cuenta contable es obligatoria") Long cuentaContableId) {

        public void aplicar(BienMueble b) {
            b.setNoControlInventario(noControlInventario.trim());
            b.setDescripcion(descripcion.trim());
            b.setMarca(marca);
            b.setModelo(modelo);
            b.setSerie(serie);
            b.setEspecificaciones(especificaciones);
            b.setUbicacion(ubicacion);
            b.setEstado(estado);
            b.setFechaResguardo(fechaResguardo);
            b.setDocumentoSoporte(documentoSoporte);
            b.setNoFactura(noFactura);
            b.setExpedidaPor(expedidaPor);
            b.setFechaFactura(fechaFactura);
            b.setCosto(costo);
        }
    }

    /** Resguardante: siempre el titular actual del área (no se captura por bien). */
    public record ResguardanteRef(String nombre, String cargo) {

        static ResguardanteRef de(BienMueble b) {
            if (b.getArea() == null || b.getArea().getNombreCargo() == null || b.getArea().getNombreCargo().isBlank()) {
                return null;
            }
            return new ResguardanteRef(b.getArea().getNombreCargo().trim(), "Titular de " + b.getArea().getNombre());
        }
    }

    public record BienMuebleResponse(Long id, String noControlInventario, String descripcion, String marca,
            String modelo, String serie, String especificaciones, String ubicacion, String estado,
            ResguardanteRef resguardante, LocalDate fechaResguardo, String documentoSoporte,
            String noFactura, String expedidaPor, LocalDate fechaFactura, BigDecimal costo, AreaRef area, CuentaRef cuentaContable,
            DepreciacionResumen depreciacion, ArchivoRef foto, boolean activo, Instant creadoEn, UsuarioRef creadoPor,
            Instant actualizadoEn, UsuarioRef actualizadoPor) {

        public static BienMuebleResponse from(BienMueble b, DepreciacionResumen depreciacion, ArchivoRef foto) {
            return new BienMuebleResponse(b.getId(), b.getNoControlInventario(), b.getDescripcion(), b.getMarca(),
                    b.getModelo(), b.getSerie(), b.getEspecificaciones(), b.getUbicacion(), b.getEstado(),
                    ResguardanteRef.de(b), b.getFechaResguardo(), b.getDocumentoSoporte(),
                    b.getNoFactura(), b.getExpedidaPor(), b.getFechaFactura(), b.getCosto(),
                    AreaRef.from(b.getArea()),
                    CuentaRef.from(b.getCuentaContable()), depreciacion, foto, b.isActivo(), b.getCreadoEn(), UsuarioRef.of(b.getCreadoPor()), b.getActualizadoEn(), UsuarioRef.of(b.getActualizadoPor()));
        }
    }
}
