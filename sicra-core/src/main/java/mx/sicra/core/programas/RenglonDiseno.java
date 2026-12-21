package mx.sicra.core.programas;

import mx.sicra.core.nutricion.Composicion;
import mx.sicra.core.nutricion.Elementos;
import mx.sicra.core.nutricion.InsumoAplicado;
import mx.sicra.core.nutricion.QuimicaSolucion;

/**
 * Un insumo en el diseño de una aplicación: su dosis, su costo unitario (último precio) y lo que hace falta para
 * calcular. {@code composicion} la lleva cualquier categoría (aporta todo lo declarado); en la química de la
 * solución y el SAT solo entran los NUTRIENTE. {@code humIngAct},
 * {@code fulIngAct} y {@code siIngAct} son los húmicos, fúlvicos y silicio declarados como ingrediente activo, en
 * fracción.
 */
public record RenglonDiseno(int idInsumo, String nombre, String categoria, String unidad, float dosis, float costo,
        Composicion composicion, int gradoProteccion, float ce1gL, float ph1Porciento, float solubilidadMax,
        double humIngAct, double fulIngAct, double siIngAct) {

    public boolean esNutriente() {
        return "NUTRIENTE".equals(categoria);
    }

    /** Fracción de cada nutriente del insumo. */
    public Elementos contenido() {
        return Elementos.fracciones(composicion, humIngAct, fulIngAct, siIngAct);
    }

    /** Para los totales de la aplicación. */
    /** Lo que aporta el renglón: contenido × dosis, en kg (6 decimales), como la vista y los reportes. */
    public Elementos aporte() {
        return contenido().por(dosis);
    }

    /** Costo del renglón: precio × dosis a 6 decimales (la columna Costo de la vista). */
    public double costoTotal() {
        return mx.sicra.core.nutricion.CalculadoraAplicacion.redondear6((double) costo * dosis);
    }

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
