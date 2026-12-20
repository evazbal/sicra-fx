package mx.sicra.fx.insumos;

import java.util.prefs.Preferences;

/** Última categoría elegida en el selector de insumos, por pantalla y usuario (preferencias locales). */
final class RecuerdoCategoria {

    private static final Preferences NODO = Preferences.userRoot().node("mx/sicra/fx/insumos");

    private RecuerdoCategoria() {
    }

    static String ultima(String pantalla, int idUsuario) {
        return NODO.get(clave(pantalla, idUsuario), "");
    }

    static void guardar(String pantalla, int idUsuario, String categoria) {
        NODO.put(clave(pantalla, idUsuario), categoria == null ? "" : categoria);
    }

    private static String clave(String pantalla, int idUsuario) {
        String p = pantalla == null || pantalla.isBlank() ? "general" : pantalla;
        return "categoria." + p + ".usuario." + idUsuario;
    }
}
