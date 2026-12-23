package mx.sicra.core.lotes;

import java.sql.SQLException;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Altas, cambios y bajas de predios, lotes y melgas con todas sus reglas ({@link ReglasLotes}): lo que no cumple se
 * rechaza con {@link ErrorNegocio} y un mensaje para el usuario.
 */
public class LotesServicio {

    private final LotesRepositorio repo;
    private Integer ddtif;

    public LotesServicio(LotesRepositorio repo) {
        this.repo = repo;
    }

    public LotesRepositorio repositorio() {
        return repo;
    }

    /** Días de inducción a cosecha (parámetro global), leído una vez. */
    public int ddtif() throws SQLException {
        if (ddtif == null) {
            ddtif = repo.diasCosechaPostInduccion();
        }
        return ddtif;
    }

    // =========================================================================== predios

    /**
     * Alta (id 0) o cambio del predio. Al cambiar, la superficie no puede quedar por debajo de lo que ya suman sus
     * lotes en algún ciclo.
     *
     * @return el id del predio
     */
    public int guardarPredio(Predio p) throws SQLException {
        ReglasLotes.ValidacionPredio v = ReglasLotes.validarPredio(p.nombre(), p.municipio(), p.superficie(),
                p.propietario(), p.tenencia());
        if (v != ReglasLotes.ValidacionPredio.OK) {
            throw new ErrorNegocio(v.mensaje());
        }
        if (p.id() == 0) {
            return repo.insertarPredio(p);
        }
        for (LotesRepositorio.SuperficieCiclo s : repo.superficiePorCiclo(p.id())) {
            if (!ReglasLotes.cabe(s.superficie(), 0, 0, p.superficie())) {
                throw new ErrorNegocio(String.format(java.util.Locale.US,
                        "La superficie del Predio (%,.2f ha) quedaría por debajo de lo que suman sus Lotes en el "
                        + "ciclo %s (%,.2f ha).", p.superficie(), s.ciclo(), s.superficie()));
            }
        }
        repo.actualizarPredio(p);
        return p.id();
    }

