package mx.sicra.core.personal;

import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/** Reglas del selector de personal: qué se puede elegir y qué se devuelve. */
public class PersonalServicio {

    private final PersonalRepositorio repo;

    public PersonalServicio() {
        this(new PersonalDAO());
    }

    public PersonalServicio(PersonalRepositorio repo) {
        this.repo = repo;
    }

    public List<Empleado> activos() throws SQLException {
        return repo.activos();
    }

    public List<GrupoTrabajo> gruposConPersonal() throws SQLException {
        return repo.gruposConPersonal();
    }

    public List<Salario> salarios() throws SQLException {
        return repo.salarios();
    }

    /** El salario recordado si sigue existiendo (por insumo: su precio pudo cambiar). */
    public static Optional<Salario> propuesto(List<Salario> salarios, int idInsumoRecordado) {
        return salarios.stream().filter(s -> s.idInsumo() == idInsumoRecordado).findFirst();
    }

    /**
     * Arma la selección validada: al menos una persona (que se pueda marcar) y un salario. Las que ya estaban
     * con ese MISMO salario van a {@code descartados}; si eran todas, es un error.
     */
    public static SeleccionPersonal seleccion(Collection<Empleado> marcados, Salario salario, YaAgregados ya) {
        List<Empleado> validos = marcados.stream().filter(e -> !ya.bloqueado(e.id())).distinct().toList();
        if (validos.isEmpty()) {
            throw new ErrorNegocio("Marque al menos una persona.");
        }
        if (salario == null) {
            throw new ErrorNegocio("Elija el tipo de salario.");
        }
        List<Empleado> descartados = validos.stream().filter(e -> ya.mismoSalario(e.id(), salario.idInsumo())).toList();
        List<Empleado> nuevos = validos.stream().filter(e -> !descartados.contains(e)).toList();
        if (nuevos.isEmpty()) {
            throw new ErrorNegocio((descartados.size() == 1 ? "La persona marcada ya tiene" : "Las personas marcadas ya tienen")
                    + " el salario «" + salario.nombre() + "» en esta lista. Para un segundo turno, elija otro salario.");
        }
        return new SeleccionPersonal(nuevos, salario, descartados);
    }
}
