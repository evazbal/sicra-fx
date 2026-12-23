package mx.sicra.core.lotes;

/** Resultados de borrar un predio, un lote o una melga: o se borró, o qué registros lo impiden. */
public final class Borrado {

    private Borrado() {
    }

    public enum Predio {
        OK("Predio eliminado correctamente"), EN_USO_LOTES("el Predio tiene Lotes registrados"),
        EN_USO_RENTA("el Predio tiene Vencimientos de Renta registrados"),
        EN_USO_CONTRATOS("el Predio tiene Contratos de Arrendamiento registrados"),
        EN_USO_SALIDA_ALMACEN("el Predio tiene Salidas de Almacén registradas"),
        EN_USO_SOBRANTE_CAMPO("el Predio tiene Sobrante de Campo registrado"),
        ERROR("No fue posible eliminar el Predio (0 filas afectadas)");

        private final String texto;

        Predio(String texto) {
            this.texto = texto;
        }

        public String mensaje() {
            return name().startsWith("EN_USO") ? "No es posible eliminar: " + texto : texto;
        }
    }

    public enum Lote {
        OK("Lote eliminado correctamente"), EN_USO_MELGAS("el Lote tiene Melgas registradas"),
        EN_USO_CROQUIS("el Lote tiene un Croquis guardado"),
        EN_USO_ORDEN_TECNICA("el Lote tiene Órdenes Técnicas registradas"),
        EN_USO_GASTO_DISTRIBUIDO("el Lote tiene Gastos Distribuidos registrados"),
        EN_USO_SOBRANTE_CAMPO("el Lote tiene Sobrante de Campo registrado"),
        EN_USO_SALIDA_ALMACEN("el Lote tiene Salidas de Almacén registradas"),
        EN_USO_ANALISIS_SUELO("el Lote tiene Análisis de Suelo registrados"),
        ERROR("No fue posible eliminar el Lote (0 filas afectadas)");

        private final String texto;

        Lote(String texto) {
            this.texto = texto;
        }

        public String mensaje() {
            return name().startsWith("EN_USO") ? "No es posible eliminar: " + texto : texto;
        }
    }

    public enum Melga {
        OK("Registro de la Melga Eliminado Correctamente"),
        EN_USO_ACTIVIDADES("la Melga tiene Actividades registradas"),
        EN_USO_COSECHA("la Melga tiene Cosecha/Embarques registrados"),
        EN_USO_CRECIMIENTO("la Melga tiene Monitoreo de Crecimiento registrado"),
        ERROR("No es posible eliminar el Registro de la Melga (0 filas afectadas)");

        private final String texto;

        Melga(String texto) {
            this.texto = texto;
        }

        public String mensaje() {
            return name().startsWith("EN_USO") ? "No es posible eliminar: " + texto : texto;
        }
    }
}
