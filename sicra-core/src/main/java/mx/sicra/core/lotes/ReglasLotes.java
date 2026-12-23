package mx.sicra.core.lotes;

import java.time.LocalDate;
import java.util.List;

/**
 * Las reglas de predios, lotes y melgas, en un solo lugar: validación de la captura, superficie que no rebasa a su
 * contenedor, densidad, objetivos de inducción/cosecha, plantas de la melga implícita y resumen del lote. Sin base de
 * datos ni pantalla.
 */
public final class ReglasLotes {

    /** Cultivo piña (cat_cultivo): su resumen sale siempre de las melgas, nunca de la densidad del programa. */
    public static final int ID_CULTIVO_PINA = 1;

    /** Holgura al comparar superficies (ha): absorbe el ruido de los FLOAT de la base, no cambia la regla. */
    static final double HOLGURA_HA = 1e-4;

    private ReglasLotes() {
    }

    // ------------------------------------------------------------------ validación de la captura

    public enum ValidacionPredio {
        OK(""), SIN_NOMBRE("Se requiere Nombre del Predio"),
        SIN_MUNICIPIO("Falta el Municipio al que pertenece el Predio"),
        SUPERFICIE_INVALIDA("La superficie del Predio debe ser mayor a cero"),
        SIN_PROPIETARIO("Indique el propietario del Predio"), SIN_TENENCIA("Seleccione la tenencia del Predio"),
        /** Ya no bloquea (un predio nuevo no puede tener vencimiento todavía); se conserva por compatibilidad. */
        SIN_VENCIMIENTO("En Predios rentados ingrese la fecha del Vencimiento");

        private final String mensaje;

        ValidacionPredio(String mensaje) {
            this.mensaje = mensaje;
        }

        public String mensaje() {
            return mensaje;
        }
    }

    public enum ValidacionLote {
        OK(""), SIN_NOMBRE("Indique el nombre del Lote"),
        SIN_PROGRAMA("Debe seleccionar un Programa de Aplicaciones"),
        SUPERFICIE_INVALIDA("Indique la Superficie del Lote"), CICLO_INVALIDO("Indique el Ciclo de Producción"),
        SIN_CULTIVO("Seleccione el Cultivo del Lote");

        private final String mensaje;

        ValidacionLote(String mensaje) {
            this.mensaje = mensaje;
        }

        public String mensaje() {
            return mensaje;
        }
    }

    public enum ValidacionMelga {
        OK(""), SIN_IDENTIFICACION("Indique Identificación de la Melga"), SIN_NOPLANTAS("Indique No de Plantas"),
        SUPERFICIE_INVALIDA("Indique la Superficie de la Melga"), SIN_TIPOPLANTA("Seleccione el tipo de Planta"),
        SIN_VARIEDAD("Seleccione la Variedad"), SIN_FECHA("Seleccione una fecha Válida");

        private final String mensaje;

        ValidacionMelga(String mensaje) {
            this.mensaje = mensaje;
        }

        public String mensaje() {
            return mensaje;
        }
    }

    /** @param tenencia null/vacía = sin elegir */
    public static ValidacionPredio validarPredio(String nombre, String municipio, double superficie,
            String propietario, String tenencia) {
        if (vacio(nombre)) {
            return ValidacionPredio.SIN_NOMBRE;
        }
        if (vacio(municipio)) {
            return ValidacionPredio.SIN_MUNICIPIO;
        }
        if (!(superficie > 0)) {
            return ValidacionPredio.SUPERFICIE_INVALIDA;
        }
        if (vacio(propietario)) {
            return ValidacionPredio.SIN_PROPIETARIO;
        }
        if (vacio(tenencia)) {
            return ValidacionPredio.SIN_TENENCIA;
        }
        return ValidacionPredio.OK;
    }

