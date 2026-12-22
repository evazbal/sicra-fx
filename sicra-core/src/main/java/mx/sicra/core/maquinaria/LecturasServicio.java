package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Captura y corrección de lecturas de horómetro/odómetro (PLAN «Diseño de Maquinaria», F2). Las reglas están en
 * {@link SerieLecturas}; aquí se vuelven a revisar contra la base JUSTO antes de guardar (otro usuario pudo capturar
 * mientras tanto). Las pantallas (JavaFX y MaquinariaUI) llaman SOLO a esta clase para escribir lecturas.
 */
public class LecturasServicio {

    /** Equipo medible con su serie (para la pestaña de captura). */
    public record EquipoMedible(Equipo equipo, SerieLecturas serie) {
    }

    /** Lo que se capturó para un equipo en la fecha elegida. */
    public record Captura(int idMaquinaria, double valor) {
    }

    /** Una lectura ya guardada; {@code nueva} = alta (si no, corrigió la de ese día). */
    public record Guardada(Lectura lectura, boolean nueva) {
    }

    private final MaquinariaRepositorio equipos;
    private final LecturasRepositorio lecturas;

    public LecturasServicio() {
        this(new MaquinariaDAO(), new LecturasDAO());
    }

    public LecturasServicio(MaquinariaRepositorio equipos, LecturasRepositorio lecturas) {
        this.equipos = equipos;
        this.lecturas = lecturas;
    }

    /** Equipos de la empresa que llevan medidor y no están de baja, en orden natural, con su serie. */
    public List<EquipoMedible> medibles(int idEmpresa) throws SQLException {
        Map<Integer, List<Lectura>> porEquipo = lecturas.lecturasDeEmpresa(idEmpresa);
        List<EquipoMedible> l = new ArrayList<>();
        for (Equipo e : equipos.equipos(idEmpresa).stream().sorted(MaquinariaServicio.ORDEN).toList()) {
            if (e.datos().unidad().llevaLecturas() && !e.deBaja()) {
                l.add(new EquipoMedible(e, new SerieLecturas(porEquipo.getOrDefault(e.id(), List.of()))));
            }
        }
        return l;
    }

    public SerieLecturas serie(int idMaquinaria) throws SQLException {
        return new SerieLecturas(lecturas.lecturas(idMaquinaria));
    }

    /**
     * Guarda las lecturas de {@code fecha}: todas o ninguna. Si alguna no pasa las reglas, no guarda nada y el
     * mensaje dice cuáles («T-02: …»).
     *
     * @return las lecturas guardadas
     */
    public List<Guardada> guardar(LocalDate fecha, List<Captura> capturas, LocalDate hoy) throws SQLException {
        if (capturas.isEmpty()) {
            throw new ErrorNegocio("No capturó ninguna lectura.");
        }
        Map<Integer, Double> porEquipo = new LinkedHashMap<>();
        Map<Integer, Boolean> nuevas = new LinkedHashMap<>();
        List<String> errores = new ArrayList<>();
        for (Captura c : capturas) {
            Equipo e = equipos.equipo(c.idMaquinaria()).orElse(null);
            if (e == null) {
                errores.add("Equipo " + c.idMaquinaria() + ": ya no existe.");
                continue;
            }
            String problema = problemaDeEquipo(e);
            RevisionLectura r = problema.isEmpty()
                    ? serie(e.id()).revisar(fecha, c.valor(), e.datos().unidad(), hoy)
                    : RevisionLectura.falla(problema);
            if (!r.valida()) {
                errores.add(e.noEconomico() + ": " + r.error());
            } else {
                porEquipo.put(e.id(), SerieLecturas.redondear(c.valor()));
                nuevas.put(e.id(), r.reemplaza() == null);
            }
        }
        if (!errores.isEmpty()) {
            throw new ErrorNegocio("No se guardó ninguna lectura. Revise:\n• " + String.join("\n• ", errores));
        }
        lecturas.guardar(fecha, porEquipo);
        List<Guardada> g = new ArrayList<>();
        for (int id : porEquipo.keySet()) {
            serie(id).del(fecha).ifPresent(l -> g.add(new Guardada(l, nuevas.get(id))));
        }
        return g;
    }

    /** Registra UNA lectura (p. ej. la lectura base al configurar un plan por uso), con las mismas reglas. */
    public Guardada registrar(int idMaquinaria, LocalDate fecha, double valor, LocalDate hoy) throws SQLException {
        return guardar(fecha, List.of(new Captura(idMaquinaria, valor)), hoy).get(0);
    }

    /** Corrige el valor de una lectura del historial. */
    public Lectura corregir(int idLectura, double valor, LocalDate hoy) throws SQLException {
        Lectura l = lecturas.lectura(idLectura).orElseThrow(() -> new ErrorNegocio("La lectura ya no existe."));
        Equipo e = equipos.equipo(l.idMaquinaria()).orElseThrow(() -> new ErrorNegocio("El equipo ya no existe."));
        String problema = problemaDeEquipo(e);
        if (!problema.isEmpty()) {
            throw new ErrorNegocio(problema);
        }
        RevisionLectura r = serie(e.id()).sin(idLectura).revisar(l.fecha(), valor, e.datos().unidad(), hoy);
        if (!r.valida()) {
            throw new ErrorNegocio(r.error());
        }
        double v = SerieLecturas.redondear(valor);
        if (v != l.valor()) {
            lecturas.corregir(idLectura, v);
        }
        return new Lectura(l.id(), l.idMaquinaria(), l.fecha(), v);
    }

    /** Borra una lectura (error de captura). Quitarla nunca rompe el orden de la serie. */
    public Lectura eliminar(int idLectura) throws SQLException {
        Lectura l = lecturas.lectura(idLectura).orElseThrow(() -> new ErrorNegocio("La lectura ya no existe."));
        lecturas.borrar(idLectura);
        return l;
    }

    private static String problemaDeEquipo(Equipo e) {
        if (!e.datos().unidad().llevaLecturas()) {
            return "El equipo " + e.etiqueta() + " no lleva medidor.";
        }
        if (e.deBaja()) {
            return "El equipo " + e.etiqueta() + " está dado de baja: reactívelo para capturarle lecturas.";
        }
        return "";
    }
}
