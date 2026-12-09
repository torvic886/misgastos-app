package com.misgastos.model;

import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * Parametro de nomina con fecha de vigencia (recargos, jornada nocturna, jornada maxima).
 * El valor de un dia es el de la fila con la fecha_desde mas reciente que no pase de ese dia.
 */
@Entity
@Table(name = "parametro_nomina")
public class ParametroNomina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nombre de una constante de ClaveParametro (se valida en el servicio)
    @Column(nullable = false, length = 50)
    private String clave;

    @Column(nullable = false)
    private Integer valor;

    @Column(name = "fecha_desde", nullable = false)
    private LocalDate fechaDesde;

    @Column(length = 200)
    private String nota;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getClave() { return clave; }
    public void setClave(String clave) { this.clave = clave; }

    public Integer getValor() { return valor; }
    public void setValor(Integer valor) { this.valor = valor; }

    public LocalDate getFechaDesde() { return fechaDesde; }
    public void setFechaDesde(LocalDate fechaDesde) { this.fechaDesde = fechaDesde; }

    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
}