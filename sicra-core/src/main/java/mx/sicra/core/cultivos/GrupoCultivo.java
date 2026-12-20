package mx.sicra.core.cultivos;

import java.util.ArrayList;
import java.util.List;

/**
 * Grupo de cultivo (cat_grupo_cultivo): define el manejo que comparten sus cultivos. Se elige al crear el
 * cultivo y ya no cambia.
 */
public record GrupoCultivo(int id, String clave, String nombre, boolean induccionFloral, boolean perenne,
        boolean melgas, boolean activo) {

    /** «Inducción floral (DDS/DDI) · Ciclo anual · Se divide en melgas». */
    public String propiedades() {
        List<String> p = new ArrayList<>();
        p.add(induccionFloral ? "Inducción floral (DDS/DDI)" : "Sin inducción floral");
        p.add(perenne ? "Perenne" : "Ciclo que termina al cosechar");
        p.add(melgas ? "Se divide en melgas" : "El lote es la unidad (sin melgas)");
        return String.join(" · ", p);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
