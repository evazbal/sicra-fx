package mx.sicra.core.lotes;

import java.time.LocalDate;

/**
 * La melga que espeja al lote en los cultivos que no se subdividen (granos): se captura en la ficha del lote y no se
 * lista entre las melgas.
 *
 * @param idVariedad 0 = sin variedad (granos capturados antes de pedirla)
 */
public record MelgaImplicita(int idMelga, double superficie, int noPlantas, LocalDate fechaSiembra, int idVariedad,
        String variedad) {

    public double densidad() {
        return ReglasLotes.densidad(noPlantas, superficie);
    }
}
