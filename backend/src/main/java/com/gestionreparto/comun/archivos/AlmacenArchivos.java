package com.gestionreparto.comun.archivos;

import java.util.Optional;

/** Dónde se guardan los archivos: una carpeta en desarrollo, un storage tipo S3 en producción. */
public interface AlmacenArchivos {

    void guardar(String nombre, byte[] contenido);

    Optional<byte[]> leer(String nombre);

    void borrar(String nombre);
}
