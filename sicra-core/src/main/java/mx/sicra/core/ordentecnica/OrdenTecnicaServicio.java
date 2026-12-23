package mx.sicra.core.ordentecnica;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.time.LocalDate;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.MelgasSeleccionDAO;
import mx.sicra.core.melgas.MelgasSeleccionRepositorio;
import mx.sicra.core.melgas.MelgasSeleccionServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/** Órdenes técnicas: historial del lote y alta con sus reglas. */
public class OrdenTecnicaServicio {

    /** Largo de los textos en la tabla (varchar 256). */
    public static final int MAX_TEXTO = 256;

    private final OrdenTecnicaRepositorio repo;
    private final MelgasSeleccionRepositorio melgas;

    public OrdenTecnicaServicio() {
        this(new OrdenTecnicaDAO(), new MelgasSeleccionDAO());
    }

    public OrdenTecnicaServicio(OrdenTecnicaRepositorio repo, MelgasSeleccionRepositorio melgas) {
        this.repo = repo;
        this.melgas = melgas;
    }

    public List<OrdenTecnica> ordenes(int idLote) throws SQLException {
        return repo.ordenes(idLote);
    }

    /** Todas las órdenes de la empresa, la más reciente primero (Informes → Orden técnica). */
    public List<OrdenDeEmpresa> ordenesDeLaEmpresa(int idEmpresa) throws SQLException {
        return repo.ordenesDeLaEmpresa(idEmpresa);
    }

    /**
     * Borra una orden técnica de la empresa. Nada la referencia (la salida de almacén guarda el folio como texto), así
     * que solo se exige que sea de la empresa activa.
     */
    public void eliminar(int folio, int idEmpresa) throws SQLException {
        if (folio <= 0) {
            throw new ErrorNegocio("Elija la orden técnica a eliminar.");
        }
        if (!repo.eliminar(folio, idEmpresa)) {
            throw new ErrorNegocio("La orden técnica " + folio + " ya no existe o no es de esta empresa.");
        }
    }

    /**
     * Melgas a las que se puede dirigir la orden: las reales del lote en orden natural (la DISTRIBUIBLE no es un lugar
     * en campo; la implícita solo si el lote no se subdivide).
     */
    public List<MelgaElegible> melgas(int idLote) throws SQLException {
        List<MelgaElegible> todas = melgas.listar(idLote, true).stream().filter(m -> !m.distribuible()).toList();
        boolean hayReales = todas.stream().anyMatch(m -> !m.implicita());
        return todas.stream().filter(m -> !hayReales || !m.implicita()).sorted(MelgasSeleccionServicio.ORDEN)
                .toList();
    }

    /** Texto de las melgas como lo imprime la orden: «A-01, A-02, …». */
    public static String textoMelgas(List<MelgaElegible> elegidas) {
        return String.join(", ", elegidas.stream().map(MelgaElegible::nombre).toList());
    }

    /**
     * Da de alta la orden: fecha, aplicación del programa del lote, tanques &gt; 0, al menos una melga del lote; las
     * plantas son las de esas melgas. Observaciones en MAYÚSCULAS. Devuelve la orden con su folio.
     */
    public OrdenTecnica crear(int idLote, LocalDate fecha, int idAplicacion, double tanques, String observaciones,
            List<Integer> idMelgas) throws SQLException {
        if (fecha == null) {
            throw new ErrorNegocio("Capture la fecha de la aplicación.");
        }
        if (idAplicacion <= 0) {
            throw new ErrorNegocio("Elija la aplicación del programa.");
        }
        if (!(tanques > 0)) {
            throw new ErrorNegocio("Indique el número de tanques que se van a aplicar.");
        }
        if (idMelgas.isEmpty()) {
            throw new ErrorNegocio("Marque las melgas donde se hará la aplicación.");
        }
        String obs = observaciones == null ? "" : observaciones.strip().toUpperCase(Locale.ROOT);
        if (obs.length() > MAX_TEXTO) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_TEXTO + " caracteres.");
        }
        if (!repo.aplicacionDelLote(idAplicacion, idLote)) {
            throw new ErrorNegocio("La aplicación no es del programa de nutrición del lote.");
        }
        Set<Integer> pedidas = new HashSet<>(idMelgas);
        List<MelgaElegible> elegidas = melgas(idLote).stream().filter(m -> pedidas.contains(m.id())).toList();
        if (elegidas.size() != pedidas.size()) {
            throw new ErrorNegocio("Una de las melgas ya no está activa en el lote: vuelva a abrir la pantalla.");
        }
        String texto = textoMelgas(elegidas);
        if (texto.length() > MAX_TEXTO) {
            throw new ErrorNegocio("Son demasiadas melgas para una orden (" + elegidas.size() + "): divídala en dos.");
        }
        int plantas = elegidas.stream().mapToInt(MelgaElegible::plantas).sum();
        OrdenTecnica o = new OrdenTecnica(0, idLote, idAplicacion, "", fecha, tanques, obs, texto, plantas);
        int folio = repo.crear(o);
        return repo.orden(folio).orElse(new OrdenTecnica(folio, idLote, idAplicacion, "", fecha, tanques, obs, texto,
                plantas));
    }
}
