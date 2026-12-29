package com.misgastos.service;

import com.misgastos.model.Ventana;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Permiso que se comprueba antes de ejecutar una operación que cambia datos (DEC-075). Lo revisa
 * {@code PermisosConfig} con {@link ControlPermisos} en cada llamada desde fuera del servicio.
 *
 * Si la operación forma parte de otra que ya se autorizó (por ejemplo «Ya lo hice» de Tareas, que
 * registra su gasto), vale el permiso de la primera y no se vuelve a preguntar.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequierePermiso {

    /** Basta con tener una de estas ventanas. */
    Ventana[] value();

    /** true si además exige el rol de administrador (borrar y corregir en masa). */
    boolean soloAdministrador() default false;
}
