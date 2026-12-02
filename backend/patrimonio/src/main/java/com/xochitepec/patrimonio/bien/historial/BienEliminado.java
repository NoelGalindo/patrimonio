package com.xochitepec.patrimonio.bien.historial;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.usuario.Usuario;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Constancia de un bien eliminado definitivamente: quién, cuándo, por qué y cómo estaba. */
@Entity
@Table(name = "bien_eliminado")
@Getter
@Setter
public class BienEliminado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_bien", nullable = false, length = 20)
    private TipoBienContable tipoBien;

    @Column(name = "bien_id", nullable = false)
    private Long bienId;

    @Column(length = 100)
    private String identificador;

    @Column(length = 300)
    private String descripcion;

    @Column(length = 200)
    private String area;

    @Column(nullable = false, columnDefinition = "text")
    private String justificacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eliminado_por", nullable = false)
    private Usuario eliminadoPor;

    @Column(name = "eliminado_en", nullable = false)
    private Instant eliminadoEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creado_por")
    private Usuario creadoPor;

    @Column(name = "creado_en")
    private Instant creadoEn;

    @ElementCollection
    @CollectionTable(name = "bien_eliminado_dato", joinColumns = @JoinColumn(name = "eliminado_id"))
    @OrderColumn(name = "orden")
    private List<Dato> datos = new ArrayList<>();

    @Embeddable
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Dato {

        @Column(nullable = false, length = 60)
        private String campo;

        @Column(columnDefinition = "text")
        private String valor;
    }
}
