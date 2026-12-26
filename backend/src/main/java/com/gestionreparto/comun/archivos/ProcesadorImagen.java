package com.gestionreparto.comun.archivos;

import com.gestionreparto.comun.errores.NegocioException;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Component;

/** Valida por contenido, no por extensión, y vuelve a codificar todo como JPG sin metadatos. */
@Component
public class ProcesadorImagen {

    private static final int MAXIMO_BYTES = 5 * 1024 * 1024;
    private static final long MAXIMO_PIXELES = 50_000_000;
    private static final Set<String> FORMATOS = Set.of("jpeg", "png", "webp");

    public record Imagen(byte[] grande, byte[] miniatura) {
    }

    public Imagen procesar(byte[] original) {
        if (original.length > MAXIMO_BYTES) {
            throw NegocioException.invalido("La imagen no puede pesar más de 5 MB");
        }
        try {
            int lado = ladoMayor(original);
            var grande = Thumbnails.of(new ByteArrayInputStream(original))
                    .size(Math.min(lado, 1200), Math.min(lado, 1200)).asBufferedImage();
            int ladoMini = Math.min(lado, 320);
            var miniatura = Thumbnails.of(grande).size(ladoMini, ladoMini).asBufferedImage();
            return new Imagen(jpg(grande), jpg(miniatura));
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw noValida();
        }
    }

    /** Lee formato y medidas del encabezado, antes de cargar la imagen entera en memoria. */
    private static int ladoMayor(byte[] original) throws IOException {
        try (var entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
            var lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                throw noValida();
            }
            var lector = lectores.next();
            try {
                if (!FORMATOS.contains(lector.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw noValida();
                }
                lector.setInput(entrada);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                if ((long) ancho * alto > MAXIMO_PIXELES) {
                    throw NegocioException.invalido("La imagen tiene demasiada resolución");
                }
                return Math.max(ancho, alto);
            } finally {
                lector.dispose();
            }
        }
    }

    private static byte[] jpg(BufferedImage imagen) throws IOException {
        // JPG no tiene transparencia: se pinta sobre blanco
        var rgb = new BufferedImage(imagen.getWidth(), imagen.getHeight(), BufferedImage.TYPE_INT_RGB);
        var g = rgb.createGraphics();
        g.drawImage(imagen, 0, 0, Color.WHITE, null);
        g.dispose();
        var salida = new ByteArrayOutputStream();
        ImageIO.write(rgb, "jpg", salida);
        return salida.toByteArray();
    }

    private static NegocioException noValida() {
        return NegocioException.invalido("El archivo no es una imagen JPG, PNG o WebP válida");
    }
}