    public static ValidacionLote validarLote(String nombre, String programa, double superficie, boolean cicloValido,
            boolean cultivoValido) {
        if (vacio(nombre)) {
            return ValidacionLote.SIN_NOMBRE;
        }
        if (vacio(programa)) {
            return ValidacionLote.SIN_PROGRAMA;
        }
        if (!(superficie > 0)) {
            return ValidacionLote.SUPERFICIE_INVALIDA;
        }
        if (!cicloValido) {
            return ValidacionLote.CICLO_INVALIDO;
        }
        if (!cultivoValido) {
            return ValidacionLote.SIN_CULTIVO;
        }
        return ValidacionLote.OK;
    }

    public static ValidacionMelga validarMelga(String identificacion, int noPlantas, double superficie,
            String tipoPlanta, String variedad, boolean fechaCapturada, boolean requiereTipoPlanta) {
        if (vacio(identificacion)) {
            return ValidacionMelga.SIN_IDENTIFICACION;
        }
        if (noPlantas <= 0) {
            return ValidacionMelga.SIN_NOPLANTAS;
        }
        if (!(superficie > 0)) {
            return ValidacionMelga.SUPERFICIE_INVALIDA;
        }
        if (requiereTipoPlanta && vacio(tipoPlanta)) {
            return ValidacionMelga.SIN_TIPOPLANTA;
        }
        if (vacio(variedad)) {
            return ValidacionMelga.SIN_VARIEDAD;
        }
        if (!fechaCapturada) {
            return ValidacionMelga.SIN_FECHA;
        }
        return ValidacionMelga.OK;
    }

    // ------------------------------------------------------------------ superficie

    /**
     * ¿Cabe la superficie nueva en el contenedor (lotes de un ciclo en su predio, melgas en su lote)?
     *
     * @param usada    lo que ya suman los demás más el propio registro, si ya estaba contado
     * @param anterior superficie que el registro ya aportaba a {@code usada} (0 si es nuevo o cambia de ciclo)
     */
    public static boolean cabe(double usada, double anterior, double nueva, double maxima) {
        return usada - anterior + nueva <= maxima + HOLGURA_HA;
    }

    // ------------------------------------------------------------------ densidad y plantas

    /** Plantas por hectárea; 0 sin superficie. */
    public static double densidad(int noPlantas, double superficie) {
        return superficie > 0 ? noPlantas / superficie : 0;
    }

    /** Plantas de la melga implícita de un lote de granos: densidad capturada × superficie del lote. */
    public static int plantasImplicitas(int densidad, double superficie) {
        return (int) Math.round(densidad * superficie);
    }

    /** Lo que se muestra del lote: plantas, superficie y densidad, de las melgas o, a falta de ellas, del programa. */
    public record ResumenLote(int noPlantas, double superficie, double densidad, boolean delPrograma) {
    }

    /**
     * Resumen del lote. Si sus melgas no tienen plantas y el cultivo no es piña, se estima con la densidad del
     * programa × superficie del lote (cultivos que todavía no capturan bloques).
     */
    public static ResumenLote resumen(List<Melga> melgas, int idCultivo, double superficieLote,
            int densidadPrograma) {
        int plantas = 0;
        double sup = 0;
        for (Melga m : melgas) {
            plantas += m.noPlantas();
            sup += m.superficie();
        }
        if (plantas == 0 && idCultivo != ID_CULTIVO_PINA && densidadPrograma > 0 && superficieLote > 0) {
            return new ResumenLote((int) Math.round(densidadPrograma * superficieLote), superficieLote,
                    densidadPrograma, true);
        }
        return new ResumenLote(plantas, sup, densidad(plantas, sup), false);
    }

    /** Resumen del lote de granos, desde su melga implícita. */
    public static ResumenLote resumen(MelgaImplicita implicita) {
        return new ResumenLote(implicita.noPlantas(), implicita.superficie(), implicita.densidad(), false);
    }

    // ------------------------------------------------------------------ estado

    public static boolean nuevoEstado(boolean activo) {
        return !activo;
    }

    // ------------------------------------------------------------------ objetivos (inducción / cosecha)

