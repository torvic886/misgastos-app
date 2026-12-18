package com.misgastos.util;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pinta la barra de título de Windows con el color del encabezado de la app (azul noche, texto
 * claro). Sigue siendo la barra del sistema: arrastrar, maximizar, acomodar a un lado y los botones
 * de Windows no cambian. Windows 11 acepta el color exacto; Windows 10 (20H1 o más) queda en modo
 * oscuro. Si Windows no lo permite o algo falla, la barra queda como estaba y no se avisa al
 * usuario: es solo aspecto.
 */
public final class BarraTituloWindows {

    private static final Logger log = LoggerFactory.getLogger(BarraTituloWindows.class);

    /** Atributos de DwmSetWindowAttribute. */
    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
    private static final int DWMWA_BORDER_COLOR = 34;
    private static final int DWMWA_CAPTION_COLOR = 35;
    private static final int DWMWA_TEXT_COLOR = 36;

    /** Colores en formato COLORREF (0x00BBGGRR): -sidebar-bg #111827 y texto #e2e8f0. */
    static final int COLOR_BARRA = colorref(0x11, 0x18, 0x27);
    static final int COLOR_TEXTO = colorref(0xE2, 0xE8, 0xF0);

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .startsWith("windows");
    private static boolean desactivado;

    private interface Dwm extends Library {
        int DwmSetWindowAttribute(HWND hwnd, int atributo, IntByReference valor, int tamano);
    }

    private static Dwm dwm;

    private BarraTituloWindows() {
    }

    static int colorref(int r, int g, int b) {
        return (b << 16) | (g << 8) | r;
    }

    /** Llamar cuando la ventana ya se está mostrando (en el hilo de JavaFX). */
    public static void aplicar(Stage stage) {
        if (!WINDOWS || desactivado || stage == null) {
            return;
        }
        try {
            List<HWND> ventanas = ventanasDe(stage.getTitle());
            for (HWND hwnd : ventanas) {
                pintar(hwnd);
            }
            if (ventanas.isEmpty()) {
                log.debug("No se encontró la ventana «{}» para pintar su barra", stage.getTitle());
            }
        } catch (Throwable t) {
            // Sin JNA, sin dwmapi o Windows antiguo: se deja la barra normal y no se vuelve a intentar
            desactivado = true;
            log.debug("Barra de título con el color de la app no disponible ({})", t.toString());
        }
    }

    private static void pintar(HWND hwnd) {
        if (dwm == null) {
            dwm = Native.load("dwmapi", Dwm.class);
        }
        dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, new IntByReference(1), 4);
        // En Windows 10 estos tres no existen y devuelven error sin cambiar nada
        dwm.DwmSetWindowAttribute(hwnd, DWMWA_CAPTION_COLOR, new IntByReference(COLOR_BARRA), 4);
        dwm.DwmSetWindowAttribute(hwnd, DWMWA_TEXT_COLOR, new IntByReference(COLOR_TEXTO), 4);
        dwm.DwmSetWindowAttribute(hwnd, DWMWA_BORDER_COLOR, new IntByReference(COLOR_BARRA), 4);
        // Con la ventana ya visible Windows no siempre vuelve a dibujar la barra y el borde (quedaban
        // en blanco): se le pide redibujar el marco sin mover ni cambiar el tamaño de la ventana
        User32.INSTANCE.SetWindowPos(hwnd, null, 0, 0, 0, 0,
                SWP_NOSIZE | SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED);
    }

    private static final int SWP_NOSIZE = 0x0001;
    private static final int SWP_NOMOVE = 0x0002;
    private static final int SWP_NOZORDER = 0x0004;
    private static final int SWP_NOACTIVATE = 0x0010;
    private static final int SWP_FRAMECHANGED = 0x0020;

    /** Ventanas de este programa con ese título (sin buscar en las de otros programas). */
    private static List<HWND> ventanasDe(String titulo) {
        List<HWND> encontradas = new ArrayList<>();
        if (titulo == null) {
            return encontradas;
        }
        int proceso = Kernel32.INSTANCE.GetCurrentProcessId();
        User32.INSTANCE.EnumWindows((hwnd, datos) -> {
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(hwnd, pid);
            if (pid.getValue() == proceso) {
                char[] texto = new char[512];
                int largo = User32.INSTANCE.GetWindowText(hwnd, texto, texto.length);
                if (titulo.equals(new String(texto, 0, largo))) {
                    encontradas.add(hwnd);
                }
            }
            return true;
        }, null);
        return encontradas;
    }
}
