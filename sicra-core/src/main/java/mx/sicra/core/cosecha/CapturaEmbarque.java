package mx.sicra.core.cosecha;

import java.util.List;

/** Un embarque con todos sus bloques, como se captura y se guarda junto. */
public record CapturaEmbarque(Embarque embarque, List<Bloque> bloques) {

    public CapturaEmbarque {
        bloques = bloques == null ? List.of() : List.copyOf(bloques);
    }

    public double piezas() {
        return bloques.stream().mapToDouble(Bloque::piezas).sum();
    }

    public double importe() {
        return embarque.importe();
    }

    public double pesoPromedio() {
        return CalculoCosecha.pesoPromedio(embarque.pesoNeto(), piezas());
    }

    /** Kg que corresponden al bloque {@code i} (reparto por piezas, la regla única). */
    public double kgDeBloque(int i) {
        return CalculoCosecha.kgDeBloque(embarque.pesoNeto(), bloques.get(i).piezas(), piezas());
    }

    public boolean cabeceraIgual(CapturaEmbarque o) {
        return o != null && embarque.mismoContenido(o.embarque);
    }

    public boolean bloquesIguales(CapturaEmbarque o) {
        if (o == null || bloques.size() != o.bloques.size()) {
            return false;
        }
        for (int i = 0; i < bloques.size(); i++) {
            if (!bloques.get(i).mismoContenido(o.bloques.get(i))) {
                return false;
            }
        }
        return true;
    }

    public boolean mismoContenido(CapturaEmbarque o) {
        return cabeceraIgual(o) && bloquesIguales(o);
    }
}
