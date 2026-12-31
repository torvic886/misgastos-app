package com.misgastos.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.Comparator;

@Entity
@Table(name = "empleado")
public class Empleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(name = "es_encargada", nullable = false)
    private boolean esEncargada = false;

    @Column(name = "fecha_ingreso", nullable = false)
    private LocalDate fechaIngreso;

    // Vacío mientras la persona siga trabajando. Se conserva el historial: nunca se borra al empleado.
    @Column(name = "fecha_retiro")
    private LocalDate fechaRetiro;
    
    @Column(name = "cedula", length = 20)
    private String cedula;

    @Column(name = "cargo", length = 60)
    private String cargo;

    // Pesos al mes, sin decimales. Vacío hasta que se digite.
    @Column(name = "salario_mensual")
    private Long salarioMensual;

    // V20: cómo se calcula el salario de cada quincena. FIJO usa salarioMensual; MINIMO y MINIMO_MAS_ADICIONAL
    // usan el mínimo vigente de la quincena (más adicionalSalario).
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_salario", nullable = false, length = 25)
    private TipoSalario tipoSalario = TipoSalario.FIJO;

    // V20: pesos al mes que se suman al mínimo cuando el tipo es MINIMO_MAS_ADICIONAL.
    @Column(name = "adicional_salario", nullable = false)
    private long adicionalSalario = 0;
    
    // Nombre completo como en la nomina en papel (para el comprobante). El nombre corto sigue siendo "nombre".
    @Column(name = "nombre_completo", length = 120)
    private String nombreCompleto;

    // Vacio = se paga en efectivo; con numero = transferencia bancaria.
    @Column(name = "cuenta_bancaria", length = 30)
    private String cuentaBancaria;

    // Posicion en Horas por quincena y Recibos (V22, DEC-041). Vacio = al final, por nombre.
    @Column(name = "orden_nomina")
    private Integer ordenNomina;

    // Carita de la lista de Empleados (V31, DEC-104): HOMBRE o MUJER. Vacio = iniciales. No afecta turnos ni nomina.
    @Column(name = "avatar", length = 10)
    private String avatar;

    /** Orden de la nomina: primero por «Orden en nómina» (los vacíos al final) y después por nombre. */
    public static final Comparator<Empleado> ORDEN_NOMINA = Comparator
            .comparing(Empleado::getOrdenNomina, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Empleado::getNombre, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public boolean isEsEncargada() { return esEncargada; }
    public void setEsEncargada(boolean esEncargada) { this.esEncargada = esEncargada; }

    public LocalDate getFechaIngreso() { return fechaIngreso; }
    public void setFechaIngreso(LocalDate fechaIngreso) { this.fechaIngreso = fechaIngreso; }

    public LocalDate getFechaRetiro() { return fechaRetiro; }
    public void setFechaRetiro(LocalDate fechaRetiro) { this.fechaRetiro = fechaRetiro; }

    public String getCedula() { return cedula; }
    public void setCedula(String cedula) { this.cedula = cedula; }

    public String getCargo() { return cargo; }
    public void setCargo(String cargo) { this.cargo = cargo; }

    public Long getSalarioMensual() { return salarioMensual; }
    public void setSalarioMensual(Long salarioMensual) { this.salarioMensual = salarioMensual; }

    public TipoSalario getTipoSalario() { return tipoSalario == null ? TipoSalario.FIJO : tipoSalario; }
    public void setTipoSalario(TipoSalario tipoSalario) { this.tipoSalario = tipoSalario; }

    public long getAdicionalSalario() { return adicionalSalario; }
    public void setAdicionalSalario(long adicionalSalario) { this.adicionalSalario = adicionalSalario; }
    
    public String getNombreCompleto() { return nombreCompleto; }
    public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }

    public String getCuentaBancaria() { return cuentaBancaria; }
    public void setCuentaBancaria(String cuentaBancaria) { this.cuentaBancaria = cuentaBancaria; }

    public Integer getOrdenNomina() { return ordenNomina; }
    public void setOrdenNomina(Integer ordenNomina) { this.ordenNomina = ordenNomina; }
    
    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    /** Si trabajaba ese día. No se guarda, se calcula con las fechas de ingreso y retiro. */
    public boolean vigenteEn(LocalDate dia) {
        if (dia == null || fechaIngreso == null || dia.isBefore(fechaIngreso)) return false;
        return fechaRetiro == null || !dia.isAfter(fechaRetiro);
    }

    @Override
    public String toString() {
        return nombre;
    }
}