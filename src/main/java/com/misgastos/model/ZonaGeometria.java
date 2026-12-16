package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/** Forma de una zona en una versión del plano (V23). */
@Entity
@Table(name = "zona_geometria", uniqueConstraints = @UniqueConstraint(columnNames = { "zona_id", "plano_version_id" }))
@Getter
@Setter
public class ZonaGeometria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "zona_id", nullable = false)
    private Long zonaId;

    @Column(name = "plano_version_id", nullable = false)
    private Long planoVersionId;

    /** Puntos «x,y;x,y;…» en unidades del plano. */
    @Column(nullable = false, length = 4000)
    private String vertices;

    private Integer capacidad;
}
