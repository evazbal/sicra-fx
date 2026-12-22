package mx.sicra.core.maquinaria;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Serie de lecturas de UN equipo, ordenada por fecha, y las reglas para capturar o corregir una lectura. Es la
 * FUENTE ÚNICA de esas reglas (pantalla JavaFX, MaquinariaUI y el servicio al guardar).
 *
 * <ul>
 * <li>Fecha obligatoria y no futura.</li>
 * <li>El medidor es acumulado: {@code anterior ≤ nueva ≤ siguiente}.</li>
 * <li>Horómetro: no puede sumar más de 24 h por día entre dos lecturas (error de captura: un dígito de más, o la
 * lectura de otro equipo).</li>
 * <li>Odómetro: más de {@value #KM_POR_DIA_AVISO} km por día se acepta, pero con aviso.</li>
 * <li>Una lectura por equipo y día: si ya existe, la nueva la corrige (con aviso).</li>
 * </ul>
 */
public final class SerieLecturas {

    public static final double HORAS_POR_DIA = 24, KM_POR_DIA_AVISO = 1_000, MAXIMO = 9_999_999.99;

    private final List<Lectura> lecturas;

    public SerieLecturas(List<Lectura> lecturas) {
        List<Lectura> l = new ArrayList<>(lecturas);
        l.sort(Comparator.comparing(Lectura::fecha).thenComparingInt(Lectura::id));
        this.lecturas = Collections.unmodifiableList(l);
    }

    public static SerieLecturas vacia() {
        return new SerieLecturas(List.of());
    }

    /** De la más antigua a la más reciente. */
    public List<Lectura> lecturas() {
        return lecturas;
    }

    public Optional<Lectura> ultima() {
        return lecturas.isEmpty() ? Optional.empty() : Optional.of(lecturas.get(lecturas.size() - 1));
    }

    public Optional<Lectura> del(LocalDate fecha) {
        return lecturas.stream().filter(l -> l.fecha().equals(fecha)).findFirst();
    }

    /** Última lectura con fecha ANTERIOR a la dada. */
    public Optional<Lectura> anterior(LocalDate fecha) {
        Lectura r = null;
        for (Lectura l : lecturas) {
            if (l.fecha().isBefore(fecha)) {
                r = l;
            }
        }
        return Optional.ofNullable(r);
    }

    /** Primera lectura con fecha POSTERIOR a la dada. */
    public Optional<Lectura> siguiente(LocalDate fecha) {
        return lecturas.stream().filter(l -> l.fecha().isAfter(fecha)).findFirst();
    }

    /**
     * Uso del medidor en un periodo: la última lectura ANTES del inicio contra la última hasta el fin (ambos días
     * incluidos). {@code null} si falta alguna de las dos o no hubo avance (no se puede calcular costo por uso).
     */
    public Double usoEntre(LocalDate inicio, LocalDate fin) {
        Optional<Lectura> a = anterior(inicio);
        Optional<Lectura> b = anterior(fin.plusDays(1));
        if (a.isEmpty() || b.isEmpty() || b.get().valor() <= a.get().valor()) {
            return null;
        }
        return redondear(b.get().valor() - a.get().valor());
    }

    /** Uso del periodo que termina en {@code l} (0 en la primera lectura). */
    public double usoHasta(Lectura l) {
        return anterior(l.fecha()).map(a -> Math.max(0, l.valor() - a.valor())).orElse(0.0);
    }

    /** Redondeo de una lectura capturada (dos decimales). */
    public static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /**
     * Revisa {@code valor} como lectura del {@code fecha} (alta, o corrección de la lectura de ese día).
     *
     * @param unidad del equipo (HORAS o KM; NINGUNO no lleva lecturas)
     */
    public RevisionLectura revisar(LocalDate fecha, double valor, UnidadUso unidad, LocalDate hoy) {
        if (unidad == null || !unidad.llevaLecturas()) {
            return RevisionLectura.falla("El equipo no lleva medidor: no se le capturan lecturas.");
        }
        if (fecha == null) {
            return RevisionLectura.falla("Elija la fecha de la lectura.");
        }
        if (fecha.isAfter(hoy)) {
            return RevisionLectura.falla("La fecha de la lectura no puede ser futura.");
        }
        if (Double.isNaN(valor) || valor < 0) {
            return RevisionLectura.falla("La lectura no puede ser negativa.");
        }
        if (valor > MAXIMO) {
            return RevisionLectura.falla("La lectura no puede pasar de " + numero(MAXIMO) + ".");
        }
        valor = redondear(valor);
        String u = " " + unidad.abreviatura();
        Lectura ant = anterior(fecha).orElse(null), sig = siguiente(fecha).orElse(null);
        if (ant != null && valor < ant.valor()) {
            return RevisionLectura.falla("La lectura (" + numero(valor) + u + ") es menor que la del " + fecha(ant)
                    + " (" + numero(ant.valor()) + u + "): el medidor es acumulado y no retrocede.");
        }
        if (sig != null && valor > sig.valor()) {
            return RevisionLectura.falla("La lectura (" + numero(valor) + u + ") es mayor que la del " + fecha(sig)
                    + " (" + numero(sig.valor()) + u + "), que es posterior.");
        }
        String aviso = "";
        Double uso = null, porDia = null;
        if (ant != null) {
            uso = valor - ant.valor();
            long dias = ChronoUnit.DAYS.between(ant.fecha(), fecha);
            porDia = uso / dias;
            String ritmo = ritmo(unidad, uso, dias, "desde el " + fecha(ant));
            if (!ritmo.isEmpty()) {
                if (unidad == UnidadUso.HORAS) {
                    return RevisionLectura.falla(ritmo);
                }
                aviso = ritmo;
            }
        }
        if (sig != null) {
            long dias = ChronoUnit.DAYS.between(fecha, sig.fecha());
            String ritmo = ritmo(unidad, sig.valor() - valor, dias, "hasta el " + fecha(sig));
            if (!ritmo.isEmpty()) {
                if (unidad == UnidadUso.HORAS) {
                    return RevisionLectura.falla(ritmo);
                }
                aviso = aviso.isEmpty() ? ritmo : aviso;
            }
        }
        Lectura mismaFecha = del(fecha).orElse(null);
        if (mismaFecha != null && mismaFecha.valor() != valor) {
            String r = "Ya hay lectura el " + fecha(mismaFecha) + " (" + numero(mismaFecha.valor()) + u
                    + "): se corregirá.";
            aviso = aviso.isEmpty() ? r : r + " " + aviso;
        }
        return new RevisionLectura("", aviso, uso, porDia, mismaFecha);
    }

    /** Texto si el uso del periodo excede lo razonable; vacío si está bien. */
    private static String ritmo(UnidadUso unidad, double uso, long dias, String periodo) {
        if (dias <= 0) {
            return "";
        }
        if (unidad == UnidadUso.HORAS && uso > HORAS_POR_DIA * dias + 1e-9) {
            return numero(uso) + " h en " + dias + (dias == 1 ? " día" : " días") + " " + periodo
                    + ": el horómetro no puede sumar más de 24 h por día. Revise la lectura.";
        }
        if (unidad == UnidadUso.KM && uso > KM_POR_DIA_AVISO * dias) {
            return numero(uso) + " km en " + dias + (dias == 1 ? " día" : " días") + " " + periodo
                    + " (" + numero(uso / dias) + " km/día): revise que la lectura sea correcta.";
        }
        return "";
    }

    static String numero(double v) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        f.setMaximumFractionDigits(2);
        return f.format(v);
    }

    static String fecha(Lectura l) {
        return String.format("%02d/%02d/%d", l.fecha().getDayOfMonth(), l.fecha().getMonthValue(),
                l.fecha().getYear());
    }

    /** La misma serie sin la lectura {@code id} (para revisar su corrección o su borrado). */
    public SerieLecturas sin(int id) {
        return new SerieLecturas(lecturas.stream().filter(l -> l.id() != id).toList());
    }
}
