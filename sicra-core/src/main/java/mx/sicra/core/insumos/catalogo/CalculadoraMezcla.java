package mx.sicra.core.insumos.catalogo;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Deriva un insumo COMPUESTO (mezcla física) de sus componentes. Misma regla que {@code
 * Procesos.CalculadoraMezclaInsumo} de Pineapple (las pruebas la comparan con las mezclas guardadas):
 *
 * <ul>
 *   <li>Base = MASA (kg): sólidos kg/g/t directo; líquidos L/mL por la densidad (kg/L); PZA no se puede.</li>
 *   <li>Composición: promedio ponderado por masa de cada campo, tal como se guarda (óxido/elemento); las formas
 *       de N (% del N) se ponderan por la masa de N.</li>
 *   <li>Ingredientes activos: unión; cada concentración a ppm masa (% ×10 000; g/L ×1000 ÷ densidad) ponderada
 *       por masa; la unidad derivada es ppm (4 decimales).</li>
 *   <li>Costo $/kg = Σ(cantidad × precio unitario) ÷ masa total.</li>
 * </ul>
 * Sin anidamiento: un componente no es mezcla.
 */
public final class CalculadoraMezcla {

    private CalculadoraMezcla() {
    }

    /** Un componente con lo necesario para derivar. {@code precioUnitario} en la misma unidad de la cantidad. */
    public record Componente(int idInsumo, String nombre, double cantidad, String unidadClave, double densidad,
            Nutrientes nutrientes, List<ContenidoIA> ingredientes, double precioUnitario) {

        public Componente {
            nutrientes = nutrientes == null ? Nutrientes.VACIOS : nutrientes;
            ingredientes = ingredientes == null ? List.of() : ingredientes;
        }
    }

    /** Cantidad de la receta a kg según su unidad. */
    public static double masaKg(double cantidad, String unidadClave, double densidad, String nombre) {
        String u = unidadClave == null ? "" : unidadClave.trim().toUpperCase(Locale.ROOT);
        return switch (u) {
            case "KG" -> cantidad;
            case "G" -> cantidad / 1000.0;
            case "TON" -> cantidad * 1000.0;
            case "L", "ML" -> {
                if (densidad <= 0) {
                    throw new ErrorNegocio("El componente líquido «" + nombre + "» no tiene densidad: hace falta "
                            + "para convertir " + u + " a kg. Captúrela en ese insumo.");
                }
                yield ("ML".equals(u) ? cantidad / 1000.0 : cantidad) * densidad;
            }
            case "", "PZA" -> throw new ErrorNegocio("El componente «" + nombre + "» usa una unidad ("
                    + (u.isEmpty() ? "sin especificar" : u) + ") que no se puede convertir a kg. Use kg, g o t, "
                    + "o un líquido (L/mL) con densidad.");
            default -> throw new ErrorNegocio("Unidad desconocida (" + unidadClave + ") en el componente «"
                    + nombre + "».");
        };
    }

    /** Concentración de un ingrediente activo a ppm en masa (mg por kg de producto). */
    static double aPpmMasa(double conc, UnidadIA unidad, double densidad, String nombreIA) {
        return switch (unidad == null ? UnidadIA.PPM : unidad) {
            case PPM -> conc;
            case PORCENTAJE -> conc * 10_000.0;
            case G_L -> {
                if (densidad <= 0) {
                    throw new ErrorNegocio("El ingrediente activo «" + nombreIA + "» está en g/L pero su componente "
                            + "no tiene densidad: hace falta para pasarlo a ppm.");
                }
                yield conc * 1000.0 / densidad;
            }
        };
    }

    public static ResultadoMezcla derivar(List<Componente> componentes) {
        if (componentes == null || componentes.isEmpty()) {
            throw new ErrorNegocio("La mezcla no tiene componentes.");
        }
        int n = componentes.size();
        double[] masa = new double[n];
        double masaTotal = 0;
        double costo = 0;
        for (int i = 0; i < n; i++) {
            Componente c = componentes.get(i);
            masa[i] = masaKg(c.cantidad(), c.unidadClave(), c.densidad(), c.nombre());
            masaTotal += masa[i];
            costo += c.cantidad() * c.precioUnitario();
        }
        if (masaTotal <= 0) {
            throw new ErrorNegocio("La masa total de la mezcla es 0: revise las cantidades de los componentes.");
        }

        // 22 campos: 0-15 composición, 16-18 formas de N, 19-21 Cl/Na/HCO3. Ponderado por masa salvo las formas de N.
        double[] r = new double[22];
        for (int i = 0; i < n; i++) {
            double[] v = componentes.get(i).nutrientes().valores();
            for (int f = 0; f < 22; f++) {
                if (f < 16 || f > 18) {
                    r[f] += masa[i] * v[f];
                }
            }
        }
        for (int f = 0; f < 22; f++) {
            if (f < 16 || f > 18) {
                r[f] = (float) (r[f] / masaTotal);   // la base guarda FLOAT (igual que Pineapple)
            }
        }
        double masaN = 0, mNo3 = 0, mNh4 = 0, mUrea = 0;
        for (int i = 0; i < n; i++) {
            Nutrientes c = componentes.get(i).nutrientes();
            double mn = masa[i] * c.n();
            masaN += mn;
            mNo3 += mn * c.nNo3() / 100.0;
            mNh4 += mn * c.nNh4() / 100.0;
            mUrea += mn * c.nUreico() / 100.0;
        }
        if (masaN > 0) {
            r[16] = (float) (mNo3 / masaN * 100.0);
            r[17] = (float) (mNh4 / masaN * 100.0);
            r[18] = (float) (mUrea / masaN * 100.0);
        }

        Map<Integer, double[]> acum = new LinkedHashMap<>();
        Map<Integer, String> nombres = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            Componente c = componentes.get(i);
            for (ContenidoIA ia : c.ingredientes()) {
                double conc = ia.concentracion().doubleValue();
                if (conc <= 0) {
                    continue;
                }
                double ppm = aPpmMasa(conc, ia.unidad(), c.densidad(), ia.nombre());
                acum.computeIfAbsent(ia.idIngrediente(), k -> new double[1])[0] += masa[i] * ppm;
                nombres.putIfAbsent(ia.idIngrediente(), ia.nombre());
            }
        }
        List<ContenidoIA> ia = new ArrayList<>();
        for (var e : acum.entrySet()) {
            double ppm = e.getValue()[0] / masaTotal;
            if (ppm > 0) {
                ia.add(new ContenidoIA(e.getKey(), nombres.get(e.getKey()),
                        new BigDecimal(ppm, MathContext.DECIMAL64).setScale(4, RoundingMode.HALF_UP), UnidadIA.PPM));
            }
        }
        return new ResultadoMezcla(Nutrientes.de(r), List.copyOf(ia), costo / masaTotal, masaTotal);
    }
}
