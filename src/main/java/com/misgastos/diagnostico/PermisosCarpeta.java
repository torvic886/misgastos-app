package com.misgastos.diagnostico;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Revisa quién puede leer la carpeta de datos (base, respaldos, licencia, registros). DT-008.
 *
 * Solo informa: no cambia permisos. Se consideran propias la cuenta que usa el programa, el
 * sistema y los administradores del equipo; cualquier otra cuenta o grupo con permiso de lectura
 * se devuelve para avisar en el registro.
 */
public final class PermisosCarpeta {

    /** READ_DATA es también «listar carpeta» (LIST_DIRECTORY es el mismo valor en Java). */
    private static final Set<AclEntryPermission> LECTURA = Set.of(AclEntryPermission.READ_DATA);

    private PermisosCarpeta() {
    }

    /** Cuentas ajenas con permiso de lectura, o lista vacía si no las hay o no se puede saber. */
    public static List<String> cuentasAjenas(Path carpeta) throws IOException {
        List<String> ajenas = new ArrayList<>();
        if (!Files.exists(carpeta)) {
            return ajenas;
        }
        AclFileAttributeView vista = Files.getFileAttributeView(carpeta, AclFileAttributeView.class);
        if (vista == null) {
            return ajenas;   // no es NTFS (o no es Windows): no hay listas de permisos que revisar
        }
        String propio = vista.getOwner().getName();
        for (AclEntry e : vista.getAcl()) {
            if (e.type() != AclEntryType.ALLOW || e.permissions().stream().noneMatch(LECTURA::contains)) {
                continue;
            }
            String nombre = e.principal().getName();
            if (!esPropia(nombre, propio) && !ajenas.contains(nombre)) {
                ajenas.add(nombre);
            }
        }
        return ajenas;
    }

    static boolean esPropia(String cuenta, String duenoCarpeta) {
        String c = cuenta.toLowerCase(Locale.ROOT);
        String sinDominio = c.contains("\\") ? c.substring(c.lastIndexOf('\\') + 1) : c;
        String usuario = System.getProperty("user.name", "").toLowerCase(Locale.ROOT);
        return c.equals(duenoCarpeta.toLowerCase(Locale.ROOT))
                || (!usuario.isEmpty() && sinDominio.equals(usuario))
                // SYSTEM y Administradores (los nombres cambian con el idioma de Windows)
                || c.equals("nt authority\\system") || c.equals("nt authority\\sistema")
                || (c.startsWith("builtin\\") && sinDominio.startsWith("administ"));
    }
}
