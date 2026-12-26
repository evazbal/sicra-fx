package mx.sicra.core.protocolos;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * «Crear desde programa»: una plantilla de protocolo a partir de un programa de nutrición real. Cada aplicación del
 * programa se vuelve un evento con su DDS (días entre la fecha de siembra del lote y la fecha de la aplicación;
 * negativos = antes de la siembra) y sus insumos con la misma dosis. Un insumo repetido en la misma aplicación se
 * suma (una plantilla no repite insumos en un evento) y se informa. La regla vive aquí ({@link #plan}); la escritura,
 * en {@link ProtocolosServicio#crearDesdePrograma}.
 */
public final class DesdePrograma {

    private DesdePrograma() {
    }

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Un programa de nutrición del que puede crearse una plantilla (la lista del diálogo). */
    public record Programa(int id, String nombre, int idCultivo, String cultivo, String ciclo, String variedad,
            int densidad, int aplicaciones, LocalDate primera, LocalDate ultima) {

        public Programa {
            nombre = nombre == null ? "" : nombre;
            cultivo = cultivo == null ? "" : cultivo;
            ciclo = ciclo == null ? "" : ciclo;
            variedad = variedad == null ? "" : variedad;
        }
    }

    /** Un insumo de una aplicación del programa. */
    public record Insumo(int idInsumo, double dosis) {
    }

    /** Una aplicación del programa con sus insumos. */
    public record Aplicacion(int id, String descripcion, LocalDate fecha, int agua, List<Insumo> insumos) {

        public Aplicacion {
            descripcion = descripcion == null ? "" : descripcion;
            insumos = insumos == null ? List.of() : List.copyOf(insumos);
        }
    }

    /** Evento ya calculado: DDS, descripción, agua e insumos (idInsumo → dosis, en el orden del programa). */
    public record Evento(int dds, String descripcion, int agua, Map<Integer, Double> insumos) {

        public Evento {
            insumos = Collections.unmodifiableMap(new LinkedHashMap<>(insumos));
        }
    }

    /**
     * El plan completo.
     *
     * @param sumados    insumos repetidos dentro de una aplicación que se sumaron en uno
     * @param preSiembra eventos con DDS negativo (aplicaciones antes de la fecha de siembra)
     */
    public record Plan(List<Evento> eventos, int insumos, int sumados, int preSiembra) {

        public Plan {
            eventos = List.copyOf(eventos);
        }
    }

    /** Lo que quedó creado. */
    public record Resultado(int idProtocolo, int eventos, int insumos, int sumados, int preSiembra) {
    }

    /**
     * Convierte las aplicaciones (en orden de fecha) en eventos de plantilla. Revisa: hay aplicaciones y fecha de
     * siembra; la siembra no es posterior a todas las aplicaciones (sería otro año: DDS todos negativos); cada DDS cae
     * entre {@value ProtocolosServicio#DDS_MIN} y {@value ProtocolosServicio#DDS_MAX}; agua y dosis no negativas ni
     * fuera de rango (dato raro del programa = se señala, no se corrige).
     */
    public static Plan plan(List<Aplicacion> aplicaciones, LocalDate siembra) {
        if (siembra == null) {
            throw new ErrorNegocio("Indique la fecha de siembra del lote del programa.");
        }
        if (aplicaciones == null || aplicaciones.isEmpty()) {
            throw new ErrorNegocio("El programa no tiene aplicaciones: no hay de qué crear la plantilla.");
        }
        LocalDate ultima = aplicaciones.stream().map(Aplicacion::fecha).max(LocalDate::compareTo).orElseThrow();
        if (siembra.isAfter(ultima)) {
            throw new ErrorNegocio("La fecha de siembra (" + DMY.format(siembra) + ") es posterior a todas las "
                    + "aplicaciones del programa (la última es del " + DMY.format(ultima) + "). Elija la fecha de "
                    + "siembra ORIGINAL del lote de ese programa.");
        }
        List<Evento> eventos = new ArrayList<>();
        int insumos = 0, sumados = 0, pre = 0;
        for (Aplicacion a : aplicaciones) {
            String quien = "La aplicación " + a.id() + " (" + DMY.format(a.fecha()) + ")";
            long dds = ChronoUnit.DAYS.between(siembra, a.fecha());
            if (dds < ProtocolosServicio.DDS_MIN || dds > ProtocolosServicio.DDS_MAX) {
                throw new ErrorNegocio(quien + " queda en DDS " + String.format(Locale.US, "%,d", dds)
                        + "; los DDS van de " + ProtocolosServicio.DDS_MIN + " a "
                        + String.format(Locale.US, "%,d", ProtocolosServicio.DDS_MAX) + ". Revise la fecha de siembra "
                        + "o la fecha de esa aplicación en el programa.");
            }
            if (a.agua() < 0) {
                throw new ErrorNegocio(quien + " tiene agua negativa (" + a.agua() + " L/ha); corríjala en el "
                        + "programa.");
            }
            Map<Integer, Double> ins = new LinkedHashMap<>();
            for (Insumo i : a.insumos()) {
                if (Double.isNaN(i.dosis()) || i.dosis() < 0) {
                    throw new ErrorNegocio(quien + " tiene una dosis negativa del insumo " + i.idInsumo()
                            + "; corríjala en el programa.");
                }
                if (ins.containsKey(i.idInsumo())) {
                    sumados++;
                }
                ins.merge(i.idInsumo(), i.dosis(), Double::sum);
            }
            for (var e : ins.entrySet()) {
                if (e.getValue() > ProtocolosServicio.MAX_DOSIS) {
                    throw new ErrorNegocio(quien + " tiene una dosis del insumo " + e.getKey() + " mayor que "
                            + String.format(Locale.US, "%,.0f", ProtocolosServicio.MAX_DOSIS) + "; revísela en el "
                            + "programa.");
                }
            }
            String desc = a.descripcion().trim();
            if (desc.isEmpty()) {
                desc = "Aplicación del " + DMY.format(a.fecha());
            }
            if (desc.length() > ProtocolosServicio.MAX_DESC_EVENTO) {
                desc = desc.substring(0, ProtocolosServicio.MAX_DESC_EVENTO);
            }
            if (dds < 0) {
                pre++;
            }
            insumos += ins.size();
            eventos.add(new Evento((int) dds, desc, a.agua(), ins));
        }
        return new Plan(eventos, insumos, sumados, pre);
    }

    /** Descripción de la plantilla creada: de qué programa y con qué siembra. */
    static String descripcion(Programa p, LocalDate siembra) {
        String d = "Creada desde el programa «" + p.nombre().trim() + "» (folio " + p.id() + "), siembra "
                + DMY.format(siembra) + ".";
        return d.length() > ProtocolosServicio.MAX_DESCRIPCION ? d.substring(0, ProtocolosServicio.MAX_DESCRIPCION)
                : d;
    }
}
