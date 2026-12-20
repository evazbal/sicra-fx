package mx.sicra.fx.actividades;

import java.util.prefs.Preferences;

/** Última categoría elegida en el selector de actividades, por pantalla y usuario (preferencias locales). */
final class RecuerdoCategoriaActividad {

    private static final Preferences NODO = Preferences.userRoot().node("mx/sicra/fx/actividades");

    private RecuerdoCategoriaActividad() {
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
