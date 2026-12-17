package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** Periodo en que una máquina estuvo fuera de servicio (V25, DEC-058). Sin «hasta» sigue fuera de servicio. */
@Entity
@Table(name = "maquina_fuera_servicio")
@Getter
@Setter
public class FueraServicio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "maquina_id", nullable = false)
    private Maquina maquina;

    @Column(nullable = false)
    private LocalDate desde;

    private LocalDate hasta;

    @Column(nullable = false, length = 200)
    private String motivo;

    @Column(name = "registrado_por", length = 50)
    private String registradoPor;

    @Column(name = "registrado_en", nullable = false)
    private LocalDateTime registradoEn;
}
