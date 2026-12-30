package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

/** Tarea del negocio con responsable, fecha límite y aviso previo (V26, DEC-067, TAR-001 a TAR-009). */
@Entity
@Table(name = "tarea")
@Getter
@Setter
public class Tarea {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String HECHA = "HECHA";

    public enum Prioridad {
        ALTA("Alta"), MEDIA("Media"), NORMAL("Normal");

        private final String etiqueta;

        Prioridad(String etiqueta) {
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
    private String titulo;

    @Column(length = 1000)
    private String detalle;

    @ManyToOne(optional = false)
    @JoinColumn(name = "responsable_id", nullable = false)
    private Usuario responsable;

    @ManyToOne(optional = false)
    @JoinColumn(name = "creada_por_id", nullable = false)
    private Usuario creadaPor;

    @Column(name = "fecha_limite", nullable = false)
    private LocalDate fechaLimite;

    /** Opcional: sin hora, la tarea vence al final del día. */
    @Column(name = "hora_limite", length = 5)
    @Convert(converter = HoraCortaConverter.class)
    private LocalTime horaLimite;

    @Column(nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private Prioridad prioridad = Prioridad.NORMAL;

    @Column(name = "aviso_dias", nullable = false)
    private Integer avisoDias = 3;

    @Column(nullable = false, length = 10)
    private String estado = PENDIENTE;

    @ManyToOne
    @JoinColumn(name = "hecha_por_id")
    private Usuario hechaPor;

    @Column(name = "hecha_en")
    private LocalDateTime hechaEn;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    /** De qué tarea fija viene, y qué periodo es («2027-01», «2027-01-Q1», «2027-W03», «2027»). DEC-068. */
    @Column(name = "tarea_fija_id")
    private Long tareaFijaId;

    @Column(length = 12)
    private String periodo;

    /** Gasto registrado al hacerla («Hecho y registrar gasto», TAR-015). */
    @Column(name = "gasto_id")
    private Long gastoId;

    public boolean esPendiente() {
        return PENDIENTE.equals(estado);
    }
}