    /** Objetivo del lote tal como se guarda. */
    public record ObjetivoLote(LocalDate induccion, Integer cicloInduccionDias, LocalDate cosecha,
            Integer cicloCosechaDias) {
    }

    /** Lo que muestra la ficha: la fecha y el ciclo capturables (inducción si el cultivo se induce, si no cosecha). */
    public record ObjetivoCaptura(LocalDate fecha, Integer cicloDias) {
    }

    /**
     * Objetivo capturado → lo que se guarda. Cultivo con inducción: lo capturado es la inducción y la cosecha se
     * deriva = inducción + DDTIF (y su ciclo = ciclo a inducción + DDTIF). Sin inducción: lo capturado es la cosecha.
     */
    public static ObjetivoLote objetivoLote(boolean usaInduccion, LocalDate fecha, Integer cicloDias, int ddtif) {
        if (usaInduccion) {
            return new ObjetivoLote(fecha, cicloDias, fecha == null ? null : fecha.plusDays(ddtif),
                    cicloDias == null ? null : cicloDias + ddtif);
        }
        return new ObjetivoLote(null, null, fecha, cicloDias);
    }

    /**
     * Lo guardado → lo que se captura. En cultivos con inducción, los lotes guardados antes de registrar la inducción
     * la deducen = cosecha − DDTIF.
     */
    public static ObjetivoCaptura objetivoParaCaptura(boolean usaInduccion, Lote l, int ddtif) {
        if (!usaInduccion) {
            return new ObjetivoCaptura(l.cosechaObjetivo(), l.cicloObjetivoDias());
        }
        LocalDate ind = l.induccionObjetivo();
        if (ind == null && l.cosechaObjetivo() != null) {
            ind = l.cosechaObjetivo().minusDays(ddtif);
        }
        Integer ci = l.cicloInduccionDias();
        if (ci == null && l.cicloObjetivoDias() != null && l.cicloObjetivoDias() > ddtif) {
            ci = l.cicloObjetivoDias() - ddtif;
        }
        return new ObjetivoCaptura(ind, ci);
    }

    /** Objetivo de la melga tal como se guarda: {inducción, cosecha}. */
    public record ObjetivoMelga(LocalDate induccion, LocalDate cosecha) {
    }

    public static ObjetivoMelga objetivoMelga(boolean usaInduccion, LocalDate fecha, int ddtif) {
        return usaInduccion ? new ObjetivoMelga(fecha, fecha == null ? null : fecha.plusDays(ddtif))
                : new ObjetivoMelga(null, fecha);
    }

    public static LocalDate objetivoMelgaParaCaptura(boolean usaInduccion, Melga m, int ddtif) {
        if (!usaInduccion) {
            return m.cosechaObjetivo();
        }
        if (m.induccionObjetivo() != null) {
            return m.induccionObjetivo();
        }
        return m.cosechaObjetivo() == null ? null : m.cosechaObjetivo().minusDays(ddtif);
    }

