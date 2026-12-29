package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.licencia.CodigoSoporte;
import com.misgastos.model.Usuario;
import com.misgastos.service.UsuarioService;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Ventana «¿Olvidaste tu contraseña?» del login (DEC-027).
 *
 * Muestra el código de solicitud, recibe el código de desbloqueo del proveedor y, si es válido,
 * deja entrar una vez como Administrador general o ponerle una contraseña nueva. Primero pregunta la
 * cuenta: si es de un usuario, el código solo restablece su propia contraseña (DEC-080). Devuelve la cuenta
 * con la que hay que abrir el programa, o vacío si se cerró sin terminar.
 */
final class DialogoSoporte {

    private DialogoSoporte() {
    }

    static Optional<Usuario> mostrar(Window dueno, UsuarioService usuarios, String usuarioEscrito) {
        return mostrar(dueno, usuarios, usuarioEscrito, CodigoSoporte.conLlavesDelPrograma());
    }

    static Optional<Usuario> mostrar(Window dueno, UsuarioService usuarios, String usuarioEscrito,
                                     CodigoSoporte codigo) {
        Dialog<Usuario> dialogo = new Dialog<>();
        if (dueno != null) {
            dialogo.initOwner(dueno);
        }
        dialogo.setTitle("Recuperar contraseña");
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(new ButtonType("Cerrar", ButtonType.CANCEL.getButtonData()));
        dialogo.setResultConverter(b -> null);   // «Cerrar» nunca cuenta como un código aceptado
        dialogo.getDialogPane().setPrefWidth(500);

        if (usuarios.buscarAdministradorGeneral().isEmpty()) {
            dialogo.getDialogPane().setContent(texto("No hay un Administrador general activo en este equipo. "
                    + "Comunícate con tu proveedor."));
            dialogo.showAndWait();
            return Optional.empty();
        }

        dialogo.getDialogPane().setContent(pasoCuenta(dialogo, codigo, usuarios, usuarioEscrito));
        try {
            return dialogo.showAndWait();
        } finally {
            codigo.cerrar();   // la solicitud deja de servir al cerrar la ventana
        }
    }

    /** Solo pide y comprueba el código de desbloqueo (DEC-079: clave olvidada de Respaldo de datos). */
    static Optional<CodigoSoporte.Autorizacion> autorizar(Window dueno, String tituloVentana) {
        return autorizar(dueno, tituloVentana, CodigoSoporte.conLlavesDelPrograma());
    }

    static Optional<CodigoSoporte.Autorizacion> autorizar(Window dueno, String tituloVentana, CodigoSoporte codigo) {
        Dialog<CodigoSoporte.Autorizacion> dialogo = new Dialog<>();
        if (dueno != null) {
            dialogo.initOwner(dueno);
        }
        dialogo.setTitle(tituloVentana);
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(new ButtonType("Cerrar", ButtonType.CANCEL.getButtonData()));
        dialogo.setResultConverter(b -> null);   // «Cerrar» nunca cuenta como un código aceptado
        dialogo.getDialogPane().setPrefWidth(500);
        dialogo.getDialogPane().setContent(pasoSolicitud(codigo, codigo.nuevaSolicitud(), a -> {
            dialogo.setResult(a);
            dialogo.close();
        }));
        try {
            return dialogo.showAndWait();
        } finally {
            codigo.cerrar();
        }
    }

    private static void cambiar(Dialog<?> dialogo, VBox contenido) {
        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getScene().getWindow().sizeToScene();
    }

    // ==================== PASO 0: DE QUIÉN ES LA CONTRASEÑA (DEC-080) ====================

    /** Lo escribe el proveedor cuando viene a dar soporte y no sabe el nombre de la cuenta principal. */
    private static final String PALABRA_SOPORTE = "soporte";

