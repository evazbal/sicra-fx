package mx.sicra.core.cultivos;

import java.util.List;
import java.util.stream.Collectors;

/** Un cultivo del catálogo, con su grupo y en qué se usa. */
public record FichaCultivo(int id, DatosCultivo datos, GrupoCultivo grupo, boolean activo, List<UsoCultivo> usos) {

    public FichaCultivo {
        usos = List.copyOf(usos);
    }

    public String nombre() {
        return datos.nombre();
    }

    /** Registros que lo usan, en total. */
    public int totalUsos() {
        return usos.stream().mapToInt(UsoCultivo::registros).sum();
    }

    /** «3 lotes, 2 variedades y 1 protocolo nutricional»; '' si no se usa. */
    public String usadoEn() {
        List<String> t = usos.stream().map(UsoCultivo::texto).toList();
        if (t.size() <= 1) {
            return t.isEmpty() ? "" : t.get(0);
        }
        return t.subList(0, t.size() - 1).stream().collect(Collectors.joining(", ")) + " y " + t.get(t.size() - 1);
    }

    /** Como {@link Cultivo} (para combos de otros módulos). */
    public Cultivo comoCultivo() {
        return new Cultivo(id, datos.nombre(), datos.requiereTipoPlanta());
    }
}
