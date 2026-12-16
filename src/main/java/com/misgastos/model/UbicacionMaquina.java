package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * Dónde está una máquina en una versión del plano y desde cuándo (V23). x, y es el centro, en unidades
 * del plano. Una sola vigente (vigenteHasta nulo) por máquina y versión.
 */
@Entity
@Table(name = "ubicacion_maquina")
@Getter
@Setter
public class UbicacionMaquina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "maquina_id", nullable = false)
    private Long maquinaId;

    @Column(name = "plano_version_id", nullable = false)
    private Long planoVersionId;

    @Column(name = "zona_id")
    private Long zonaId;

    @Column(nullable = false)
    private double x;

    @Column(nullable = false)
    private double y;

    @Column(nullable = false)
    private double rotacion;

    @Column(nullable = false)
    private double ancho;

    @Column(nullable = false)
    private double alto;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    @Column(name = "vigente_hasta")
    private LocalDate vigenteHasta;
}
