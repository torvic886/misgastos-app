package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Simulación guardada, separada del plano oficial (V24, DEC-056). */
@Entity
@Table(name = "escenario")
@Getter
@Setter
public class EscenarioBi {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(name = "plano_version_id")
    private Long planoVersionId;

    /** «maquina_id,x,y;…» con la posición simulada de cada máquina movida. */
    @Column(nullable = false, length = 4000)
    private String cambios;

    @Column(name = "creado_por", length = 50)
    private String creadoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();

    @Column(length = 300)
    private String nota;
}
