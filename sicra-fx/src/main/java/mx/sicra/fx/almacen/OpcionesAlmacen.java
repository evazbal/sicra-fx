package mx.sicra.fx.almacen;

import java.util.Set;
import mx.sicra.core.lotes.RegistroCambios;

/**
 * Lo que la ventana «Almacén» necesita de quien la abre.
 *
 * @param idEmpresa empresa activa
 * @param empresa   razón social, para el título
 * @param idUsuario quien hace los movimientos
 * @param pestanas  las que permite el perfil del usuario (cada una es un módulo de permisos)
 * @param inicial   la pestaña con la que abre
 * @param cambios   bitácora de auditoría
 * @param anfitrion reportes Jasper de SiCRA; puede ser null (sin botones de imprimir)
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesAlmacen(int idEmpresa, String empresa, int idUsuario, Set<Pestana> pestanas, Pestana inicial,
        RegistroCambios cambios, Anfitrion anfitrion, Runnable alCerrar) {

    /** Las pestañas de la ventana, con el módulo de permisos de SiCRA y el tema del manual de cada una. */
    public enum Pestana {
        ENTRADAS("Entradas", 18, true, "EntradaAlmacen"),
        SALIDAS("Salidas", 19, true, "SalidaAlmacen"),
        TRASPASOS("Traspasos", 27, true, "TraspasosAlmacen"),
        DEVOLUCIONES("Devoluciones", 30, true, "DevolucionProveedor"),
        SOBRANTES("Sobrantes", 31, true, "SobranteCampo"),
        AJUSTES("Ajustes de inventario", 36, true, "AjusteInventario"),
        /** Solo consulta: sin módulo propio, aparece con cualquier otro módulo de almacén ({@link #idModulo} = 0). */
        EXISTENCIAS("Existencias", 0, true, "Existencias"),
        ALMACENES("Almacenes", 26, false, "GestionAlmacenes");

        private final String titulo;
        private final int idModulo;
        private final boolean usaAlmacen;
        private final String temaAyuda;

        Pestana(String titulo, int idModulo, boolean usaAlmacen, String temaAyuda) {
            this.titulo = titulo;
            this.idModulo = idModulo;
            this.usaAlmacen = usaAlmacen;
            this.temaAyuda = temaAyuda;
        }

        public String titulo() {
            return titulo;
        }

        /** Módulo de permisos (tabla {@code perfilusuario}); 0 = basta cualquier otro módulo de almacén. */
        public int idModulo() {
            return idModulo;
        }

        /** Trabaja sobre el almacén elegido arriba. */
        public boolean usaAlmacen() {
            return usaAlmacen;
        }

        /** Tema del manual (F1). */
        public String temaAyuda() {
            return temaAyuda;
        }
    }

    /** Reportes de inventario del almacén: completo (RP-039), solo con existencia (RP-082) y su valor (RP-142). */
    public enum ReporteInventario {
        COMPLETO, CON_EXISTENCIA, VALOR
    }

    /** Reportes que vive en SiCRA (Jasper); se llaman en el hilo de Swing con la ventana como dueña. */
    public interface Anfitrion {

        /** Formato de una entrada de almacén. */
        void imprimirEntrada(java.awt.Window w, int idEntrada);

        /** Formato de una salida a campo. */
        void imprimirSalida(java.awt.Window w, int idSalida);

        /** Formato de un traspaso entre almacenes. */
        void imprimirTraspaso(java.awt.Window w, int idTraspaso);

        /** Formato de una devolución a proveedor. */
        void imprimirDevolucion(java.awt.Window w, int idDevolucion);

        /** Formato de un sobrante de campo. */
        void imprimirSobrante(java.awt.Window w, int idSobrante);

        /** Existencias del almacén (0 = todos los de la empresa). */
        void reporteInventario(java.awt.Window w, int idAlmacen, String nombreAlmacen);

        /**
         * Uno de los reportes de inventario del almacén (botón «Imprimir inventario» de Existencias); por omisión solo
         * sabe el completo.
         */
        default void reporteInventario(java.awt.Window w, int idAlmacen, String nombreAlmacen, ReporteInventario cual) {
            if (cual == ReporteInventario.COMPLETO) {
                reporteInventario(w, idAlmacen, nombreAlmacen);
            }
        }

        /** Movimientos de un insumo en el almacén por periodo (reporte RP-049); fechas null = sin límite. */
        default void reporteKardex(java.awt.Window w, int idAlmacen, String nombreAlmacen, int idInsumo,
                java.time.LocalDate desde, java.time.LocalDate hasta) {
        }
    }

    public OpcionesAlmacen {
        pestanas = Set.copyOf(pestanas);
        cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }
}
