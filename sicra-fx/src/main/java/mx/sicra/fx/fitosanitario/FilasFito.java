package mx.sicra.fx.fitosanitario;

import javafx.beans.Observable;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import mx.sicra.core.fitosanitario.Control;
import mx.sicra.core.fitosanitario.Predisposicion;
import mx.sicra.core.fitosanitario.Relacion;
import mx.sicra.core.fitosanitario.Umbral;

/** Renglones editables de las tablas de la ficha (cada uno se traduce al registro del núcleo). */
final class FilasFito {

    private FilasFito() {
    }

    /** Opción de un combo: id + texto. */
    record Opcion(int id, String nombre) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    static final Opcion GENERAL = new Opcion(0, mx.sicra.core.fitosanitario.ReglasFito.ETAPA_GENERAL);
    static final Opcion SIN_AGENTE = new Opcion(0, "");

    static Integer entero(Number n) {
        return n == null ? null : n.intValue();
    }

    static final class UmbralFila {
        final ObjectProperty<Opcion> etapa = new SimpleObjectProperty<>(GENERAL);
        final StringProperty operador = new SimpleStringProperty("");
        final ObjectProperty<Number> valor = new SimpleObjectProperty<>();
        final StringProperty texto = new SimpleStringProperty("");
        final StringProperty notas = new SimpleStringProperty("");

        static UmbralFila de(Umbral u, java.util.List<Opcion> etapas) {
            UmbralFila f = new UmbralFila();
            if (u.idEtapa() != null) {
                f.etapa.set(etapas.stream().filter(o -> o.id() == u.idEtapa()).findFirst()
                        .orElse(new Opcion(u.idEtapa(), u.etapa().isEmpty() ? "Etapa " + u.idEtapa() : u.etapa())));
            }
            f.operador.set(u.operador());
            f.valor.set(u.valor());
            f.texto.set(u.texto());
            f.notas.set(u.notas());
            return f;
        }

        Umbral registro() {
            Opcion e = etapa.get();
            return new Umbral(e == null || e.id() <= 0 ? null : e.id(), e == null ? "" : e.nombre(), operador.get(),
                    valor.get() == null ? null : valor.get().doubleValue(), texto.get(), notas.get());
        }

        Observable[] propiedades() {
            return new Observable[]{etapa, operador, valor, texto, notas};
        }
    }

    static final class ControlFila {
        final StringProperty ingrediente = new SimpleStringProperty("");
        final StringProperty sistema = new SimpleStringProperty("");
        final StringProperty codigo = new SimpleStringProperty("");
        final StringProperty dosis = new SimpleStringProperty("");
        final StringProperty momento = new SimpleStringProperty("");
        final ObjectProperty<Number> phi = new SimpleObjectProperty<>();
        final ObjectProperty<Number> reentrada = new SimpleObjectProperty<>();
        final StringProperty notas = new SimpleStringProperty("");
        /** La etapa no se edita aquí (no hay columna); se conserva. */
        Integer idEtapa;

        static ControlFila de(Control c) {
            ControlFila f = new ControlFila();
            f.ingrediente.set(c.ingrediente());
            f.sistema.set(c.sistema());
            f.codigo.set(c.codigo());
            f.dosis.set(c.dosis());
            f.momento.set(c.momento());
            f.phi.set(c.phiDias());
            f.reentrada.set(c.reentradaHoras());
            f.notas.set(c.notas());
            f.idEtapa = c.idEtapa();
            return f;
        }

        Control registro() {
            return new Control(ingrediente.get(), sistema.get(), codigo.get(), dosis.get(), momento.get(), idEtapa,
                    entero(phi.get()), entero(reentrada.get()), notas.get());
        }

        Observable[] propiedades() {
            return new Observable[]{ingrediente, sistema, codigo, dosis, momento, phi, reentrada, notas};
        }
    }

    static final class PredisposicionFila {
        final StringProperty factor = new SimpleStringProperty("");
        final StringProperty nivel = new SimpleStringProperty(mx.sicra.core.fitosanitario.ReglasFito.NIVEL_POR_OMISION);
        final StringProperty notas = new SimpleStringProperty("");

        static PredisposicionFila de(Predisposicion p) {
            PredisposicionFila f = new PredisposicionFila();
            f.factor.set(p.factor());
            f.nivel.set(p.nivel());
            f.notas.set(p.notas());
            return f;
        }

        Predisposicion registro() {
            return new Predisposicion(factor.get(), nivel.get(), notas.get());
        }

        Observable[] propiedades() {
            return new Observable[]{factor, nivel, notas};
        }
    }

    static final class RelacionFila {
        final ObjectProperty<Opcion> agente = new SimpleObjectProperty<>(SIN_AGENTE);
        final StringProperty tipo = new SimpleStringProperty(
                mx.sicra.core.fitosanitario.ReglasFito.TIPO_RELACION_POR_OMISION);
        final StringProperty notas = new SimpleStringProperty("");

        static RelacionFila de(Relacion r) {
            RelacionFila f = new RelacionFila();
            f.agente.set(new Opcion(r.idAgenteRel(), r.agenteRel()));
            f.tipo.set(r.tipo());
            f.notas.set(r.notas());
            return f;
        }

        Relacion registro() {
            Opcion a = agente.get();
            return new Relacion(a == null ? 0 : a.id(), a == null ? "" : a.nombre(), tipo.get(), notas.get());
        }

        Observable[] propiedades() {
            return new Observable[]{agente, tipo, notas};
        }
    }
}
