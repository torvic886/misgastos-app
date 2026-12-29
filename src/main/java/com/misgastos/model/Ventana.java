package com.misgastos.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ventanas del menú sobre las que se puede dar o quitar permiso a cada usuario. Las entradas sin
 * pantalla (sin rutas) son permisos de acción, por ejemplo modificar quincenas terminadas.
 */
public enum Ventana {

    INICIO("Inicio", "GASTOS", "/fxml/inicio.fxml"),
    /**
     * Tareas con avisos (DEC-067): de todos los usuarios, siempre; no se marca ni se desmarca. No tiene botón en el
     * menú: son las vistas «Lista» y «Se repiten» de Calendario (DEC-085).
     */
    TAREAS("Tareas", "GASTOS", "/fxml/tareas.fxml"),
    /** Calendario del negocio (DEC-069): de todos, como Tareas. */
    CALENDARIO("Calendario", "GASTOS", "/fxml/calendario.fxml"),
    GASTOS("Mis Gastos", "GASTOS", "/fxml/registro-gasto.fxml", "/fxml/lista-gastos.fxml",
            "/fxml/buscar-editar-gastos.fxml", "/fxml/papelera.fxml"),
    INFORMES("Informes", "GASTOS", "/fxml/informes.fxml"),
    CONSULTAS("Consultas", "GASTOS", "/fxml/consulta-totales.fxml"),
    USUARIOS("Usuarios", "PERSONAS", "/fxml/gestion-usuarios.fxml"),
    CLIENTES("Clientes", "PERSONAS", "/fxml/clientes.fxml"),
    BILLETEROS("Billeteros", "PERSONAS", "/fxml/gestion-billeteros.fxml"),
    REPORTES_BILLETEROS("Reportes Billeteros", "PERSONAS", "/fxml/reportes-billeteros.fxml"),
    TURNOS("Turnos", "PERSONAS", "/fxml/gestion-turnos.fxml"),
    NOMINA("Nómina", "PERSONAS", "/fxml/nomina.fxml"),
    /** Permiso de acción (DEC-018): guardar cambios de turnos u horas en una quincena terminada. */
    MODIFICAR_QUINCENAS("Modificar quincenas terminadas", "PERSONAS"),
    MAQUINAS("Máquinas", "MAQUINAS", "/fxml/gestion-maquinas.fxml"),
    CONTADORES("Contadores", "MAQUINAS", "/fxml/contadores.fxml"),
    /**
     * Inteligencia de negocios: tablero (fase 1, DEC-051), análisis (fase 2, DEC-052) y plano del casino
     * (fase 3, DEC-053; el modo estructural además exige Administrador general). Solo el
     * Administrador general y quien él marque.
     */
    BI_TABLERO("Inteligencia de negocios", "BI", "/fxml/bi-tablero.fxml", "/fxml/bi-analisis.fxml",
            "/fxml/bi-plano.fxml"),
    PRESUPUESTOS("Presupuestos", "SISTEMA", "/fxml/presupuestos.fxml"),
    REGISTRO_CAMBIOS("Registro de cambios", "SISTEMA", "/fxml/registro-cambios.fxml"),
    CORREGIR_DATOS("Corregir datos", "SISTEMA", "/fxml/corregir-datos.fxml"),
    RESPALDO("Respaldo", "SISTEMA", "/fxml/respaldo.fxml"),
    DIAGNOSTICO("Diagnóstico y registros", "SISTEMA", "/fxml/diagnostico.fxml");

    private final String etiqueta;
    private final String grupo;
    private final String[] rutas;

