package com.gestionreparto.comun.archivos;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Contra un servidor de mentira que imita lo básico de S3. */
class AlmacenS3Test {

    private final Map<String, byte[]> objetos = new ConcurrentHashMap<>();
    private HttpServer servidor;

    @BeforeEach
    void iniciar() throws Exception {
        System.setProperty("aws.accessKeyId", "prueba");
        System.setProperty("aws.secretAccessKey", "prueba");
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            var ruta = x.getRequestURI().getPath();
            byte[] cuerpo = {};
            int estado = 200;
            switch (x.getRequestMethod()) {
                case "PUT" -> objetos.put(ruta, x.getRequestBody().readAllBytes());
                case "DELETE" -> {
                    objetos.remove(ruta);
                    estado = 204;
                }
                default -> {
                    cuerpo = objetos.get(ruta);
                    if (cuerpo == null) {
                        estado = 404;
                        cuerpo = "<Error><Code>NoSuchKey</Code></Error>".getBytes();
                    }
                }
            }
            x.sendResponseHeaders(estado, cuerpo.length == 0 ? -1 : cuerpo.length);
            x.getResponseBody().write(cuerpo);
            x.close();
        });
        servidor.start();
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
        System.clearProperty("aws.accessKeyId");
        System.clearProperty("aws.secretAccessKey");
    }

    @Test
    void guardaLeeYBorra() {
        var almacen = new AlmacenS3("fotos", "us-east-1", "http://localhost:" + servidor.getAddress().getPort());
        almacen.guardar("a.jpg", new byte[]{1, 2, 3});
        assertThat(objetos).containsOnlyKeys("/fotos/a.jpg");
        assertThat(almacen.leer("a.jpg").orElseThrow()).containsExactly(1, 2, 3);
        almacen.borrar("a.jpg");
        assertThat(almacen.leer("a.jpg")).isEmpty();
    }
}
