package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Traslado de una máquina: antes y después, quién, por qué y la lectura si se tomó (V23; se usa desde la 3b). */
@Entity
@Table(name = "traslado_maquina")
@Getter
@Setter
public class TrasladoMaquina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "maquina_id", nullable = false)
    private Long maquinaId;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(length = 50)
    private String usuario;

    @Column(nullable = false, length = 200)
    private String motivo;

    @Column(name = "zona_antes_id")
    private Long zonaAntesId;

    @Column(name = "zona_despues_id")
    private Long zonaDespuesId;

    @Column(name = "x_antes")
    private Double xAntes;

    @Column(name = "y_antes")
    private Double yAntes;

    @Column(name = "x_despues")
    private Double xDespues;

    @Column(name = "y_despues")
    private Double yDespues;

    @Column(name = "lectura_id")
    private Long lecturaId;

    @Column(name = "registrado_en", nullable = false)
    private LocalDateTime registradoEn = LocalDateTime.now();
}
