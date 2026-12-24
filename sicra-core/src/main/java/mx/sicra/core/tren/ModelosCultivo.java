package mx.sicra.core.tren;

import java.util.HashMap;
import java.util.Map;

/** Modelos de grupo de cultivo por clave ({@code cat_grupo_cultivo.Clave}). Un grupo sin modelo propio cae a piña. */
public final class ModelosCultivo {

    /** Granos y oleaginosas: DDS puro (el modelo base). */
    public static final ModeloGrupoCultivo GRANOS = new ModeloGrupoCultivo() {
        @Override
        public String clave() {
            return "GRANOS";
        }

        @Override
        public String nombre() {
            return "Granos y oleaginosas";
        }
    };

    /** Plantaciones perennes. */
    public static final ModeloGrupoCultivo PLANTACIONES = new ModeloGrupoCultivo() {
        @Override
        public String clave() {
            return "PLANTACIONES";
        }

        @Override
        public String nombre() {
            return "Plantaciones perennes";
        }

        @Override
        public boolean esPerenne() {
            return true;
        }
    };

    public static final ModeloGrupoCultivo PINA = new GrupoPina();

    private static final Map<String, ModeloGrupoCultivo> REGISTRO = new HashMap<>();

    static {
        for (ModeloGrupoCultivo m : new ModeloGrupoCultivo[]{PINA, GRANOS, PLANTACIONES}) {
            REGISTRO.put(m.clave(), m);
        }
    }

    private ModelosCultivo() {
    }

    public static ModeloGrupoCultivo porClave(String clave) {
        ModeloGrupoCultivo m = clave == null ? null : REGISTRO.get(clave);
        return m != null ? m : PINA;
    }

    public static boolean estaImplementado(String clave) {
        return clave != null && REGISTRO.containsKey(clave);
    }
}
