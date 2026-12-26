package com.gestionreparto.comun.archivos;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.archivos.tipo", havingValue = "local")
class AlmacenLocal implements AlmacenArchivos {

    private final Path carpeta;

    AlmacenLocal(@Value("${app.archivos.carpeta}") Path carpeta) throws IOException {
        this.carpeta = Files.createDirectories(carpeta.toAbsolutePath());
    }

    @Override
    public void guardar(String nombre, byte[] contenido) {
        try {
            Files.write(carpeta.resolve(nombre), contenido);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Optional<byte[]> leer(String nombre) {
        try {
            return Optional.of(Files.readAllBytes(carpeta.resolve(nombre)));
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void borrar(String nombre) {
        try {
            Files.deleteIfExists(carpeta.resolve(nombre));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
