package mx.sicra.core.insumos.catalogo;

import java.util.List;

/** Listas fijas del catálogo de insumos (mismos textos y órdenes que guarda la base). */
public final class CatalogoInsumos {

    private CatalogoInsumos() {
    }

    public static final String NUTRIENTE = "NUTRIENTE";
    public static final String ENMIENDA = "ENMIENDA";

    /** Columna {@code Categoria} (texto). */
    public static final List<String> CATEGORIAS = List.of("ACEITES Y REFACCIONES", "ADHERENTE",
            "BIOESTIMULANTE VEGETAL", "COMBUSTIBLES", "ENRAIZADOR", "FUNGICIDA", "HERBICIDA", "INSECTICIDA",
            "MANO DE OBRA", "MAQUILAS", "MATERIAL DE FERRETERIA", "MATERIAL VEGETAL", "MEJORADOR DE SUELOS",
            "NEMATICIDA", NUTRIENTE, "PROTECCION DEL FRUTO", "PROTECCION DEL SUELO", "MATERIAL PARA RIEGO",
            "RODENTICIDA", "SERVICIOS", ENMIENDA, "BACTERICIDA");

    /** Columna {@code OrdenMezcla}: se guarda el ÍNDICE; el 0 es «sin elegir». */
    public static final List<String> FORMULACIONES = List.of("(sin elegir)", "CORRECTORES DE AGUA",
            "BOLSAS HIDROSOLUBLES", "GRANULOS DISPERSABLES (WG)", "POLVOS HUMECTABLE (WP)",
            "SUSPENSIONES CONCENTRADAS (SC)", "EMULSIONES ACUOSAS (EW)", "LIQUIDOS/SOLIDOS SOLUBLES (SL)",
            "FERTILIZANTES CALCICOS/NUTRICION REACTIVA", "CONCENTRADOS EMULSIONABLES (CE)",
            "INSUMOS A BASE DE ACEITES", "ADHERENTE, ANTIEVAPORANTE, ANTIDERIVA", "NO APLICA");

    /** Columna {@code FamiliaQuimica} (texto; "" = sin especificar). */
    public static final List<String> FAMILIAS = List.of("", "Nitratos", "Sulfatos", "Fosfatos", "Acidos", "Bases",
            "Quelatos", "Otros", "Calcita (CaCO3)", "Dolomita (CaMg(CO3)2)", "Yeso (CaSO4)");

    /** Columna {@code grado_proteccion}: se guarda el ÍNDICE. */
    public static final List<String> GRADOS_PROTECCION = List.of("Sales Crudas", "Complejos Orgánicos",
            "Quelatos Fuertes");

    /** Columna {@code estado_fisico}: SOLIDO (kg) / LIQUIDO (litros); NULL = sin capturar. */
    public static final List<String> ESTADOS_FISICOS = List.of("SOLIDO", "LIQUIDO");

    /** NUTRIENTE y ENMIENDA llevan composición (en la enmienda es opcional). */
    public static boolean llevaComposicion(String categoria) {
        return NUTRIENTE.equals(categoria) || ENMIENDA.equals(categoria);
    }

    /** Texto de la formulación por su índice ( si es 0 o no existe). */
    public static String formulacion(int indice) {
        return indice > 0 && indice < FORMULACIONES.size() ? FORMULACIONES.get(indice) : "";
    }
}