    /** Un solo camino: según la cuenta escrita, el código es de un usuario («U-») o del general («S-»). */
    private static VBox pasoCuenta(Dialog<Usuario> dialogo, CodigoSoporte codigo, UsuarioService usuarios,
                                   String usuarioEscrito) {
        TextField usuario = new TextField(usuarioEscrito);
        usuario.setPromptText("Tu usuario");
        Label error = error();
        Button continuar = new Button("Continuar");
        continuar.getStyleClass().add("primary-button");
        continuar.setMaxWidth(Double.MAX_VALUE);
        continuar.setDefaultButton(true);
        continuar.setOnAction(e -> {
            String nombre = usuario.getText().trim();
            Optional<Usuario> cuenta = usuarios.buscarParaRestablecer(nombre);
            if (cuenta.isPresent()) {
                cambiar(dialogo, pasoSolicitud(codigo, codigo.nuevaSolicitudUsuario(cuenta.get().getUsername()),
                        a -> cambiar(dialogo, pasoContrasenaUsuario(dialogo, a, usuarios))));
            } else if (PALABRA_SOPORTE.equalsIgnoreCase(nombre) || usuarios.buscarAdministradorGeneral()
                    .filter(g -> g.getUsername().equals(nombre)).isPresent()) {
                cambiar(dialogo, pasoSolicitud(codigo, codigo.nuevaSolicitud(),
                        a -> cambiar(dialogo, pasoAccion(dialogo, a, usuarios))));
            } else {
                error.setText(nombre.isEmpty() ? "Escribe tu usuario."
                        : "No hay una cuenta activa con ese usuario. Revisa cómo está escrito.");
                error.getScene().getWindow().sizeToScene();
            }
        });

        VBox caja = new VBox(12, titulo("¿Olvidaste tu contraseña?"),
                texto("Escribe tu usuario. Te daremos un código para enviarle a tu proveedor."),
                usuario, continuar, error);
        caja.setPadding(new Insets(16));
        return caja;
    }

    // ==================== PASO 1: SOLICITUD Y DESBLOQUEO ====================

