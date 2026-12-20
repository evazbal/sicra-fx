package mx.sicra.core.mapalotes;

import java.sql.SQLException;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.seguridad.Cifrado;
import java.util.function.Consumer;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del Mapa de lotes: listar los lotes activos de la empresa y fijar (o corregir) la ubicación de uno.
 * La auditoría vive en la aplicación anfitriona: se avisa con {@link #alGuardar} tras cada ubicación guardada.
 */
public class MapaLotesServicio {

    /** Decimales que guarda la columna (DECIMAL(10,7) ≈ 1 cm). */
    public static final int DECIMALES = 7;

    private final MapaLotesRepositorio repo;
    private Consumer<LoteEnMapa> alGuardar = l -> { };

    public MapaLotesServicio() {
        this(new MapaLotesDAO());
    }

    public MapaLotesServicio(MapaLotesRepositorio repo) {
        this.repo = repo;
    }

    /**
     * Se llama (en el hilo que guardó) con el lote YA en su ubicación nueva, después de guardarla: p. ej. para
     * registrar la auditoría o refrescar otra pantalla.
     */
    public MapaLotesServicio alGuardar(Consumer<LoteEnMapa> aviso) {
        this.alGuardar = aviso == null ? l -> { } : aviso;
        return this;
    }

    public List<LoteEnMapa> listar(int idEmpresa) throws SQLException {
        return repo.listar(idEmpresa);
    }

    /**
     * Guarda la ubicación (redondeada a {@value #DECIMALES} decimales) de un lote activo.
     *
     * @return el lote con su ubicación nueva
     */
    public LoteEnMapa fijarUbicacion(int idLote, double latitud, double longitud) throws SQLException {
        validar(latitud, longitud);
        LoteEnMapa lote = repo.buscarActivo(idLote)
                .orElseThrow(() -> new ErrorNegocio("El lote ya no existe o ya no está activo; actualice el mapa."));
        double lat = redondear(latitud), lon = redondear(longitud);
        if (lote.ubicado() && lote.latitud() == lat && lote.longitud() == lon) {
            return lote;                                        // sin cambio: no se guarda ni se audita
        }
        repo.fijarUbicacion(idLote, lat, lon);
        LoteEnMapa ubicado = lote.conUbicacion(lat, lon);
        alGuardar.accept(ubicado);
        return ubicado;
    }

    /** La capa satelital con la llave descifrada; {@link ConfigSatelite#SIN_LLAVE} si no hay o no se descifra. */
    public ConfigSatelite satelite() throws SQLException {
        Optional<String[]> fila = repo.satelite();
        if (fila.isEmpty() || fila.get()[1] == null || fila.get()[1].isBlank()) {
            return fila.map(f -> new ConfigSatelite(f[0], null)).orElse(ConfigSatelite.SIN_LLAVE);
        }
        try {
            return new ConfigSatelite(fila.get()[0], Cifrado.descifrar(fila.get()[1]));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return new ConfigSatelite(fila.get()[0], null);       // llave dañada: como si no hubiera
        }
    }

    /**
     * Guarda (cifrada) la llave de la imagen satelital; vacía o {@code null} la quita.
     *
     * @return {@code true} si quedó una llave, {@code false} si se quitó
     */
    public boolean guardarLlaveSatelite(String llave) throws SQLException {
        String l = llave == null ? "" : llave.strip();
        if (l.isEmpty()) {
            repo.guardarLlaveSatelite(null);
            return false;
        }
        if (l.length() < 20 || l.length() > 2000 || !l.matches("[A-Za-z0-9._~+/=-]+")) {
            throw new ErrorNegocio("La llave no parece válida: cópiela completa, sin espacios, desde su cuenta de ArcGIS.");
        }
        try {
            repo.guardarLlaveSatelite(Cifrado.cifrar(l));
        } catch (GeneralSecurityException e) {
            throw new SQLException("No se pudo cifrar la llave.", e);
        }
        return true;
    }

    /** Lanza {@link ErrorNegocio} si la latitud o la longitud no son válidas. */
    public static void validar(double latitud, double longitud) {
        if (Double.isNaN(latitud) || latitud < -90 || latitud > 90) {
            throw new ErrorNegocio("La latitud debe estar entre −90 y 90 grados.");
        }
        if (Double.isNaN(longitud) || longitud < -180 || longitud > 180) {
            throw new ErrorNegocio("La longitud debe estar entre −180 y 180 grados.");
        }
    }

    static double redondear(double grados) {
        return java.math.BigDecimal.valueOf(grados).setScale(DECIMALES, java.math.RoundingMode.HALF_UP).doubleValue();
    }
}
