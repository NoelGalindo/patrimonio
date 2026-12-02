package com.xochitepec.patrimonio.bien.historial;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.usuario.Usuario;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.ElementCollection;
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

/** Un evento en la vida de un bien: alta, edición (con sus cambios campo por campo), baja o traspaso. */
@Entity
@Table(name = "bien_historial")
@Getter
@Setter
public class BienHistorial {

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
    private AccionHistorial accion;

    /** NULL en eventos anteriores al historial cuyo autor no se registró. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private Instant fecha;

    @Column(length = 300)
    private String descripcion;

    @ElementCollection
    @CollectionTable(name = "bien_historial_cambio", joinColumns = @JoinColumn(name = "historial_id"))
    @OrderColumn(name = "orden")
    private List<Cambio> cambios = new ArrayList<>();

    /** Un campo modificado: nombre del atributo, valor anterior y valor nuevo (como texto). */
    @Embeddable
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Cambio {

        @Column(nullable = false, length = 60)
        private String campo;

        @Column(columnDefinition = "text")
        private String anterior;

        @Column(columnDefinition = "text")
        private String nuevo;
    }
}
