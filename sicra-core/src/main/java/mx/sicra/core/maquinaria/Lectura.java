package mx.sicra.core.maquinaria;

import java.time.LocalDate;

/** Una lectura acumulada del horómetro u odómetro de un equipo ({@code maquinaria_lectura}). */
public record Lectura(int id, int idMaquinaria, LocalDate fecha, double valor) {
}
