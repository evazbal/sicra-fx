package mx.sicra.core.cosecha;

import mx.sicra.core.servicio.ErrorNegocio;

/** Reglas de captura de un embarque y sus bloques (las mismas para la pantalla Swing y la JavaFX). */
public final class ReglasCosecha {

    /** Largos máximos (columnas de {@code embarques}). */
    public static final int MAX_COMPRADOR = 150;
    public static final int MAX_CHOFER = 150;
    public static final int MAX_PLACAS = 15;
    public static final int MAX_OBSERVACION = 150;

    private ReglasCosecha() {
    }

    /** Lanza {@link ErrorNegocio} con el primer dato que falta o no es válido. */
    public static void validar(CapturaEmbarque c) {
        Embarque e = c.embarque();
        if (e.fecha() == null) {
            throw new ErrorNegocio("Seleccione la fecha del embarque.");
        }
        if (!(e.pesoNeto() > 0)) {
            throw new ErrorNegocio("Indique el peso neto (kg) del embarque.");
        }
        if (!(e.precio() > 0)) {
            throw new ErrorNegocio("Indique el precio de venta por kg.");
        }
        if (e.destino() == null) {
            throw new ErrorNegocio("Seleccione el destino de la fruta.");
        }
        if (e.transporte() == null) {
            throw new ErrorNegocio("Seleccione el tipo de transporte.");
        }
        if (e.comprador().isEmpty()) {
            throw new ErrorNegocio("Indique el comprador.");
        }
        largo("El comprador", e.comprador(), MAX_COMPRADOR);
        largo("El nombre del chofer", e.chofer(), MAX_CHOFER);
        largo("Las placas", e.placas(), MAX_PLACAS);
        largo("La observación", e.observacion(), MAX_OBSERVACION);
        if (c.bloques().isEmpty()) {
            throw new ErrorNegocio("Agregue al menos un bloque de cosecha (melga, tamaño y estibas) al embarque.");
        }
        for (int i = 0; i < c.bloques().size(); i++) {
            validar(i + 1, c.bloques().get(i));
        }
    }

    private static void validar(int n, Bloque b) {
        String quien = "Bloque " + n + (b.melga().isEmpty() ? "" : " (melga " + b.melga() + ")") + ": ";
        if (b.idMelga() <= 0) {
            throw new ErrorNegocio(quien + "seleccione predio, lote y melga.");
        }
        if (b.tamano().isEmpty()) {
            throw new ErrorNegocio(quien + "seleccione el tamaño de la fruta.");
        }
        if (!(b.estibas() > 0)) {
            throw new ErrorNegocio(quien + "indique el número de estibas.");
        }
        if (!(b.altoEstiba() > 0)) {
            throw new ErrorNegocio(quien + "indique el alto de la estiba (tendidos).");
        }
        if (b.piezasPorTendido() <= 0) {
            throw new ErrorNegocio(quien + "indique las piezas por tendido.");
        }
    }

    private static void largo(String que, String texto, int max) {
        if (texto.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres.");
        }
    }
}
