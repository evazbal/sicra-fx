package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.maquinaria.Lectura;
import mx.sicra.core.maquinaria.LecturasServicio.EquipoMedible;
import mx.sicra.core.maquinaria.RevisionLectura;

/** Un equipo en la captura de lecturas: su lectura nueva (vacía = no se leyó) y la revisión con las reglas. */
public class FilaCaptura {

    private final EquipoMedible medible;
    private final ObjectProperty<Number> nueva = new SimpleObjectProperty<>(this, "nueva");
    private final ReadOnlyObjectWrapper<RevisionLectura> revision = new ReadOnlyObjectWrapper<>(this, "revision");
    private final ReadOnlyObjectWrapper<Lectura> anterior = new ReadOnlyObjectWrapper<>(this, "anterior");
    private final ReadOnlyObjectWrapper<Lectura> mismoDia = new ReadOnlyObjectWrapper<>(this, "mismoDia");

    FilaCaptura(EquipoMedible medible) {
        this.medible = medible;
    }

    /** Vuelve a revisar con la fecha elegida (al cambiar la fecha o la lectura). */
    void revisar(LocalDate fecha, LocalDate hoy) {
        var serie = medible.serie();
        anterior.set(fecha == null ? null : serie.anterior(fecha).orElse(null));
        mismoDia.set(fecha == null ? null : serie.del(fecha).orElse(null));
        Number n = nueva.get();
        revision.set(n == null ? null : serie.revisar(fecha, n.doubleValue(), medible.equipo().datos().unidad(), hoy));
    }

    public EquipoMedible medible() { return medible; }
    public ObjectProperty<Number> nuevaProperty() { return nueva; }
    /** {@code null} si no se capturó lectura. */
    public ReadOnlyObjectProperty<RevisionLectura> revisionProperty() { return revision.getReadOnlyProperty(); }
    /** Última lectura ANTES de la fecha elegida. */
    public ReadOnlyObjectProperty<Lectura> anteriorProperty() { return anterior.getReadOnlyProperty(); }
    /** La que ya existe en la fecha elegida (se corregiría). */
    public ReadOnlyObjectProperty<Lectura> mismoDiaProperty() { return mismoDia.getReadOnlyProperty(); }

    boolean capturada() { return nueva.get() != null; }

    boolean conError() { return revision.get() != null && !revision.get().valida(); }
}
