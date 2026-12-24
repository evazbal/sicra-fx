package mx.sicra.core.fitosanitario;

/** Agente fitosanitario (plaga, enfermedad o maleza): lo que NO cambia por cultivo. Fila de {@code fito_agente}. */
public record Agente(int id, String nombreComun, String nombreCientifico, String autor, TipoAgente tipo,
        String subtipo, String ordenTax, String familiaTax, String agenteCausal, boolean esVector, String morfologia,
        String biologiaCiclo, boolean activo, Catalogo catalogo) {

    public Agente {
        nombreComun = Textos.limpio(nombreComun);
        nombreCientifico = Textos.limpio(nombreCientifico);
        autor = Textos.limpio(autor);
        tipo = tipo == null ? TipoAgente.PLAGA : tipo;
        subtipo = Textos.limpio(subtipo);
        ordenTax = Textos.limpio(ordenTax);
        familiaTax = Textos.limpio(familiaTax);
        agenteCausal = Textos.limpio(agenteCausal);
        morfologia = Textos.limpio(morfologia);
        biologiaCiclo = Textos.limpio(biologiaCiclo);
        catalogo = catalogo == null ? Catalogo.NUEVO : catalogo;
    }

    /** Un agente nuevo, vacío. */
    public static Agente nuevo() {
        return new Agente(0, "", "", "", TipoAgente.PLAGA, "", "", "", "", false, "", "", true, Catalogo.NUEVO);
    }

    public boolean esNuevo() {
        return id <= 0;
    }

    /** Lo capturable: igual en todo menos id, activo y catálogo. */
    public boolean mismoContenido(Agente o) {
        return o != null && conId(0).conCatalogo(Catalogo.NUEVO).equals(o.conId(0).conCatalogo(Catalogo.NUEVO));
    }

    public Agente conId(int nuevo) {
        return new Agente(nuevo, nombreComun, nombreCientifico, autor, tipo, subtipo, ordenTax, familiaTax,
                agenteCausal, esVector, morfologia, biologiaCiclo, activo, catalogo);
    }

    public Agente conCatalogo(Catalogo c) {
        return new Agente(id, nombreComun, nombreCientifico, autor, tipo, subtipo, ordenTax, familiaTax,
                agenteCausal, esVector, morfologia, biologiaCiclo, activo, c);
    }

    /** «Nombre común  (Nombre científico)», como en la lista. */
    @Override
    public String toString() {
        return nombreCientifico.isEmpty() ? nombreComun : nombreComun + "  (" + nombreCientifico + ")";
    }
}
