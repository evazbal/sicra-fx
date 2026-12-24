package mx.sicra.core.fitosanitario;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Fitosanitario integral: lo que hacen las pantallas (JavaFX y Swing) con agentes, fichas, relaciones y fotos.
 * «Guardar» graba el agente, su ficha en el cultivo y sus relaciones en UNA transacción, y no pisa lo que otro cambió
 * mientras se editaba.
 */
public class FitoServicio {

    /** Cómo terminó un guardado. */
    public sealed interface Guardado permits Guardado.Hecho, Guardado.SinCambios, Guardado.EnConflicto {

        /** Se grabó; {@code captura} es como quedó en la BD (con sus ids). */
        record Hecho(CapturaFito captura) implements Guardado {
        }

        /** No había nada distinto de lo que se leyó. */
        record SinCambios(CapturaFito captura) implements Guardado {
        }

        /** Otro (otra ventana, otro equipo o una sincronización del catálogo) lo cambió; no se grabó nada. */
        record EnConflicto(CapturaFito actual) implements Guardado {
        }
    }

    private final FitoRepositorio repo;

    public FitoServicio() {
        this(new FitoDAO());
    }

    public FitoServicio(FitoRepositorio repo) {
        this.repo = repo;
    }

    public FitoRepositorio repositorio() {
        return repo;
    }

    public LinkedHashMap<Integer, String> cultivos() throws SQLException {
        return repo.cultivos();
    }

    /**
     * El cultivo con el que conviene abrir: el que tiene más fichas (empate o ninguna: el primero de la lista). No
     * supone ningún cultivo en particular.
     */
    public int cultivoInicial(java.util.Collection<Integer> cultivos) throws SQLException {
        java.util.Map<Integer, Integer> n = repo.fichasPorCultivo();
        int mejor = 0;
        int max = -1;
        for (int id : cultivos) {
            int k = n.getOrDefault(id, 0);
            if (k > max) {
                max = k;
                mejor = id;
            }
        }
        return mejor;
    }

    public LinkedHashMap<Integer, String> etapas(int idCultivo) throws SQLException {
        return repo.etapas(idCultivo);
    }

    public List<Agente> agentes(TipoAgente tipo, String texto) throws SQLException {
        return repo.agentes(tipo, texto);
    }

    /**
     * Lo que se edita de un agente en un cultivo: el agente, su ficha (vacía si aún no la tiene) y sus relaciones.
     * Para un agente nuevo ({@code idAgente} ≤ 0), todo vacío.
     */
    public CapturaFito captura(int idAgente, int idCultivo, String cultivo) throws SQLException {
        return leer(repo, idAgente, idCultivo, cultivo);
    }

    private static CapturaFito leer(FitoRepositorio r, int idAgente, int idCultivo, String cultivo)
            throws SQLException {
        if (idAgente <= 0) {
            return new CapturaFito(Agente.nuevo(), Ficha.vacia(0, idCultivo, cultivo), List.of());
        }
        Agente a = r.agente(idAgente).orElse(null);
        if (a == null) {
            return null;
        }
        Ficha f = r.ficha(idAgente, idCultivo).orElse(Ficha.vacia(idAgente, idCultivo, cultivo));
        return new CapturaFito(a, f, r.relaciones(idAgente));
    }

