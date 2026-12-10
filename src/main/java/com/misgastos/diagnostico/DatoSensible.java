package com.misgastos.diagnostico;

/**
 * Cómo escribir datos personales en el registro sin exponerlos (DT-008).
 *
 * Regla: en el registro van identificadores internos (id de gasto, de empleado, de usuario) y
 * nombres de cuenta del programa; nunca cédulas completas, nombres de clientes o empleados,
 * notas ni valores. Si hace falta reconocer un dato, se usa una versión enmascarada.
 */
public final class DatoSensible {

    private DatoSensible() {
    }

    /** «41911884» → «*****884»: solo los últimos 3 caracteres, suficiente para reconocerla. */
    public static String cedula(String cedula) {
        return ultimos(cedula, 3);
    }

    /**
     * Texto escrito por alguien que podría ser una contraseña (por ejemplo, el usuario de un
     * intento de inicio de sesión fallido): solo la primera letra y el largo, «o*** (5)».
     */
    public static String texto(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "(vacío)";
        }
        return texto.charAt(0) + "*** (" + texto.length() + ")";
    }

    private static String ultimos(String valor, int visibles) {
        if (valor == null) {
            return "(sin dato)";
        }
        String v = valor.trim();
        if (v.length() <= visibles) {
            return "*".repeat(v.length());
        }
        return "*".repeat(v.length() - visibles) + v.substring(v.length() - visibles);
    }
}
