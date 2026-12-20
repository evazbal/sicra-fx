package mx.sicra.core.actividades;

/** Qué actividades ofrece el selector según la pantalla que lo abre. */
public enum AlcanceActividades {

    /** Captura de eventos: todas las activas, también las de categorías distribuibles. */
    CAPTURA(false, false, true),
    /** Gastos distribuibles y costo de mantenimiento de maquinaria: solo las de categorías distribuibles. */
    DISTRIBUIBLES(true, false, true),
    /** Reportes: también las de baja (un reporte histórico puede pedir una actividad que ya no se usa). */
    INFORMES(false, true, false);

    private final boolean soloDistribuibles;
    private final boolean incluyeBajas;
    private final boolean permiteAlta;

    AlcanceActividades(boolean soloDistribuibles, boolean incluyeBajas, boolean permiteAlta) {
        this.soloDistribuibles = soloDistribuibles;
        this.incluyeBajas = incluyeBajas;
        this.permiteAlta = permiteAlta;
    }

    public boolean soloDistribuibles() {
        return soloDistribuibles;
    }

    public boolean incluyeBajas() {
        return incluyeBajas;
    }

    /** Si el selector ofrece «Nueva…» (en reportes no tiene sentido dar de alta). */
    public boolean permiteAlta() {
        return permiteAlta;
    }

    /** Si la categoría puede aparecer (sin mirar sus actividades). */
    public boolean admite(Categoria c) {
        return (!soloDistribuibles || c.distribuible()) && (incluyeBajas || c.activo());
    }

    /** Si la actividad se ofrece; {@code c} es su categoría. */
    public boolean admite(Actividad a, Categoria c) {
        return c != null && admite(c) && (incluyeBajas || a.activo());
    }

    /** Si en la categoría se puede dar de alta desde el selector: admitida y activa. */
    public boolean admiteAlta(Categoria c) {
        return permiteAlta && admite(c) && c.activo();
    }
}
