package com.misgastos.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Una exportacion a PDF de un comprobante: quien, cuando y a que carpeta. Nunca se borra. */
@Entity
@Table(name = "exportacion_recibo")
public class ExportacionRecibo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "comprobante_id", nullable = false)
    private ComprobanteNomina comprobante;

    @Column(name = "exportado_en", nullable = false)
    @Convert(converter = LocalDateTimeConverter.class)
    private LocalDateTime exportadoEn = LocalDateTime.now();

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(length = 300)
    private String carpeta;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public ComprobanteNomina getComprobante() { return comprobante; }
    public void setComprobante(ComprobanteNomina comprobante) { this.comprobante = comprobante; }

    public LocalDateTime getExportadoEn() { return exportadoEn; }
    public void setExportadoEn(LocalDateTime exportadoEn) { this.exportadoEn = exportadoEn; }

    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }

    public String getCarpeta() { return carpeta; }
    public void setCarpeta(String carpeta) { this.carpeta = carpeta; }
}