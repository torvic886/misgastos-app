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

/** Recomendación del diagnóstico por reglas y la decisión del administrador (V24, DEC-056). */
@Entity
@Table(name = "bi_seguimiento")
@Getter
@Setter
public class SeguimientoBi {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ACEPTADA = "ACEPTADA";
    public static final String DESCARTADA = "DESCARTADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String regla;

    /** Equipo o zona al que se refiere, por ejemplo «MAQ:12» o «ZONA:A». */
    @Column(nullable = false, length = 60)
    private String clave;

    /** Última quincena evaluada, por ejemplo «2026-11-2». */
    @Column(nullable = false, length = 20)
    private String periodo;

    @Column(name = "maquina_id")
    private Long maquinaId;

    @Column(name = "zona_id")
    private Long zonaId;

    @Column(name = "detectada_en", nullable = false)
    private LocalDate detectadaEn;

    @Column(nullable = false, length = 400)
    private String recomendacion;

    /** Utilidad por día (o máquinas, si es capacidad) cuando se detectó. */
    private Long valor;

    @Column(nullable = false, length = 15)
    private String decision = PENDIENTE;

    @Column(length = 300)
    private String nota;

    @Column(length = 50)
    private String usuario;

    @Column(name = "revisada_en")
    private LocalDateTime revisadaEn;
}
