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
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * Nota del día en el Calendario (V30, DEC-072): un texto libre en un día, que puede repetirse cada mes o cada
 * año. fecha es el día en que se escribió; en las de cada mes cuenta el día y en las de cada año el día y el mes.
 */
@Entity
@Table(name = "nota_calendario")
@Getter
@Setter
public class NotaCalendario {

    public enum Repeticion {
        UNA, MES, ANIO
    }

    /** Colores que se pueden elegir. */
    public enum Color {
        NARANJA, AZUL, VERDE, ROSA, GRIS
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String texto;

    @Column(nullable = false)
    private LocalDate fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Repeticion repeticion = Repeticion.UNA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Color color = Color.NARANJA;

    /** null en las que vienen de los días de pago (V30): solo un administrador las cambia. */
    @ManyToOne
    @JoinColumn(name = "creada_por_id")
    private Usuario creadaPor;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;
}
