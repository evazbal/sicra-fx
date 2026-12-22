package mx.sicra.core.maquinaria;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Semáforo de un plan preventivo: FUENTE ÚNICA (Dashboard, ficha del equipo RP-127, reporte de vencimientos RP-126,
 * MaquinariaUI y la pantalla JavaFX). Antes vivía en {@code Procesos.Maquinaria.CalculadoraMaquinaria}.
 *
 * <p>Si el plan vence por uso y por calendario, manda <b>lo que ocurra primero</b> (el estado más crítico). La
 * referencia es el último mantenimiento de ese servicio; si no hay, la fecha/lectura base del plan.</p>
 */
public final class MotorMantenimiento {

    private MotorMantenimiento() {
    }

    /**
     * @param fechaReferencia   último mantenimiento del servicio, o la fecha base del plan
     * @param lecturaReferencia lectura en ese mantenimiento, o la lectura base del plan
     * @param lecturaActual     última lectura del equipo
     */
    public static EstadoPlan evaluar(CriterioMtto c, LocalDate fechaReferencia, Double lecturaReferencia,
            Double lecturaActual, UnidadUso unidad, LocalDate hoy) {
        Semaforo peor = Semaforo.SIN_DATOS;
        StringBuilder detalle = new StringBuilder();
        Integer dias = null;
        Double restante = null, proximaLectura = null;
        LocalDate proxima = null;

        if (c.porCalendario() && c.intervaloMeses() > 0 && fechaReferencia != null) {
            proxima = fechaReferencia.plusMonths(c.intervaloMeses());
            dias = (int) ChronoUnit.DAYS.between(hoy, proxima);
            Semaforo s;
            if (dias < 0) {
                s = Semaforo.ROJO;
                detalle.append("Vencido hace ").append(dias(-dias));
            } else if (dias == 0) {
                s = Semaforo.ROJO;
                detalle.append("Vence hoy");
            } else if (c.margenDias() != null && dias <= c.margenDias()) {
                s = Semaforo.AMARILLO;
                detalle.append("Vence en ").append(dias(dias));
            } else {
                s = Semaforo.VERDE;
                detalle.append("Faltan ").append(dias(dias));
            }
            peor = Semaforo.peor(peor, s);
        }

        if (c.porUso() && c.intervaloUso() > 0 && lecturaReferencia != null && lecturaActual != null) {
            String u = unidad == null || unidad.abreviatura().isEmpty() ? "" : " " + unidad.abreviatura();
            proximaLectura = lecturaReferencia + c.intervaloUso();
            restante = c.intervaloUso() - Math.max(0, lecturaActual - lecturaReferencia);
            Semaforo s;
            if (detalle.length() > 0) {
                detalle.append(" · ");
            }
            if (restante <= 0) {
                s = Semaforo.ROJO;
                detalle.append("Vencido por uso: ").append(SerieLecturas.numero(-restante)).append(u).append(" de más");
            } else if (c.margenUso() != null && restante <= c.margenUso()) {
                s = Semaforo.AMARILLO;
                detalle.append("Faltan ").append(SerieLecturas.numero(restante)).append(u);
            } else {
                s = Semaforo.VERDE;
                detalle.append("Faltan ").append(SerieLecturas.numero(restante)).append(u);
            }
            peor = Semaforo.peor(peor, s);
        }

        if (peor == Semaforo.SIN_DATOS) {
            detalle.setLength(0);
            detalle.append(c.porUso() && lecturaActual == null
                    ? "Sin lecturas del equipo: capture una en Lecturas"
                    : "Sin referencia: falta la fecha o la lectura base del plan");
        }
        return new EstadoPlan(peor, detalle.toString(), dias, restante, proxima, proximaLectura);
    }

    private static String dias(int n) {
        return n + (n == 1 ? " día" : " días");
    }
}
