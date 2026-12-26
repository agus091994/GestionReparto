package com.gestionreparto;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Arranca la app con un PostgreSQL embebido, sin Docker: ./mvnw spring-boot:test-run
 * Los datos persisten en %LOCALAPPDATA%\gestion-reparto (o ~/.gestion-reparto).
 */
public class AppDesarrollo {

    private static final int PUERTO = 5434;

    public static void main(String[] args) throws IOException {
        if (!enUso()) {
            var local = System.getenv("LOCALAPPDATA");
            var base = local != null ? Path.of(local, "gestion-reparto")
                    : Path.of(System.getProperty("user.home"), ".gestion-reparto");
            Files.createDirectories(base);
            EmbeddedPostgres.builder()
                    .setPort(PUERTO)
                    .setDataDirectory(base.resolve("postgres"))
                    .setCleanDataDirectory(false)
                    .start();
        }
        System.setProperty("DB_URL", "jdbc:postgresql://localhost:" + PUERTO + "/postgres");
        System.setProperty("DB_USER", "postgres");
        System.setProperty("DB_PASSWORD", "postgres");
        GestionRepartoApplication.main(args);
    }

    /** Si la app anterior se cortó de golpe, el PostgreSQL puede seguir vivo: se reutiliza. */
    private static boolean enUso() {
        try (var socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", PUERTO), 500);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
