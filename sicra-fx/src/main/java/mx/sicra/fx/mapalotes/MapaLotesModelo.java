package mx.sicra.fx.mapalotes;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import mx.sicra.core.cultivos.ColorCultivo;
import mx.sicra.core.mapalotes.LoteEnMapa;

/**
 * Estado del Mapa de lotes: los lotes, los filtros (cultivo, predio) y lo que se manda al mapa. Sin vista ni
 * base de datos: se prueba con JUnit.
 */
public class MapaLotesModelo {

    public static final FiltroMapa TODOS_CULTIVOS = new FiltroMapa(0, "Todos los cultivos");
    public static final FiltroMapa TODOS_PREDIOS = new FiltroMapa(0, "Todos los predios");

    /** Una entrada de la leyenda: cultivo, su color y cuántos lotes ubicados (con los filtros) tiene. */
    public record Leyenda(String cultivo, String color, long lotes) {
    }

    private final ObservableList<LoteEnMapa> todos = FXCollections.observableArrayList();
    private final ObjectProperty<FiltroMapa> cultivo = new SimpleObjectProperty<>(this, "cultivo", TODOS_CULTIVOS);
    private final ObjectProperty<FiltroMapa> predio = new SimpleObjectProperty<>(this, "predio", TODOS_PREDIOS);
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    public boolean pasaFiltros(LoteEnMapa l) {
        FiltroMapa c = cultivo.get(), p = predio.get();
        return (c == null || c.id() == 0 || c.id() == l.idCultivo())
                && (p == null || p.id() == 0 || p.id() == l.idPredio());
    }

    /** Ubicados que pasan los filtros: los pines. */
    public List<LoteEnMapa> ubicadosVisibles() {
        return todos.stream().filter(l -> l.ubicado() && pasaFiltros(l)).toList();
    }

    /** Sin ubicación que pasan los filtros: el panel lateral. */
    public List<LoteEnMapa> sinUbicacionVisibles() {
        return todos.stream().filter(l -> !l.ubicado() && pasaFiltros(l)).toList();
    }

    /** Opciones del filtro de cultivo: «Todos» y los cultivos de los lotes, por nombre. */
    public List<FiltroMapa> opcionesCultivo() {
        Map<Integer, String> m = new LinkedHashMap<>();
        todos.stream().sorted(Comparator.comparing(LoteEnMapa::cultivo)).forEach(l -> m.putIfAbsent(l.idCultivo(), l.cultivo()));
        List<FiltroMapa> l = new ArrayList<>();
        l.add(TODOS_CULTIVOS);
        m.forEach((id, n) -> l.add(new FiltroMapa(id, n)));
        return l;
    }

    /** Opciones del filtro de predio: «Todos» y los predios (del cultivo elegido), por nombre. */
    public List<FiltroMapa> opcionesPredio() {
        FiltroMapa c = cultivo.get();
        Map<Integer, String> m = new LinkedHashMap<>();
        todos.stream().filter(l -> c == null || c.id() == 0 || c.id() == l.idCultivo())
                .sorted(Comparator.comparing(LoteEnMapa::predio)).forEach(l -> m.putIfAbsent(l.idPredio(), l.predio()));
        List<FiltroMapa> l = new ArrayList<>();
        l.add(TODOS_PREDIOS);
        m.forEach((id, n) -> l.add(new FiltroMapa(id, n)));
        return l;
    }

    /** Leyenda de los pines visibles. */
    public List<Leyenda> leyenda() {
        Map<String, Long> m = new LinkedHashMap<>();
        ubicadosVisibles().stream().sorted(Comparator.comparing(LoteEnMapa::cultivo))
                .forEach(l -> m.merge(l.cultivo(), 1L, Long::sum));
        List<Leyenda> l = new ArrayList<>();
        m.forEach((c, n) -> l.add(new Leyenda(c, ColorCultivo.css(c), n)));
        return l;
    }

    /** «8 de 14 lotes en el mapa · 6 sin ubicación» (con los filtros). */
    public String resumen() {
        int ub = ubicadosVisibles().size(), sin = sinUbicacionVisibles().size(), total = ub + sin;
        if (total == 0) {
            return todos.isEmpty() ? "Sin lotes activos" : "Ningún lote con estos filtros";
        }
        return ub + " de " + total + (total == 1 ? " lote" : " lotes") + " en el mapa"
                + (sin == 0 ? "" : " · " + sin + " sin ubicación");
    }

    public LoteEnMapa buscar(int idLote) {
        return todos.stream().filter(l -> l.idLote() == idLote).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ JSON para el mapa (mapa.js)

    /** Los pines en JSON (literal de JavaScript). Ha con 2 decimales y plantas con separador de miles. */
    public static String json(List<LoteEnMapa> lotes) {
        NumberFormat ha = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        ha.setMinimumFractionDigits(2);
        ha.setMaximumFractionDigits(2);
        NumberFormat pl = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-MX"));
        StringBuilder sb = new StringBuilder("[");
        for (LoteEnMapa l : lotes) {
            if (!l.ubicado()) {
                continue;
            }
            if (sb.length() > 1) {
                sb.append(',');
            }
            sb.append("{\"id\":").append(l.idLote())
              .append(",\"lat\":").append(l.latitud())
              .append(",\"lon\":").append(l.longitud())
              .append(",\"etiqueta\":").append(texto(l.etiqueta()))
              .append(",\"predio\":").append(texto(l.predio()))
              .append(",\"nombre\":").append(texto(l.nombreCompleto()))
              .append(",\"cultivo\":").append(texto(l.cultivo()))
              .append(",\"color\":").append(texto(ColorCultivo.css(l.cultivo())))
              .append(",\"ha\":").append(texto(ha.format(l.hectareas())))
              .append(",\"plantas\":").append(texto(pl.format(l.plantas())))
              .append(",\"croquis\":").append(l.tieneCroquis())
              .append('}');
        }
        return sb.append(']').toString();
    }

    /** Cadena de JavaScript entre comillas, segura dentro de la página ({@code null} → {@code null}). */
    public static String texto(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '<' -> sb.append("\\u003c");
                case '>' -> sb.append("\\u003e");
                case '&' -> sb.append("\\u0026");
                case '\u2028' -> sb.append("\\u2028");
                case '\u2029' -> sb.append("\\u2029");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    public ObservableList<LoteEnMapa> todos() { return todos; }
    public ObjectProperty<FiltroMapa> cultivoProperty() { return cultivo; }
    public ObjectProperty<FiltroMapa> predioProperty() { return predio; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
}
