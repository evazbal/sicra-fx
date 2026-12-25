package mx.sicra.core.salud;

/**
 * Un dato incompleto o contradictorio encontrado por Salud de datos: qué es, qué tan grave y a qué pantalla/registro
 * llevar al usuario para corregirlo («Ir a corregir»). Los identificadores que no apliquen quedan en 0 / null.
 */
public record Hallazgo(Severidad severidad, String area, String regla, String registro, String descripcion,
        Destino destino, int idPredio, int idLote, int idMelga, int idEstacion, int idInsumo, String nombre,
        int idPrograma, int idAplicacion, int idActividadMelga, int idGasto) {

    /** Gravedad: CRITICO altera cálculos (clima, superficie, densidad, balances); AVISO = dato incompleto. */
    public enum Severidad {
        CRITICO("Crítico"), AVISO("Aviso"), INFO("Info");

        private final String etiqueta;

        Severidad(String e) {
            etiqueta = e;
        }

        public String etiqueta() {
            return etiqueta;
        }
    }

    /** Pantalla a la que lleva «Ir a corregir». */
    public enum Destino {
        LOTE, MELGA, ESTACION, INSUMO, PRECIO, APLICACION, ACTIVIDAD, GASTO, NINGUNO
    }

    public Hallazgo(Severidad severidad, String area, String regla, String registro, String descripcion,
            Destino destino) {
        this(severidad, area, regla, registro, descripcion, destino, 0, 0, 0, 0, 0, null, 0, 0, 0, 0);
    }

    public Hallazgo lote(int predio, int lote) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, predio, lote, idMelga,
                idEstacion, idInsumo, nombre, idPrograma, idAplicacion, idActividadMelga, idGasto);
    }

    public Hallazgo melga(int predio, int lote, int melga) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, predio, lote, melga,
                idEstacion, idInsumo, nombre, idPrograma, idAplicacion, idActividadMelga, idGasto);
    }

    /** Actividad de campo (Eventos): predio, lote, melga donde está registrada y la actividad. */
    public Hallazgo actividad(int predio, int lote, int melga, int actividadMelga) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, predio, lote, melga,
                idEstacion, idInsumo, nombre, idPrograma, idAplicacion, actividadMelga, idGasto);
    }

    /** Gasto distribuible (actividades_distribuibles). */
    public Hallazgo gasto(int gasto) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, idPredio, idLote, idMelga,
                idEstacion, idInsumo, nombre, idPrograma, idAplicacion, idActividadMelga, gasto);
    }

    public Hallazgo estacion(int estacion) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, idPredio, idLote, idMelga,
                estacion, idInsumo, nombre, idPrograma, idAplicacion, idActividadMelga, idGasto);
    }

    public Hallazgo insumo(int insumo, String nombreInsumo) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, idPredio, idLote, idMelga,
                idEstacion, insumo, nombreInsumo, idPrograma, idAplicacion, idActividadMelga, idGasto);
    }

    public Hallazgo aplicacion(int programa, int aplicacion) {
        return new Hallazgo(severidad, area, regla, registro, descripcion, destino, idPredio, idLote, idMelga,
                idEstacion, idInsumo, nombre, programa, aplicacion, idActividadMelga, idGasto);
    }

    /**
     * Id (folio) del registro que hay que corregir, según el destino: la actividad de la melga, la melga, el lote, el
     * insumo, la aplicación, el gasto o la estación; 0 si no lleva a ningún registro. El hallazgo en sí no tiene id: se
     * calcula en cada revisión.
     */
    public int idRegistro() {
        return switch (destino) {
            case LOTE -> idLote;
            case MELGA -> idMelga;
            case ACTIVIDAD -> idActividadMelga;
            case INSUMO, PRECIO -> idInsumo;
            case APLICACION -> idAplicacion;
            case GASTO -> idGasto;
            case ESTACION -> idEstacion;
            case NINGUNO -> 0;
        };
    }

    /** Qué es el registro de {@link #idRegistro()}: «actividad», «melga», «lote»…; vacío si no hay. */
    public String tipoRegistro() {
        return switch (destino) {
            case LOTE -> "lote";
            case MELGA -> "melga";
            case ACTIVIDAD -> "actividad";
            case INSUMO, PRECIO -> "insumo";
            case APLICACION -> "aplicación";
            case GASTO -> "gasto";
            case ESTACION -> "estación";
            case NINGUNO -> "";
        };
    }

    /** Tiene a dónde ir a corregirlo. */
    public boolean corregible() {
        return destino != Destino.NINGUNO;
    }
}
