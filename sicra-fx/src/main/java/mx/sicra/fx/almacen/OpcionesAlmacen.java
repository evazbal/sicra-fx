package mx.sicra.fx.almacen;

import java.util.Set;
import mx.sicra.core.lotes.RegistroCambios;

/**
 * Lo que la ventana «Almacén» necesita de quien la abre.
 *
 * @param idEmpresa empresa activa
 * @param empresa   razón social, para el título
 * @param idUsuario quien hace los ajustes
 * @param pestanas  las que permite el perfil del usuario (cada una es un módulo de permisos)
 * @param inicial   la pestaña con la que abre
 * @param cambios   bitácora de auditoría
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesAlmacen(int idEmpresa, String empresa, int idUsuario, Set<Pestana> pestanas, Pestana inicial,
        RegistroCambios cambios, Runnable alCerrar) {

    /** Las pestañas de la ventana, con el módulo de permisos de SiCRA que corresponde a cada una. */
    public enum Pestana {
        AJUSTES("Ajustes de inventario", 36, true),
        ALMACENES("Almacenes", 26, false);

        private final String titulo;
        private final int idModulo;
        private final boolean usaAlmacen;

        Pestana(String titulo, int idModulo, boolean usaAlmacen) {
            this.titulo = titulo;
            this.idModulo = idModulo;
            this.usaAlmacen = usaAlmacen;
        }

        public String titulo() {
            return titulo;
        }

        /** Módulo de permisos (tabla {@code perfilusuario}). */
        public int idModulo() {
            return idModulo;
        }

        /** Trabaja sobre el almacén elegido arriba. */
        public boolean usaAlmacen() {
            return usaAlmacen;
        }
    }

    public OpcionesAlmacen {
        pestanas = Set.copyOf(pestanas);
        cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }
}
