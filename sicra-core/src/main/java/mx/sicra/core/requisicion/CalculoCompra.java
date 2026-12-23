package mx.sicra.core.requisicion;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import mx.sicra.core.insumos.catalogo.CalculadoraMezcla;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * COMPRA de una requisición a partir de las aplicaciones y sus unidades. Fuente única: la pantalla, los reportes
 * (ReqisicionInsumos / ReqisicionInsumosResumen) y la versión Swing ({@code Procesos.RequisicionCompra} delega aquí).
 * <ul>
 *   <li><b>Requerido</b> = Σ dosis × unidades de cada aplicación.</li>
 *   <li><b>Compra</b> = max(requerido − existencia del almacén, 0); ignorando el inventario, compra = requerido.</li>
 *   <li><b>Mezclas</b> (receta en cat_mezcla_componente): no se compran; lo que falta de la mezcla se desglosa en
 *       sus componentes por masa ({@link CalculadoraMezcla#masaKg}), se suma a lo que otras aplicaciones piden de
 *       esos componentes y se compran éstos. Si la receta no se puede pasar a masa, la mezcla se compra como un
 *       insumo normal y se anota el motivo.</li>
 * </ul>
 */
public final class CalculoCompra {

    /** Renglón que se compra. */
    public static final int INSUMO = 0;
    /** Mezcla: se prepara, no se compra. */
    public static final int MEZCLA = 1;
    /** Componente de la mezcla de arriba: cantidad para prepararla (detalle; no suma a la compra). */
    public static final int COMPONENTE = 2;

    private final CalculoCompraRepositorio repo;

    public CalculoCompra() {
        this(new CalculoCompraDAO());
    }

    public CalculoCompra(CalculoCompraRepositorio repo) {
        this.repo = repo;
    }

    public ResultadoCompra calcular(List<PedidoCompra> pedidos, int idAlmacen, boolean ignorarInventario)
            throws SQLException {
        Map<Integer, Double> unidades = new LinkedHashMap<>();
        for (PedidoCompra p : pedidos) {
            unidades.merge(p.idAplicacion(), p.unidades(), Double::sum);
        }
        if (unidades.isEmpty()) {
            return ResultadoCompra.VACIO;
        }
        Map<Integer, Double> directo = repo.requerido(unidades);
        if (directo.isEmpty()) {
            return ResultadoCompra.VACIO;
        }
        Map<Integer, InsumoCompra> info = new HashMap<>(repo.insumos(directo.keySet(), idAlmacen));

        Map<Integer, Double> paraMezclas = new HashMap<>();
        Map<Integer, List<double[]>> detalleMezcla = new LinkedHashMap<>();
        Map<Integer, String> sinDesglose = new HashMap<>();
        Map<Integer, Double> faltaMezcla = new HashMap<>();
        for (int idM : directo.keySet()) {
            InsumoCompra m = info.get(idM);
            if (m == null || !m.mezcla()) {
                continue;
            }
            double falta = Math.max(directo.get(idM) - (ignorarInventario ? 0 : m.existencia()), 0);
            try {
                List<double[]> comps = desglosar(idM, m, falta, info, idAlmacen);
                if (comps.isEmpty()) {
                    throw new ErrorNegocio("la mezcla no tiene receta capturada");
                }
                faltaMezcla.put(idM, falta);
                detalleMezcla.put(idM, comps);
                for (double[] c : comps) {
                    paraMezclas.merge((int) c[0], c[1], Double::sum);
                }
            } catch (ErrorNegocio ex) {
                sinDesglose.put(idM, ex.getMessage());
            }
        }

        Set<Integer> aComprar = new LinkedHashSet<>();
        for (int id : directo.keySet()) {
            if (!detalleMezcla.containsKey(id)) {
                aComprar.add(id);
            }
        }
        aComprar.addAll(paraMezclas.keySet());

        double total = 0;
        List<List<RenglonCompra>> bloques = new ArrayList<>();
        for (int id : aComprar) {
            InsumoCompra in = info.get(id);
            if (in == null) {
                continue;
            }
            double dir = directo.getOrDefault(id, 0.0);
            double pm = paraMezclas.getOrDefault(id, 0.0);
            double requerido = dir + pm;
            double compra = Math.max(requerido - (ignorarInventario ? 0 : in.existencia()), 0);
            double precio = in.precio() == null ? 0 : in.precio();
            double importe = compra * precio;
            String nota = null;
            if (pm > 0) {
                nota = "incl. " + fmt(pm) + " p/ mezcla";
            }
            if (sinDesglose.containsKey(id)) {
                nota = "mezcla sin desglosar: " + sinDesglose.get(id);
            }
            total += importe;
            bloques.add(new ArrayList<>(List.of(new RenglonCompra(INSUMO, id, in.nombre(), in.fabricante(), requerido,
                    ignorarInventario ? null : in.existencia(), compra, precio, importe, nota))));
        }
        for (Map.Entry<Integer, List<double[]>> e : detalleMezcla.entrySet()) {
            InsumoCompra m = info.get(e.getKey());
            double falta = faltaMezcla.get(e.getKey());
            List<RenglonCompra> bloque = new ArrayList<>();
            bloque.add(new RenglonCompra(MEZCLA, m.id(), m.nombre(), m.fabricante(), directo.get(e.getKey()),
                    ignorarInventario ? null : m.existencia(), null, null, null,
                    falta > 0 ? "MEZCLA: preparar " + fmt(falta) + " con sus componentes"
                            : "MEZCLA: cubierta con la existencia"));
            for (double[] c : e.getValue()) {
                InsumoCompra ci = info.get((int) c[0]);
                bloque.add(new RenglonCompra(COMPONENTE, ci.id(), ci.nombre(), ci.fabricante(), c[1], null, null,
                        null, null, "para la mezcla"));
            }
            bloques.add(bloque);
        }
        bloques.sort(Comparator.comparing(b -> b.get(0).insumo() == null ? ""
                : b.get(0).insumo().toUpperCase(Locale.ROOT)));
        List<RenglonCompra> renglones = new ArrayList<>();
        bloques.forEach(renglones::addAll);
        return new ResultadoCompra(renglones, total);
    }

    /** Cantidad de cada componente (en SU unidad) para preparar {@code falta} de la mezcla. */
    private List<double[]> desglosar(int idMezcla, InsumoCompra mezcla, double falta, Map<Integer, InsumoCompra> info,
            int idAlmacen) throws SQLException {
        List<ComponenteReceta> receta = repo.receta(idMezcla);
        if (receta.isEmpty()) {
            return List.of();
        }
        Set<Integer> faltan = new HashSet<>();
        for (ComponenteReceta r : receta) {
            if (!info.containsKey(r.idInsumo())) {
                faltan.add(r.idInsumo());
            }
        }
        if (!faltan.isEmpty()) {
            info.putAll(repo.insumos(faltan, idAlmacen));
        }
        double[] masa = new double[receta.size()];
        double masaTotal = 0;
        for (int i = 0; i < receta.size(); i++) {
            ComponenteReceta r = receta.get(i);
            InsumoCompra c = info.get(r.idInsumo());
            masa[i] = CalculadoraMezcla.masaKg(r.cantidad(), r.unidad(), c.densidad(), r.nombre());
            masaTotal += masa[i];
        }
        if (masaTotal <= 0) {
            throw new ErrorNegocio("la receta suma 0 kg");
        }
        double faltaKg = CalculadoraMezcla.masaKg(falta, mezcla.unidad(), mezcla.densidad(), mezcla.nombre());
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < receta.size(); i++) {
            InsumoCompra c = info.get(receta.get(i).idInsumo());
            out.add(new double[]{c.id(), deKg(faltaKg * masa[i] / masaTotal, c)});
        }
        return out;
    }

    /** kg → unidad propia del insumo (KG/G/TON/L/ML). */
    static double deKg(double kg, InsumoCompra c) {
        String u = c.unidad() == null ? "" : c.unidad().trim().toUpperCase(Locale.ROOT);
        return switch (u) {
            case "KG" -> kg;
            case "G" -> kg * 1000.0;
            case "TON" -> kg / 1000.0;
            case "L", "ML" -> {
                if (c.densidad() <= 0) {
                    throw new ErrorNegocio("el componente \"" + c.nombre() + "\" es líquido y no tiene densidad "
                            + "capturada");
                }
                double litros = kg / c.densidad();
                yield "ML".equals(u) ? litros * 1000.0 : litros;
            }
            default -> throw new ErrorNegocio("el componente \"" + c.nombre() + "\" se maneja en "
                    + (u.isEmpty() ? "unidad sin especificar" : u) + " y no se puede convertir desde kg");
        };
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%,.2f", v);
    }
}
