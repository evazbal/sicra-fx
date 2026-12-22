package mx.sicra.core.maquinaria;

/**
 * Cuándo vence un servicio: cada {@code intervaloUso} horas/km, cada {@code intervaloMeses} meses, o lo que ocurra
 * primero; los márgenes adelantan el aviso (amarillo). Lo comparten los planes de un equipo y los renglones de un
 * perfil. Cualquier valor puede ser {@code null} (sin ese criterio / sin margen).
 */
public record CriterioMtto(Double intervaloUso, Integer intervaloMeses, Double margenUso, Integer margenDias) {

    public boolean porUso() {
        return intervaloUso != null;
    }

    public boolean porCalendario() {
        return intervaloMeses != null;
    }

    /** Sin el criterio por uso (equipos sin medidor). */
    public CriterioMtto soloCalendario() {
        return new CriterioMtto(null, intervaloMeses, null, margenDias);
    }

    /** «Cada 250 h o 6 meses» (con la unidad del equipo; vacía en un perfil: «250 h/km»). */
    public String texto(UnidadUso unidad) {
        String u = unidad == null ? "h/km" : unidad.abreviatura();
        String uso = porUso() ? SerieLecturas.numero(intervaloUso) + " " + u : "";
        String cal = porCalendario() ? intervaloMeses + (intervaloMeses == 1 ? " mes" : " meses") : "";
        return "Cada " + (uso.isEmpty() ? cal : cal.isEmpty() ? uso : uso + " o " + cal);
    }
}
