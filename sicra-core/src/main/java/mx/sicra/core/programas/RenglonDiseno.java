package mx.sicra.core.programas;

import mx.sicra.core.nutricion.Composicion;
import mx.sicra.core.nutricion.Elementos;
import mx.sicra.core.nutricion.InsumoAplicado;
import mx.sicra.core.nutricion.QuimicaSolucion;

/**
 * Un insumo en el diseño de una aplicación: su dosis, su costo unitario (último precio) y lo que hace falta para
 * calcular. {@code composicion} solo la llevan los de categoría NUTRIENTE (como siempre); {@code humIngAct},
 * {@code fulIngAct} y {@code siIngAct} son los húmicos, fúlvicos y silicio declarados como ingrediente activo, en
 * fracción.
 */
public record RenglonDiseno(int idInsumo, String nombre, String categoria, String unidad, float dosis, float costo,
        Composicion composicion, int gradoProteccion, float ce1gL, float ph1Porciento, float solubilidadMax,
        float humIngAct, float fulIngAct, float siIngAct) {

    public boolean esNutriente() {
        return "NUTRIENTE".equals(categoria);
    }

    /** Fracción de cada nutriente del insumo. */
    public Elementos contenido() {
        return Elementos.fracciones(composicion, esNutriente(), humIngAct, fulIngAct, siIngAct);
    }

    /** Para los totales de la aplicación. */
    public InsumoAplicado aplicado() {
        return new InsumoAplicado(categoria, dosis, costo, contenido());
    }

    /** Para la química de la solución (la dosis como kg). */
    public QuimicaSolucion.Componente componente() {
        return new QuimicaSolucion.Componente(nombre, composicion, gradoProteccion, ce1gL, ph1Porciento,
                solubilidadMax, dosis);
    }

    public RenglonDiseno conDosis(float nueva) {
        return new RenglonDiseno(idInsumo, nombre, categoria, unidad, nueva, costo, composicion, gradoProteccion,
                ce1gL, ph1Porciento, solubilidadMax, humIngAct, fulIngAct, siIngAct);
    }

    public RenglonDiseno conCosto(float nuevo) {
        return new RenglonDiseno(idInsumo, nombre, categoria, unidad, dosis, nuevo, composicion, gradoProteccion,
                ce1gL, ph1Porciento, solubilidadMax, humIngAct, fulIngAct, siIngAct);
    }
}
