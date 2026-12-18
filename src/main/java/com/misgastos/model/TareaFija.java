package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * Tarea que se repite (V27, DEC-068, TAR-011 a TAR-018). Cada periodo se vuelve una {@link Tarea} normal;
 * si tiene categoría, al hacerla se puede registrar el gasto.
 */
@Entity
@Table(name = "tarea_fija")
@Getter
@Setter
public class TareaFija {

    /** Cada cuánto se repite; el día es de la semana (1 = lunes), de la quincena (1–15) o del mes (1–31). */
    public enum Frecuencia {
        SEMANA("Cada semana"), QUINCENA("Cada quincena"), MES("Cada mes"), ANIO("Cada año");

        private final String etiqueta;

        Frecuencia(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        @Override
        public String toString() {
            return etiqueta;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 1000)
    private String detalle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Frecuencia frecuencia;

    @Column(nullable = false)
    private Integer dia;

    /** Solo para cada año (1–12). */
    private Integer mes;

    @ManyToOne(optional = false)
    @JoinColumn(name = "responsable_id", nullable = false)
    private Usuario responsable;

    @ManyToOne(optional = false)
    @JoinColumn(name = "creada_por_id", nullable = false)
    private Usuario creadaPor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Tarea.Prioridad prioridad = Tarea.Prioridad.NORMAL;

    @Column(name = "aviso_dias", nullable = false)
    private Integer avisoDias = 3;

    @ManyToOne
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @ManyToOne
    @JoinColumn(name = "subcategoria_id")
    private Subcategoria subcategoria;

    @Column(nullable = false)
    private Boolean activa = true;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    public boolean esPago() {
        return categoria != null && subcategoria != null;
    }
}
