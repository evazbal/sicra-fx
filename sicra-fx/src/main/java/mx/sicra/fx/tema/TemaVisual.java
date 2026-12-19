package mx.sicra.fx.tema;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Tema visual del usuario, igual que en Swing ({@code tema_visual} / {@code pineapple.TemaSiCRA.Paleta}):
 * 3 colores base + si es oscuro. Del resto de tonos (texto, fondos, cabeceras, líneas, fila alterna,
 * selección sin foco) se encarga {@link TemaFX}, con las mismas fórmulas que TemaSiCRA, para que una
 * pantalla JavaFX se vea igual que las de Swing con el mismo tema.
 *
 * @param acento     botones principales, foco, selector (#RRGGBB)
 * @param seleccion  fondo de la fila seleccionada
 * @param fondoPanel fondo de las ventanas
 */
public record TemaVisual(String nombre, String acento, String seleccion, String fondoPanel, boolean oscuro) {

    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

    public TemaVisual {
        for (String c : new String[]{acento, seleccion, fondoPanel}) {
            if (c == null || !HEX.matcher(c).matches()) {
                throw new IllegalArgumentException("Color inválido en el tema " + nombre + ": " + c);
            }
        }
    }

    /** El tema por defecto de SiCRA (mismo que TemaSiCRA.POR_DEFECTO). */
    public static final TemaVisual POR_DEFECTO =
            new TemaVisual("Verde SiCRA", "#1E7A46", "#B5DAC0", "#EBEEEF", false);

    /** Oscuro de referencia (Grafito Oscuro). */
    public static final TemaVisual OSCURO =
            new TemaVisual("Grafito Oscuro", "#2ECC71", "#46785C", "#474D57", true);

    /** Algunos temas del catálogo, para las demostraciones (en SiCRA el tema llega de Pineapple). */
    public static final List<TemaVisual> EJEMPLOS = List.of(
            POR_DEFECTO,
            new TemaVisual("Azul Sereno", "#2D7DD2", "#BBD3F0", "#EAEEF2", false),
            new TemaVisual("Café Claro", "#A9744F", "#E4D5C6", "#F1EEE9", false),
            OSCURO,
            new TemaVisual("Bosque Nocturno", "#52B788", "#3A5A47", "#2B3A30", true),
            new TemaVisual("Penumbra Verde", "#9CC2A0", "#6F8369", "#576459", true));

    @Override
    public String toString() {
        return nombre;
    }
}
