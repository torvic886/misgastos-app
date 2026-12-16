package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Identidad estable de una zona del casino (A, B, C…); su forma va en ZonaGeometria por versión (V23). */
@Entity
@Table(name = "zona")
@Getter
@Setter
public class Zona {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String codigo;

    @Column(nullable = false, length = 60)
    private String nombre;

    /** Color en «#RRGGBB». */
    @Column(nullable = false, length = 9)
    private String color;

    @Column(nullable = false)
    private boolean activa = true;
}