    private static VBox pasoSolicitud(CodigoSoporte codigo, String solicitud,
                                      Consumer<CodigoSoporte.Autorizacion> alAceptar) {
        Label titulo = titulo("Envía este código a tu proveedor");
        Label explicacion = texto("Te responderá con un código de desbloqueo. Pégalo abajo sin cerrar esta ventana.");

        Label lblSolicitud = new Label(solicitud);
        lblSolicitud.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 22px; -fx-font-weight: bold;");
        Button copiar = new Button("Copiar");
        copiar.getStyleClass().add("search-button");
        copiar.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(solicitud);
            Clipboard.getSystemClipboard().setContent(c);
            copiar.setText("Copiado");
        });
        HBox filaSolicitud = new HBox(12, lblSolicitud, copiar);
        filaSolicitud.setAlignment(Pos.CENTER_LEFT);

        TextArea txtDesbloqueo = new TextArea();
        txtDesbloqueo.setPromptText("Pega aquí el código de desbloqueo");
        txtDesbloqueo.setWrapText(true);
        txtDesbloqueo.setPrefRowCount(4);
        txtDesbloqueo.setStyle("-fx-font-family: 'Consolas', monospace;");

        Label error = error();
        Button verificar = new Button("Verificar código");
        verificar.getStyleClass().add("primary-button");
        verificar.setDefaultButton(true);
        verificar.setOnAction(e -> {
            Optional<CodigoSoporte.Autorizacion> a = codigo.verificar(txtDesbloqueo.getText());
            if (a.isEmpty()) {
                error.setText("El código de desbloqueo no corresponde a esta solicitud. Revisa que lo hayas "
                        + "pegado completo o pide uno nuevo.");
                error.getScene().getWindow().sizeToScene();
                return;
            }
            alAceptar.accept(a.get());
        });

        VBox caja = new VBox(12, titulo, explicacion, filaSolicitud, txtDesbloqueo, error, verificar);
        caja.setPadding(new Insets(16));
        return caja;
    }

    // ==================== PASO 2: QUÉ HACER CON EL CÓDIGO ====================

    /** Código «U-»: solo la contraseña de la cuenta que lo pidió, sin entrar como nadie más. */
    private static VBox pasoContrasenaUsuario(Dialog<Usuario> dialogo, CodigoSoporte.Autorizacion autorizacion,
                                              UsuarioService usuarios) {
        PasswordField nueva = new PasswordField();
        nueva.setPromptText("Contraseña nueva (mínimo " + UsuarioService.LARGO_MINIMO_SOPORTE + " caracteres)");
        PasswordField repetir = new PasswordField();
        repetir.setPromptText("Repite la contraseña nueva");
        Label error = error();
        Button guardar = new Button("Guardar contraseña y entrar");
        guardar.getStyleClass().add("primary-button");
        guardar.setMaxWidth(Double.MAX_VALUE);
        guardar.setDefaultButton(true);
        guardar.setOnAction(e -> {
            if (!nueva.getText().equals(repetir.getText())) {
                error.setText("Las dos contraseñas no coinciden.");
                return;
            }
            try {
                dialogo.setResult(usuarios.restablecerUsuarioConSoporte(autorizacion, nueva.getText()));
                dialogo.close();
            } catch (Exception ex) {
                error.setText(CodigoError.texto(ex));
            }
        });
        VBox caja = new VBox(12, titulo("Código aceptado"),
                texto("Crea la contraseña nueva de «" + autorizacion.cuenta().orElse("") + "»."),
                nueva, repetir, guardar, error);
        caja.setPadding(new Insets(16));
        return caja;
    }

    private static VBox pasoAccion(Dialog<Usuario> dialogo, CodigoSoporte.Autorizacion autorizacion,
                                   UsuarioService usuarios) {
        Label titulo = titulo("Código aceptado");
        Label explicacion = texto("Puedes entrar una vez como Administrador general (para dar soporte) "
                + "o ponerle una contraseña nueva (si se olvidó). Quedará registrado en Registro de cambios.");

        Button entrar = new Button("Entrar como Administrador general");
        entrar.getStyleClass().add("search-button");
        entrar.setMaxWidth(Double.MAX_VALUE);

        PasswordField nueva = new PasswordField();
        nueva.setPromptText("Contraseña nueva (mínimo " + UsuarioService.LARGO_MINIMO_SOPORTE + " caracteres)");
        PasswordField repetir = new PasswordField();
        repetir.setPromptText("Repite la contraseña nueva");
        Button guardar = new Button("Guardar contraseña y entrar");
        guardar.getStyleClass().add("primary-button");
        guardar.setMaxWidth(Double.MAX_VALUE);

        Label error = error();

        entrar.setOnAction(e -> {
            try {
                dialogo.setResult(usuarios.entrarConSoporte(autorizacion));
                dialogo.close();
            } catch (Exception ex) {
                error.setText(CodigoError.texto(ex));
            }
        });
        guardar.setOnAction(e -> {
            if (!nueva.getText().equals(repetir.getText())) {
                error.setText("Las dos contraseñas no coinciden.");
                return;
            }
            try {
                dialogo.setResult(usuarios.restablecerConSoporte(autorizacion, nueva.getText()));
                dialogo.close();
            } catch (Exception ex) {
                error.setText(CodigoError.texto(ex));
            }
        });

        Label o = texto("o");
        o.setAlignment(Pos.CENTER);
        o.setMaxWidth(Double.MAX_VALUE);
        VBox caja = new VBox(12, titulo, explicacion, entrar, o, nueva, repetir, guardar, error);
        caja.setPadding(new Insets(16));
        return caja;
    }

    // ==================== AUXILIARES ====================

    private static Label titulo(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");
        return l;
    }

    private static Label texto(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);   // completo, sin «…»
        l.setMaxWidth(460);
        return l;
    }

    private static Label error() {
        Label l = new Label();
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);   // completo, sin «…»
        l.setMaxWidth(460);
        l.setStyle("-fx-text-fill: #b91c1c;");
        return l;
    }
}
