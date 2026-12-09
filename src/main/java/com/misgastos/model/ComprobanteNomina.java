package com.misgastos.model;

import jakarta.persistence.*;

/**
 * Comprobante de nomina de un empleado en una quincena. Solo guarda la identidad y el consecutivo
 * del comprobante, nunca montos: el recibo se calcula al consultar.
 */
@Entity
@Table(name = "comprobante_nomina")
public class ComprobanteNomina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "empleado_id", nullable = false)
    private Empleado empleado;

    @Column(nullable = false)
    private Integer anio;

    @Column(nullable = false)
    private Integer mes;

    // 1 = del 1 al 15, 2 = del 16 al fin de mes
    @Column(nullable = false)
    private Integer quincena;

    // Consecutivo dentro del año
    @Column(nullable = false)
    private Integer consecutivo;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Empleado getEmpleado() { return empleado; }
    public void setEmpleado(Empleado empleado) { this.empleado = empleado; }

    public Integer getAnio() { return anio; }
    public void setAnio(Integer anio) { this.anio = anio; }

    public Integer getMes() { return mes; }
    public void setMes(Integer mes) { this.mes = mes; }

    public Integer getQuincena() { return quincena; }
    public void setQuincena(Integer quincena) { this.quincena = quincena; }

    public Integer getConsecutivo() { return consecutivo; }
    public void setConsecutivo(Integer consecutivo) { this.consecutivo = consecutivo; }

    /** Numero del comprobante, por ejemplo NOM-2026-00001. Se calcula, no se guarda. */
    @Transient
    public String getNumero() {
        return String.format("NOM-%d-%05d", anio, consecutivo);
    }
}