    /** Ciclo objetivo capturado (días): vacío, inválido o ≤ 0 = sin ciclo. */
    public static Integer cicloCapturado(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            int v = Integer.parseInt(texto.trim());
            return v > 0 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Plazo de un vencimiento de renta respecto a {@code hoy}: días que faltan (negativo = ya venció). */
    public record PlazoRenta(long dias) {
        public boolean vencido() {
            return dias < 0;
        }

        /** «Vence hoy», «Vence en 1 día», «Vence en 30 días», «Venció hace 5 días». */
        public String texto() {
            if (dias == 0) {
                return "Vence hoy";
            }
            long n = Math.abs(dias);
            String d = n == 1 ? "1 día" : String.format(java.util.Locale.US, "%,d días", n);
            return dias > 0 ? "Vence en " + d : "Venció hace " + d;
        }
    }

    /** Días de aviso antes del vencimiento de la renta (para resaltarlo). */
    public static final int AVISO_RENTA_DIAS = 60;

    public static PlazoRenta plazoRenta(LocalDate vencimiento, LocalDate hoy) {
        return new PlazoRenta(java.time.temporal.ChronoUnit.DAYS.between(hoy, vencimiento));
    }

    static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    // =========================================================================== cosecha proyectada

    /** De dónde sale la fecha de cosecha proyectada de una melga, en orden de prioridad. */
    public enum OrigenCosecha {
        MELGA("cosecha objetivo de la melga"),
        INDUCCION_MELGA("inducción objetivo de la melga + DDTIF"),
        CICLO_LOTE("siembra + ciclo objetivo del lote"),
        INDUCCION_LOTE("inducción objetivo del lote + DDTIF"),
        LOTE("cosecha objetivo del lote");

        private final String texto;

        OrigenCosecha(String texto) {
            this.texto = texto;
        }

        public String texto() {
            return texto;
        }
    }

    /** Fecha de cosecha proyectada y su origen; {@code fecha} nula si la melga no tiene con qué proyectarla. */
    public record CosechaProyectada(LocalDate fecha, OrigenCosecha origen) {
    }

    /**
     * La regla ÚNICA de la fecha de cosecha proyectada de una melga (flujo de efectivo, seguimiento del protocolo,
     * BioBalance…): la primera que exista de cosecha objetivo de la melga → inducción objetivo de la melga + DDTIF →
     * siembra + ciclo objetivo del lote → inducción objetivo del lote + DDTIF → cosecha objetivo del lote.
     * {@link #sqlCosechaProyectada} es la misma regla para las consultas.
     */
    public static CosechaProyectada cosechaProyectada(LocalDate cosechaMelga, LocalDate induccionMelga,
            LocalDate siembra, Integer cicloLoteDias, LocalDate induccionLote, LocalDate cosechaLote, int ddtif) {
        if (cosechaMelga != null) {
            return new CosechaProyectada(cosechaMelga, OrigenCosecha.MELGA);
        }
        if (induccionMelga != null) {
            return new CosechaProyectada(induccionMelga.plusDays(ddtif), OrigenCosecha.INDUCCION_MELGA);
        }
        if (siembra != null && cicloLoteDias != null) {
            return new CosechaProyectada(siembra.plusDays(cicloLoteDias), OrigenCosecha.CICLO_LOTE);
        }
        if (induccionLote != null) {
            return new CosechaProyectada(induccionLote.plusDays(ddtif), OrigenCosecha.INDUCCION_LOTE);
        }
        if (cosechaLote != null) {
            return new CosechaProyectada(cosechaLote, OrigenCosecha.LOTE);
        }
        return new CosechaProyectada(null, null);
    }

    /**
     * {@link #cosechaProyectada} como expresión SQL, con los alias de {@code melgas} y {@code lotes} dados (columnas
     * FechaCosechaObjetivo, FechaInduccionObjetivo, fechaSiembra y CicloObjetivoDias).
     */
    public static String sqlCosechaProyectada(String m, String l, int ddtif) {
        return "COALESCE(" + m + ".FechaCosechaObjetivo, "
                + "DATE_ADD(" + m + ".FechaInduccionObjetivo, INTERVAL " + ddtif + " DAY), "
                + "DATE_ADD(" + m + ".fechaSiembra, INTERVAL " + l + ".CicloObjetivoDias DAY), "
                + "DATE_ADD(" + l + ".FechaInduccionObjetivo, INTERVAL " + ddtif + " DAY), "
                + l + ".FechaCosechaObjetivo)";
    }

    /** Cosecha de una siembra que solo tiene inducción (siembra planificada): inducción + DDTIF, o nula. */
    public static LocalDate cosechaDeInduccion(LocalDate induccion, int ddtif) {
        return induccion == null ? null : induccion.plusDays(ddtif);
    }

    /** {@link #cosechaDeInduccion} como expresión SQL sobre la columna dada. */
    public static String sqlCosechaDeInduccion(String columnaInduccion, int ddtif) {
        return "DATE_ADD(" + columnaInduccion + ", INTERVAL " + ddtif + " DAY)";
    }
}
