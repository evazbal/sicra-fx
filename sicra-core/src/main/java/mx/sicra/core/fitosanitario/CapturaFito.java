package mx.sicra.core.fitosanitario;

import java.util.List;

/**
 * Lo que la pantalla edita y graba junto: el agente, su ficha en el cultivo elegido y sus relaciones con otros
 * agentes.
 */
public record CapturaFito(Agente agente, Ficha ficha, List<Relacion> relaciones) {

    public CapturaFito {
        relaciones = relaciones == null ? List.of() : List.copyOf(relaciones);
    }

    /** Igual en lo capturable (para «sin cambios» y para ver si otro la cambió). */
    public boolean mismoContenido(CapturaFito o) {
        return o != null && agente.mismoContenido(o.agente) && ficha.mismoContenido(o.ficha)
                && Ficha.mismos(relaciones, o.relaciones, Relacion::mismo);
    }
}
