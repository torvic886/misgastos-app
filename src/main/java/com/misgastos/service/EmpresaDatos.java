package com.misgastos.service;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Datos de la empresa para el comprobante de nómina (application.properties). */
@Getter
@Component
public class EmpresaDatos {

    @Value("${empresa.razon-social:}")
    private String razonSocial;

    @Value("${empresa.nit:}")
    private String nit;

    @Value("${empresa.ciudad:}")
    private String ciudad;

    @Value("${empresa.sede:}")
    private String sede;
}