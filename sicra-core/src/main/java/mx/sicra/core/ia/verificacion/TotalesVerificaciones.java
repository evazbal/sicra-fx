package mx.sicra.core.ia.verificacion;

import java.util.List;

/** Lo sumado de las filas listadas, con la MISMA redacción en la pantalla y en el reporte. */
public final class TotalesVerificaciones {
    public int filas;
    public int sinVerificar;
    public int preguntas;
    public int respuestas;
    public int marcas;
    /** -1 = ninguna verificación reportó costo. */
    public double costoUsd = -1;

    public static TotalesVerificaciones de(List<VerificacionGuardada> registros) {
        TotalesVerificaciones t = new TotalesVerificaciones();
        double suma = 0;
        boolean hayCosto = false;
        if (registros != null) {
            for (VerificacionGuardada r : registros) {
                t.filas++;
                if (RedaccionVerificacion.sinVerificar(r.anotacion)) {
                    t.sinVerificar++;
                }
                t.preguntas += r.preguntas;
                t.respuestas += r.respuestas;
                t.marcas += r.marcas;
                if (r.costoUsd >= 0) {
                    suma += r.costoUsd;
                    hayCosto = true;
                }
            }
        }
        if (hayCosto) {
            t.costoUsd = suma;
        }
        return t;
    }

    /** Una línea con todo lo sumado. */
    public String resumen() {
        return filas + (filas == 1 ? " verificación" : " verificaciones")
                + " · " + respuestas + " de " + preguntas + " preguntas contestadas"
                + " · " + RedaccionVerificacion.observaciones(marcas)
                + (sinVerificar > 0 ? " · " + sinVerificar + " sin verificar" : "")
                + " · costo " + RedaccionVerificacion.costoLegible(costoUsd);
    }
}
