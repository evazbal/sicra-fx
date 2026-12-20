package mx.sicra.core.proveedores;

/**
 * Lo que se captura de un proveedor. Teléfonos: solo dígitos; opcionales vacíos = '' (RFC/notas: {@code null}).
 */
public record DatosProveedor(String razonSocial, String rfc, String direccion, String telOficina1,
        String telOficina2, String correoEmpresa, String contacto, String telContacto, String correoContacto,
        String notas) {
}
