package mx.sicra.core.fitosanitario;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Ficha de un agente en UN cultivo (molde de 11 secciones; los rótulos cambian según el {@link TipoAgente}), con sus
 * umbrales, controles químicos y predisposiciones. Fila de {@code fito_ficha} + hijos. {@code id} 0 = el agente aún no
 * tiene ficha en ese cultivo.
 */
public record Ficha(int id, int idAgente, int idCultivo, String cultivo, String estatusZona, String potencialDano,
        String potencialDanoNota, String unidadMonitoreo, String estado, String origen, String autorFicha,
        String danoSintomas, String condicionesFavorables, String monitoreoMetodo, String manejoCultural,
        String manejoBiologico, String manejoEtologicoFisico, String manejoGenetico, String manejoResistencia,
        String relacionNutricional, String referencias, String notasLocales, int version, LocalDate fechaRevision,
        Catalogo catalogo, List<Umbral> umbrales, List<Control> controles, List<Predisposicion> predisposiciones) {

    public static final String BORRADOR = "BORRADOR";
    public static final String MANUAL = "MANUAL";

    public Ficha {
        cultivo = Textos.limpio(cultivo);
        estatusZona = Textos.limpio(estatusZona);
        potencialDano = Textos.limpio(potencialDano);
        potencialDanoNota = Textos.limpio(potencialDanoNota);
        unidadMonitoreo = Textos.limpio(unidadMonitoreo);
        estado = Textos.limpio(estado).isEmpty() ? BORRADOR : estado.strip();
        origen = Textos.limpio(origen).isEmpty() ? MANUAL : origen.strip();
        autorFicha = Textos.limpio(autorFicha);
        danoSintomas = Textos.limpio(danoSintomas);
        condicionesFavorables = Textos.limpio(condicionesFavorables);
        monitoreoMetodo = Textos.limpio(monitoreoMetodo);
        manejoCultural = Textos.limpio(manejoCultural);
        manejoBiologico = Textos.limpio(manejoBiologico);
        manejoEtologicoFisico = Textos.limpio(manejoEtologicoFisico);
        manejoGenetico = Textos.limpio(manejoGenetico);
        manejoResistencia = Textos.limpio(manejoResistencia);
        relacionNutricional = Textos.limpio(relacionNutricional);
        referencias = Textos.limpio(referencias);
        notasLocales = Textos.limpio(notasLocales);
        version = Math.max(1, version);
        catalogo = catalogo == null ? Catalogo.NUEVO : catalogo;
        umbrales = umbrales == null ? List.of() : List.copyOf(umbrales);
        controles = controles == null ? List.of() : List.copyOf(controles);
        predisposiciones = predisposiciones == null ? List.of() : List.copyOf(predisposiciones);
    }

    /** La ficha vacía de un agente en un cultivo (aún no capturada). */
    public static Ficha vacia(int idAgente, int idCultivo, String cultivo) {
        return new Ficha(0, idAgente, idCultivo, cultivo, "", "", "", "", BORRADOR, MANUAL, "", "", "", "", "", "",
                "", "", "", "", "", "", 1, null, Catalogo.NUEVO, List.of(), List.of(), List.of());
    }

    public boolean esNueva() {
        return id <= 0;
    }

    /** ¿Tiene algo capturado? (una ficha nueva sin nada no se graba). */
    public boolean tieneContenido() {
        return !mismoContenido(vacia(idAgente, idCultivo, cultivo));
    }

    /** Igual en lo capturable (no en id, agente, versión, revisión ni catálogo). */
    public boolean mismoContenido(Ficha o) {
        if (o == null) {
            return false;
        }
        return idCultivo == o.idCultivo && estatusZona.equals(o.estatusZona) && potencialDano.equals(o.potencialDano)
                && potencialDanoNota.equals(o.potencialDanoNota) && unidadMonitoreo.equals(o.unidadMonitoreo)
                && estado.equals(o.estado) && origen.equals(o.origen) && autorFicha.equals(o.autorFicha)
                && danoSintomas.equals(o.danoSintomas) && condicionesFavorables.equals(o.condicionesFavorables)
                && monitoreoMetodo.equals(o.monitoreoMetodo) && manejoCultural.equals(o.manejoCultural)
                && manejoBiologico.equals(o.manejoBiologico) && manejoEtologicoFisico.equals(o.manejoEtologicoFisico)
                && manejoGenetico.equals(o.manejoGenetico) && manejoResistencia.equals(o.manejoResistencia)
                && relacionNutricional.equals(o.relacionNutricional) && referencias.equals(o.referencias)
                && notasLocales.equals(o.notasLocales) && mismos(umbrales, o.umbrales, Umbral::mismo)
                && controles.equals(o.controles) && predisposiciones.equals(o.predisposiciones);
    }

    static <T> boolean mismos(List<T> a, List<T> b, java.util.function.BiPredicate<T, T> igual) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!igual.test(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    public Ficha conId(int nuevo, int agente) {
        return new Ficha(nuevo, agente, idCultivo, cultivo, estatusZona, potencialDano, potencialDanoNota,
                unidadMonitoreo, estado, origen, autorFicha, danoSintomas, condicionesFavorables, monitoreoMetodo,
                manejoCultural, manejoBiologico, manejoEtologicoFisico, manejoGenetico, manejoResistencia,
                relacionNutricional, referencias, notasLocales, version, fechaRevision, catalogo, umbrales, controles,
                predisposiciones);
    }

    /** Conserva versión, revisión y catálogo de {@code base} (lo capturado no los toca). */
    public Ficha conMetadatosDe(Ficha base) {
        if (base == null) {
            return this;
        }
        return new Ficha(id, idAgente, idCultivo, cultivo, estatusZona, potencialDano, potencialDanoNota,
                unidadMonitoreo, estado, origen, autorFicha, danoSintomas, condicionesFavorables, monitoreoMetodo,
                manejoCultural, manejoBiologico, manejoEtologicoFisico, manejoGenetico, manejoResistencia,
                relacionNutricional, referencias, notasLocales, base.version, base.fechaRevision, base.catalogo,
                umbrales, controles, predisposiciones);
    }

    public Ficha conHijos(List<Umbral> u, List<Control> c, List<Predisposicion> p) {
        return new Ficha(id, idAgente, idCultivo, cultivo, estatusZona, potencialDano, potencialDanoNota,
                unidadMonitoreo, estado, origen, autorFicha, danoSintomas, condicionesFavorables, monitoreoMetodo,
                manejoCultural, manejoBiologico, manejoEtologicoFisico, manejoGenetico, manejoResistencia,
                relacionNutricional, referencias, notasLocales, version, fechaRevision, catalogo, u, c, p);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Ficha f && id == f.id && idAgente == f.idAgente && version == f.version
                && Objects.equals(fechaRevision, f.fechaRevision) && catalogo.equals(f.catalogo) && mismoContenido(f);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, idAgente, idCultivo, estatusZona, danoSintomas, version);
    }
}
