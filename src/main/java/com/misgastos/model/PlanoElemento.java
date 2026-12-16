package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Elemento fijo del plano: contorno, oficina, baños, cocina, caja, pasillo, columna, entrada o ruleta (V23). */
@Entity
@Table(name = "plano_elemento")
@Getter
@Setter
public class PlanoElemento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "plano_version_id", nullable = false)
    private Long planoVersionId;

    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(length = 60)
    private String etiqueta;

    /** Puntos «x,y;x,y;…» en unidades del plano. */
    @Column(nullable = false, length = 4000)
    private String vertices;

    @Column(nullable = false)
    private boolean bloqueado = true;
}
