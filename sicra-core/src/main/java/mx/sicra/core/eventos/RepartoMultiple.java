package mx.sicra.core.eventos;

import java.util.ArrayList;
import java.util.List;

/**
 * Reparto de una Aplicación Múltiple entre las melgas: UN solo criterio, por plantas. La fracción de cada melga es
 * {@code plantas × porcentaje / Σ}; con ella se reparten las unidades de la aplicación del programa, las de cada
 * persona y la cantidad de cada insumo agregado a mano (este se guarda con su cantidad TOTAL y la fracción como
 * {@code UnidadesAplicadas}, de modo que consumo = cantidad × fracción y la suma entre melgas = lo capturado).
 */
public final class RepartoMultiple {

    private RepartoMultiple() {
    }

    /** Plantas que cuentan de la melga: plantas × porcentaje / 100. */
    public static double plantasEquivalentes(int plantas, int porcentaje) {
        return plantas * (porcentaje / 100.0);
    }

    /** Fracción de cada melga (suman 1); {@code plantasEquivalentes} en el mismo orden que los destinos. */
    public static List<Double> fracciones(List<Double> plantasEquivalentes) {
        double total = plantasEquivalentes.stream().mapToDouble(Double::doubleValue).sum();
        if (!(total > 0)) {
            throw new IllegalArgumentException("Sin plantas que repartir");
        }
        List<Double> f = new ArrayList<>();
        for (double p : plantasEquivalentes) {
            f.add(p / total);
        }
        return f;
    }

    /**
     * La captura de cada melga a partir de la captura TOTAL (personas con sus unidades totales, insumos a mano con
     * su cantidad total y fracción 1, aplicaciones con sus unidades totales).
     */
    public static List<CapturaActividad> repartir(CapturaActividad total, List<Double> fracciones) {
        List<CapturaActividad> l = new ArrayList<>();
        for (double f : fracciones) {
            l.add(new CapturaActividad(
                    // en la AM la mano de obra SIEMPRE va «por tarea» (es una proporción de la boleta)
                    total.personas().stream().map(p -> p.conUnidades(p.unidades() * f, true)).toList(),
                    total.insumos().stream().map(i -> i.conFraccion(i.fraccion() * f)).toList(),
                    total.aplicaciones().stream().map(a -> a.conUnidades(a.unidades() * f)).toList()));
        }
        return l;
    }
}
