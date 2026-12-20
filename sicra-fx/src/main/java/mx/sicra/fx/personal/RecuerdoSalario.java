package mx.sicra.fx.personal;

import java.util.prefs.Preferences;

/** Último tipo de salario elegido, por usuario de SiCRA, en las preferencias locales del equipo. */
final class RecuerdoSalario {

    private static final Preferences NODO = Preferences.userRoot().node("mx/sicra/fx/personal");

    private RecuerdoSalario() {
    }

    static int ultimo(int idUsuario) {
        return NODO.getInt(clave(idUsuario), 0);
    }

    static void guardar(int idUsuario, int idInsumo) {
        NODO.putInt(clave(idUsuario), idInsumo);
    }

    private static String clave(int idUsuario) {
        return "salario.usuario." + idUsuario;
    }
}
