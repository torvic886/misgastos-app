package com.misgastos.service;

/** El usuario de la sesión no puede hacer esa operación (DEC-075). El mensaje es para mostrarlo tal cual. */
public class PermisoDenegadoException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public PermisoDenegadoException(String mensaje) {
        super(mensaje);
    }
}
