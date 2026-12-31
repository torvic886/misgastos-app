package com.misgastos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Un valor de la liquidación mensual, vigente desde el día 1 de un mes hasta que haya otro (V32, DEC-114). */
@Entity
@Table(name = "parametro_liquidacion")
public class ParametroLiquidacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ClaveLiquidacion clave;

    /** Pesos, o porcentaje de 0 a 100. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false)
    private LocalDate desde;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public ClaveLiquidacion getClave() { return clave; }
    public void setClave(ClaveLiquidacion clave) { this.clave = clave; }

    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }

    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
}
