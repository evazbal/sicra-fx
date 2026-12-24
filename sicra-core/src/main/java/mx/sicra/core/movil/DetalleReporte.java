package mx.sicra.core.movil;

import java.util.List;
import java.util.function.BiPredicate;

/** Un reporte con lo que se revisa y edita en la oficina antes de validarlo. */
public record DetalleReporte(ReporteCampo reporte, List<MelgaReportada> melgas, List<PersonaReportada> personas,
        List<InsumoReportado> insumos, List<AplicacionReportada> aplicaciones) {

    public DetalleReporte {
        melgas = List.copyOf(melgas);
        personas = List.copyOf(personas);
        insumos = List.copyOf(insumos);
        aplicaciones = List.copyOf(aplicaciones);
    }

    /** Lo mismo con otros renglones (el encabezado no se edita). */
    public DetalleReporte con(List<MelgaReportada> m, List<PersonaReportada> p, List<InsumoReportado> i,
            List<AplicacionReportada> a) {
        return new DetalleReporte(reporte, m, p, i, a);
    }

    /** Mismos renglones editables (y mismo estado del reporte). */
    public boolean mismoContenido(DetalleReporte o) {
        return o != null && reporte.id() == o.reporte.id() && reporte.estado() == o.reporte.estado()
                && iguales(melgas, o.melgas, MelgaReportada::mismoContenido)
                && iguales(personas, o.personas, PersonaReportada::mismoContenido)
                && iguales(insumos, o.insumos, InsumoReportado::mismoContenido)
                && iguales(aplicaciones, o.aplicaciones, AplicacionReportada::mismoContenido);
    }

    private static <T> boolean iguales(List<T> a, List<T> b, BiPredicate<T, T> igual) {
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
}