    Ventana(String etiqueta, String grupo, String... rutas) {
        this.etiqueta = etiqueta;
        this.grupo = grupo;
        this.rutas = rutas;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public String getGrupo() {
        return grupo;
    }

    /** true si es de todos y no se puede quitar: no lleva casilla en los permisos (Tareas, DEC-067). */
    public boolean esDeTodos() {
        return this == TAREAS || this == CALENDARIO;
    }

    /** true si es una pantalla del menú; false si es un permiso de acción sin pantalla. */
    public boolean esPantalla() {
        return rutas.length > 0;
    }

    /** La ventana a la que pertenece una pantalla (ruta del .fxml), o null si no está controlada. */
    public static Ventana deRuta(String ruta) {
        if (ruta == null) {
            return null;
        }
        for (Ventana v : values()) {
            for (String r : v.rutas) {
                if (ruta.equals(r)) {
                    return v;
                }
            }
        }
        return null;
    }

    /** true para los roles que pueden borrar y corregir en masa (DEC-075). */
    public static boolean esRolAdministrador(String rol) {
        return "ADMINISTRADOR".equals(rol) || "ADMIN".equals(rol) || "ADMIN_GENERAL".equals(rol);
    }

    /** true si a ese rol se le puede marcar la ventana en los permisos. */
    public boolean sePuedeDarA(String rol) {
        return this != USUARIOS && (this != CORREGIR_DATOS || esRolAdministrador(rol));
    }

    /** Lo que cada rol puede abrir hoy, sin permisos guardados. Es el comportamiento de siempre. */
    public static Set<Ventana> porDefecto(String rol) {
        if ("USUARIO".equals(rol) || "USER".equals(rol)) {
            return EnumSet.of(INICIO, TAREAS, CALENDARIO, GASTOS, CLIENTES, BILLETEROS, REPORTES_BILLETEROS);
        }
        EnumSet<Ventana> todas = EnumSet.allOf(Ventana.class);
        if (!"ADMIN_GENERAL".equals(rol)) {
            todas.remove(USUARIOS);
            // Desmarcada por defecto: el Administrador general la puede marcar (DEC-046)
            todas.remove(NOMINA);
            // Solo si el Administrador general lo marca (DEC-018)
            todas.remove(MODIFICAR_QUINCENAS);
            // Utilidad por máquina y gastos: solo si el Administrador general lo marca (2026-12-16)
            todas.remove(BI_TABLERO);
        }
        return todas;
    }

    /** Convierte "INICIO,GASTOS" en un conjunto; ignora nombres desconocidos. */
    public static Set<Ventana> desdeTexto(String texto) {
        EnumSet<Ventana> resultado = EnumSet.noneOf(Ventana.class);
        if (texto == null) {
            return resultado;
        }
        for (String parte : texto.split(",")) {
            String nombre = parte.trim();
            if (nombre.isEmpty()) {
                continue;
            }
            try {
                resultado.add(valueOf(nombre));
            } catch (IllegalArgumentException ignorada) {
                // un nombre que ya no existe no debe romper el inicio de sesión
            }
        }
        return resultado;
    }

    public static String aTexto(Set<Ventana> ventanas) {
        StringBuilder sb = new StringBuilder();
        for (Ventana v : values()) {
            if (ventanas.contains(v)) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(v.name());
            }
        }
        return sb.toString();
    }

    /**
     * Ventanas efectivas de un usuario. El Administrador general siempre tiene todas,
     * incluidas las que se agreguen después, sin importar los permisos guardados.
     * Sin permisos guardados (null) los demás usan los de su rol.
     * Usuarios es exclusiva del Administrador general. Nómina viene desmarcada en todos los roles y
     * solo la tiene quien el Administrador general marque (DEC-046); lo mismo Inteligencia de negocios.
     * Corregir datos es solo de administradores, aunque a un usuario normal se le haya marcado (DEC-075).
     */
    public static Set<Ventana> efectivas(String rol, String permisosGuardados) {
        if ("ADMIN_GENERAL".equals(rol)) {
            return EnumSet.allOf(Ventana.class);
        }
        if (permisosGuardados == null) {
            return porDefecto(rol);
        }
        Set<Ventana> resultado = desdeTexto(permisosGuardados);
        resultado.removeIf(v -> !v.sePuedeDarA(rol));
        resultado.add(TAREAS);
        resultado.add(CALENDARIO);
        return resultado;
    }
}