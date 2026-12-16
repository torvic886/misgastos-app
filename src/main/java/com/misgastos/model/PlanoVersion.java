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

/** Una versión del plano del casino (V23, DEC-053). La vigente es la OFICIAL sin vigenteHasta. */
@Entity
@Table(name = "plano_version")
@Getter
@Setter
public class PlanoVersion {

    public static final String OFICIAL = "OFICIAL";
    public static final String BORRADOR = "BORRADOR";
    public static final String SIMULACION = "SIMULACION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 15)
    private String estado = OFICIAL;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    @Column(name = "vigente_hasta")
    private LocalDate vigenteHasta;

    @Column(name = "basada_en_id")
    private Long basadaEnId;

    @Column(name = "creado_por", length = 50)
    private String creadoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();

    @Column(length = 300)
    private String nota;
}
