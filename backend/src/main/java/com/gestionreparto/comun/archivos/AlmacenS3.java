package com.gestionreparto.comun.archivos;

import java.net.URI;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/** Sirve para AWS S3 y compatibles (R2, MinIO, etc.). Las credenciales salen de las variables AWS_*. */
@Component
@ConditionalOnProperty(name = "app.archivos.tipo", havingValue = "s3")
class AlmacenS3 implements AlmacenArchivos {

    private final S3Client s3;
    private final String bucket;

    AlmacenS3(@Value("${app.archivos.s3.bucket}") String bucket, @Value("${app.archivos.s3.region}") String region,
              @Value("${app.archivos.s3.endpoint}") String endpoint) {
        this.bucket = bucket;
        var builder = S3Client.builder()
                .httpClient(UrlConnectionHttpClient.create())
                .region(Region.of(region))
                // Varios servicios compatibles no aceptan los checksums nuevos de AWS ni el envío en partes firmadas
                .serviceConfiguration(c -> c.chunkedEncodingEnabled(false))
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint)).forcePathStyle(true);
        }
        this.s3 = builder.build();
    }

    @Override
    public void guardar(String nombre, byte[] contenido) {
        s3.putObject(r -> r.bucket(bucket).key(nombre).contentType("image/jpeg"), RequestBody.fromBytes(contenido));
    }

    @Override
    public Optional<byte[]> leer(String nombre) {
        try {
            return Optional.of(s3.getObjectAsBytes(r -> r.bucket(bucket).key(nombre)).asByteArray());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        }
    }

    @Override
    public void borrar(String nombre) {
        s3.deleteObject(r -> r.bucket(bucket).key(nombre));
    }
}