    /**
     * Alta (id 0) o corrección de un vencimiento de renta del predio. La fecha es obligatoria y no se repite en el
     * mismo predio; solo a un predio RENTADO se le agregan vencimientos (los de uno que dejó de serlo se pueden
     * corregir o borrar).
     *
     * @return el id del vencimiento
     */
    public int guardarVencimientoRenta(Predio p, int id, java.time.LocalDate fecha) throws SQLException {
        if (p == null || p.id() <= 0) {
            throw new ErrorNegocio("Guarde primero el Predio");
        }
        if (fecha == null) {
            throw new ErrorNegocio("Indique la fecha de vencimiento de la Renta");
        }
        if (id == 0 && !p.rentado()) {
            throw new ErrorNegocio("Solo los predios con tenencia RENTADO llevan vencimiento de Renta");
        }
        for (VencimientoRenta v : repo.vencimientosRenta(p.id())) {
            if (v.id() != id && fecha.equals(v.fecha())) {
                throw new ErrorNegocio("El vencimiento del " + fecha.format(
                        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " ya está registrado");
            }
        }
        if (id == 0) {
            return repo.insertarVencimientoRenta(p.id(), fecha);
        }
        repo.actualizarVencimientoRenta(id, fecha);
        return id;
    }

    public void borrarVencimientoRenta(int id) throws SQLException {
        if (!repo.borrarVencimientoRenta(id)) {
            throw new ErrorNegocio("El vencimiento ya no existe");
        }
    }

    /** Aviso tras guardar o elegir un predio rentado sin vencimiento capturado; null si no hace falta. */
    public String avisoVencimiento(Predio p) throws SQLException {
        return p.id() > 0 && p.rentado() && !repo.tieneVencimientoRenta(p.id())
                ? "Recuerde ingresar la fecha del vencimiento de la Renta" : null;
    }

    public Borrado.Predio borrarPredio(int idPredio) throws SQLException {
        return repo.borrarPredio(idPredio);
    }

    // =========================================================================== lotes

    /** Alta o cambio del lote con su sistema de cultivo y, en granos, su melga implícita. @return el id */
    public int guardarLote(CapturaLote c) throws SQLException {
        CultivoLote cultivo = c.cultivo();
        ReglasLotes.ValidacionLote v = ReglasLotes.validarLote(c.nombre(), c.programa(), c.superficie(),
                c.idCiclo() > 0, cultivo != null && cultivo.id() > 0);
        if (v != ReglasLotes.ValidacionLote.OK) {
            throw new ErrorNegocio(v.mensaje());
        }
        Lote original = c.id() == 0 ? null : repo.lote(c.id());
        if (c.id() != 0 && original == null) {
            throw new ErrorNegocio("El Lote ya no existe; vuelva a cargar la lista.");
        }
        // El cultivo se fija al crear el lote: en un cambio manda el guardado.
        if (original != null && original.idCultivo() != cultivo.id()) {
            CultivoLote guardado = repo.cultivos().stream().filter(x -> x.id() == original.idCultivo()).findFirst()
                    .orElse(cultivo);
            cultivo = guardado;
        }
        boolean granos = !cultivo.seSubdivideEnMelgas();
        MelgaImplicita implicita = null;
        if (granos) {
            if (c.siembra() == null) {
                throw new ErrorNegocio("Capture la Fecha de Siembra del Lote");
            }
            if (c.densidad() <= 0) {
                throw new ErrorNegocio("Capture la Densidad (plantas/ha) del Lote");
            }
            if (c.idVariedad() == 0) {
                throw new ErrorNegocio("Seleccione la Variedad del Lote");
            }
            implicita = new MelgaImplicita(0, c.superficie(), ReglasLotes.plantasImplicitas(c.densidad(),
                    c.superficie()), c.siembra(), c.idVariedad(), null);
        }
        double usada = repo.superficieLotes(c.idPredio(), c.idCiclo());
        double anterior = original != null && original.idCiclo() == c.idCiclo() ? original.superficie() : 0;
        double maxima = superficiePredio(c.idPredio());
        if (!ReglasLotes.cabe(usada, anterior, c.superficie(), maxima)) {
            throw new ErrorNegocio("No se puede rebasar la Superficie total del Predio (en el Ciclo seleccionado)");
        }
        ReglasLotes.ObjetivoLote obj = ReglasLotes.objetivoLote(cultivo.usaInduccionFloral(), c.objetivoFecha(),
                c.objetivoCiclo(), ddtif());
        Lote l = new Lote(c.id(), c.idPredio(), c.idProgNut(), c.programa(), null, c.idCiclo(), c.ciclo(), c.nombre(),
                c.superficie(), original == null || original.activo(), c.idEstacion(), obj.cosecha(),
                obj.cicloCosechaDias(), obj.induccion(), obj.cicloInduccionDias(), c.fertilidadSuelo(), cultivo.id(),
                granos ? c.rendimientoObjetivo() : null, c.latitud(), c.longitud(), c.idProtocolo());
        SistemaCultivo sc = c.sistema() == null ? SistemaCultivo.vacio() : c.sistema();
        if (original == null) {
            return repo.insertarLote(l, sc, implicita);
        }
        repo.actualizarLote(l, sc, implicita);
        return l.id();
    }

    private double superficiePredio(int idPredio) throws SQLException {
        Double s = repo.superficiePredio(idPredio);
        if (s == null) {
            throw new ErrorNegocio("El Predio ya no existe; vuelva a cargar la lista.");
        }
        return s;
    }

    /** Cierra un lote activo o reactiva uno cerrado. @return el nuevo estado (true = activo) */
    public boolean cambiarEstado(Lote l) throws SQLException {
        boolean nuevo = ReglasLotes.nuevoEstado(l.activo());
        repo.cambiarEstado(l.id(), nuevo);
        return nuevo;
    }

    public Borrado.Lote borrarLote(int idLote) throws SQLException {
        return repo.borrarLote(idLote);
    }

    /** Lo que se muestra del lote (plantas, superficie, densidad). */
    public ReglasLotes.ResumenLote resumen(Lote l, CultivoLote cultivo, List<Melga> melgas) throws SQLException {
        if (cultivo != null && !cultivo.seSubdivideEnMelgas()) {
            MelgaImplicita m = repo.melgaImplicita(l.id());
            if (m != null) {
                return ReglasLotes.resumen(m);
            }
        }
        boolean sinPlantas = melgas.stream().mapToInt(Melga::noPlantas).sum() == 0;
        int densProg = sinPlantas && l.idCultivo() != ReglasLotes.ID_CULTIVO_PINA ? repo.densidadPrograma(l.id()) : 0;
        return ReglasLotes.resumen(melgas, l.idCultivo(), l.superficie(), densProg);
    }

    // =========================================================================== melgas

    /** Alta o cambio de la melga. @return el id */
    public int guardarMelga(CapturaMelga c) throws SQLException {
        ReglasLotes.ValidacionMelga v = ReglasLotes.validarMelga(c.identificacion(), c.noPlantas(), c.superficie(),
                c.tipoPlanta(), c.variedad(), c.siembra() != null, c.requiereTipoPlanta());
        if (v != ReglasLotes.ValidacionMelga.OK) {
            throw new ErrorNegocio(v.mensaje());
        }
        Lote lote = repo.lote(c.idLote());
        if (lote == null) {
            throw new ErrorNegocio("El Lote ya no existe; vuelva a cargar la lista.");
        }
        List<Melga> melgas = repo.melgas(c.idLote());
        double usada = melgas.stream().mapToDouble(Melga::superficie).sum();
        double anterior = melgas.stream().filter(m -> m.id() == c.id() && c.id() != 0)
                .mapToDouble(Melga::superficie).sum();
        if (!ReglasLotes.cabe(usada, anterior, c.superficie(), lote.superficie())) {
            throw new ErrorNegocio("No se puede rebasar la Superficie total del Lote");
        }
        Integer origenLote = null;
        String origenExterno = null;
        if (c.origenOtro()) {
            if (ReglasLotes.vacio(c.origenExterno())) {
                throw new ErrorNegocio("Capture el origen en el campo \"Otro\" o elija \"(sin especificar)\".");
            }
            origenExterno = c.origenExterno().trim();
        } else {
            origenLote = c.origenIdLote();
        }
        ReglasLotes.ObjetivoMelga obj = ReglasLotes.objetivoMelga(c.usaInduccion(), c.objetivoFecha(), ddtif());
        Melga m = new Melga(c.id(), c.identificacion(), c.idLote(), c.idTipoPlanta(),
                c.tipoPlanta(), c.idVariedad(), c.variedad(), c.superficie(), c.noPlantas(), c.siembra(),
                c.cosechada(), c.distribuible(), obj.cosecha(), obj.induccion(), origenLote, origenExterno, null);
        if (c.id() == 0) {
            return repo.insertarMelga(m);
        }
        repo.actualizarMelga(m);
        return c.id();
    }

    public Borrado.Melga borrarMelga(int idMelga) throws SQLException {
        return repo.borrarMelga(idMelga);
    }
}
