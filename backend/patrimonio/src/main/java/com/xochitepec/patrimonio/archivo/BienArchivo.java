package com.xochitepec.patrimonio.archivo;

import java.time.Instant;

import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.usuario.Usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Datos de un archivo de un bien (foto o PDF). El contenido está en disco, en {@code ruta}. */
@Entity
@Table(name = "bien_archivo")
@Getter
@Setter
public class BienArchivo {

    /** Qué es el archivo: la foto de un mueble o el PDF de documentación de un inmueble o vehículo. */
    public enum Categoria {
        FOTO, DOCUMENTO
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_bien", nullable = false, length = 20)
    private TipoBienContable tipoBien;

    @Column(name = "bien_id", nullable = false)
    private Long bienId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Categoria categoria;

    @Column(name = "nombre_original", nullable = false, length = 255)
    private String nombreOriginal;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "tamano_bytes", nullable = false)
    private long tamanoBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(nullable = false, length = 300, unique = true)
    private String ruta;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "subido_por")
    private Usuario subidoPor;

    @Column(name = "subido_en", nullable = false)
    private Instant subidoEn;
}