    /**
     * Graba {@code nueva} si nadie cambió lo que se leyó ({@code original}, null para un agente nuevo). Depura y
     * valida, graba solo las partes que cambiaron y, si eran del catálogo SICRA, las marca «modificado localmente» para
     * que la sincronización las respete. La ficha conserva su versión, revisión y catálogo; una ficha nueva sin nada
     * capturado no se graba.
     */
    public Guardado guardar(CapturaFito original, CapturaFito nueva) throws SQLException {
        CapturaFito c = ReglasFito.depurar(nueva);
        ReglasFito.validar(c);
        boolean agenteNuevo = original == null || original.agente().esNuevo();
        if (!agenteNuevo && c.agente().id() != original.agente().id()) {
            throw new IllegalArgumentException("La captura no es del agente que se leyó.");
        }
        if (original != null && c.ficha().idCultivo() != original.ficha().idCultivo()) {
            throw new IllegalArgumentException("La captura no es del cultivo que se leyó.");
        }
        if (!agenteNuevo && c.mismoContenido(original)) {
            return new Guardado.SinCambios(original);
        }
        return repo.enTransaccion(r -> {
            CapturaFito base = original;
            if (!agenteNuevo) {
                CapturaFito actual = leer(r, original.agente().id(), original.ficha().idCultivo(),
                        original.ficha().cultivo());
                if (actual == null) {
                    throw new ErrorNegocio("El agente «" + original.agente().nombreComun()
                            + "» ya no existe: otro lo eliminó.");
                }
                if (!actual.mismoContenido(original) || actual.ficha().id() != original.ficha().id()) {
                    return new Guardado.EnConflicto(actual);
                }
                base = actual;
            }
            // 1) Agente
            Agente a = c.agente();
            int idAgente;
            if (agenteNuevo) {
                idAgente = r.guardarAgente(a.conId(0));
            } else {
                Agente previo = base.agente();
                idAgente = previo.id();
                a = new Agente(idAgente, a.nombreComun(), a.nombreCientifico(), a.autor(), a.tipo(), a.subtipo(),
                        a.ordenTax(), a.familiaTax(), a.agenteCausal(), a.esVector(), a.morfologia(),
                        a.biologiaCiclo(), previo.activo(), previo.catalogo());
                if (!a.mismoContenido(previo)) {
                    r.guardarAgente(a);
                    marcarLocal(r, idAgente, previo.catalogo());
                }
            }
            // 2) Ficha del cultivo
            Ficha previa = agenteNuevo ? null : base.ficha();
            Ficha f = c.ficha().conId(previa == null ? 0 : previa.id(), idAgente).conMetadatosDe(previa);
            boolean cambioFicha = previa == null ? f.tieneContenido()
                    : (previa.esNueva() ? f.tieneContenido() : !f.mismoContenido(previa));
            if (cambioFicha) {
                int idFicha = r.guardarFicha(f);
                if (previa != null && !previa.esNueva() && previa.catalogo().esDeCatalogo()
                        && !previa.catalogo().modificadoLocal()) {
                    Catalogo k = previa.catalogo();
                    r.catalogoFicha(idFicha, new Catalogo(k.clave(), k.origen(), k.version(), true));
                }
            }
            // 3) Relaciones
            List<Relacion> antes = agenteNuevo ? List.of() : base.relaciones();
            if (!Ficha.mismos(c.relaciones(), antes, Relacion::mismo)) {
                r.guardarRelaciones(idAgente, c.relaciones());
            }
            return new Guardado.Hecho(leer(r, idAgente, f.idCultivo(), f.cultivo()));
        });
    }

    private static void marcarLocal(FitoRepositorio r, int idAgente, Catalogo k) throws SQLException {
        if (k.esDeCatalogo() && !k.modificadoLocal()) {
            r.catalogoAgente(idAgente, new Catalogo(k.clave(), k.origen(), k.version(), true));
        }
    }

    /** Borra el agente con TODAS sus fichas, relaciones y fotos. */
    public void eliminarAgente(int idAgente) throws SQLException {
        if (idAgente <= 0) {
            throw new ErrorNegocio("Elija un agente.");
        }
        repo.eliminarAgente(idAgente);
    }

    // ---------------------------------------------------------------------- fotos

    public List<Foto> fotos(int idAgente) throws SQLException {
        return idAgente <= 0 ? List.of() : repo.fotos(idAgente);
    }

    public Optional<byte[]> imagen(int idFoto) throws SQLException {
        return Optional.ofNullable(repo.imagen(idFoto));
    }

    /**
     * Agrega una foto al final de la galería del agente (ya guardado), como JPEG ≤ 1600 px. La etiqueta inicial es
     * el nombre del archivo.
     */
    public int agregarFoto(int idAgente, String etiqueta, byte[] original) throws SQLException {
        if (idAgente <= 0) {
            throw new ErrorNegocio("Guarde primero el agente para agregarle fotos.");
        }
        byte[] jpg = ReglasFito.fotoParaGuardar(original);
        int orden = repo.fotos(idAgente).size() + 1;
        return repo.agregarFoto(idAgente, ReglasFito.etiquetaFoto(etiqueta), jpg, orden);
    }

    public void etiquetarFoto(int idFoto, String etiqueta) throws SQLException {
        repo.etiquetaFoto(idFoto, ReglasFito.etiquetaFoto(etiqueta));
    }

    public void quitarFoto(int idFoto) throws SQLException {
        repo.eliminarFoto(idFoto);
    }
}
