package mx.sicra.core.melgas;

import java.sql.SQLException;
import java.text.Collator;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Selector de melga: qué se ofrece según la pantalla ({@link PedidoMelga}) y en qué orden. Al mover, solo melgas
 * del mismo cultivo que la de origen (multicultivo: no cruzar costos de un cultivo a otro).
 */
public class MelgasSeleccionServicio {

    private static final Collator TEXTO = Collator.getInstance(Locale.of("es", "MX"));

    /** Lotes activos primero; predio, lote, la DISTRIBUIBLE al final de su lote, melga en orden natural. */
    public static final Comparator<MelgaElegible> ORDEN = Comparator
            .comparing(MelgaElegible::loteCerrado)          // los lotes cerrados, al final
            .thenComparing(MelgaElegible::predio, TEXTO)
            .thenComparing(MelgaElegible::lote, MelgasSeleccionServicio::natural)
            .thenComparingInt(MelgaElegible::idLote)
            .thenComparing(MelgaElegible::distribuible)
            .thenComparing(MelgaElegible::identificacion, MelgasSeleccionServicio::natural)
            .thenComparingInt(MelgaElegible::id);

    private final MelgasSeleccionRepositorio repo;

    public MelgasSeleccionServicio() {
        this(new MelgasSeleccionDAO());
    }

    public MelgasSeleccionServicio(MelgasSeleccionRepositorio repo) {
        this.repo = repo;
    }

    public ConsultaMelgas consultar(PedidoMelga pedido) throws SQLException {
        List<MelgaElegible> todas = repo.listar(pedido.idLote(), pedido.incluirCerrados());
        String cultivo = "";
        if (pedido.idMelgaOrigen() > 0) {
            MelgaElegible origen = todas.stream().filter(m -> m.id() == pedido.idMelgaOrigen()).findFirst().orElse(null);
            if (origen == null) {   // su lote ya no está activo
                origen = repo.buscar(pedido.idMelgaOrigen()).orElse(null);
            }
            if (origen != null) {
                int idCultivo = origen.idCultivo();
                cultivo = origen.cultivo();
                todas = todas.stream().filter(m -> m.idCultivo() == idCultivo).toList();
            }
        }
        List<MelgaElegible> ordenadas = todas.stream().sorted(ORDEN).toList();
        Map<Integer, LoteDeMelgas> lotes = new LinkedHashMap<>();
        for (MelgaElegible m : ordenadas) {
            lotes.putIfAbsent(m.idLote(), new LoteDeMelgas(m.idLote(), m.predio(), m.lote(), m.ciclo()));
        }
        return new ConsultaMelgas(pedido, ordenadas, List.copyOf(lotes.values()), cultivo);
    }

    /** Compara textos con números por su valor: «A-2» antes que «A-10»; sin distinguir mayúsculas. */
    /** Orden natural de textos con números («2» antes que «10»); lo reusan otros catálogos. */
    public static int natural(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int fi = i, fj = j;
                while (fi < a.length() && a.charAt(fi) == '0') fi++;
                while (fj < b.length() && b.charAt(fj) == '0') fj++;
                int ei = fi, ej = fj;
                while (ei < a.length() && Character.isDigit(a.charAt(ei))) ei++;
                while (ej < b.length() && Character.isDigit(b.charAt(ej))) ej++;
                int r = Integer.compare(ei - fi, ej - fj);
                if (r == 0) {
                    r = a.substring(fi, ei).compareTo(b.substring(fj, ej));
                }
                if (r != 0) {
                    return r;
                }
                i = ei;
                j = ej;
            } else {
                int r = TEXTO.compare(String.valueOf(x), String.valueOf(y));
                if (r != 0) {
                    return r;
                }
                i++;
                j++;
            }
        }
        return Integer.compare(a.length() - i, b.length() - j);
    }
}
