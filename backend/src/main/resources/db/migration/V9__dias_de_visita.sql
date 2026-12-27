-- Dias fijos en que se visita a cada cliente. 1 es lunes y 7 domingo
CREATE TABLE dia_visita (
    cliente_id BIGINT   NOT NULL REFERENCES cliente (id),
    dia        SMALLINT NOT NULL CHECK (dia BETWEEN 1 AND 7),
    -- Desde cuando rige: antes de esa fecha no hay visitas que hayan faltado
    desde      DATE     NOT NULL,
    PRIMARY KEY (cliente_id, dia)
);

-- Lo que se aparta de los dias fijos, o el orden del recorrido. Una visita fija sin cambios no tiene fila
CREATE TABLE visita (
    cliente_id BIGINT      NOT NULL REFERENCES cliente (id),
    fecha      DATE        NOT NULL,
    estado     VARCHAR(20) NOT NULL CHECK (estado IN ('PENDIENTE', 'VISITADA', 'QUITADA')),
    -- Se agrego a mano: vale aunque ese dia no le toque
    agregada   BOOLEAN     NOT NULL,
    orden      INTEGER,
    PRIMARY KEY (cliente_id, fecha)
);
CREATE INDEX ix_visita_fecha ON visita (fecha);

-- La ruta pasa de pedidos a clientes
INSERT INTO visita (cliente_id, fecha, estado, agregada, orden)
SELECT p.cliente_id, r.fecha, 'PENDIENTE', TRUE, min(rp.orden)
FROM ruta_parada rp
JOIN ruta r ON r.id = rp.ruta_id
JOIN pedido p ON p.id = rp.pedido_id
WHERE p.estado <> 'CANCELADO'
GROUP BY p.cliente_id, r.fecha;

DROP TABLE ruta_parada;
DROP TABLE ruta;
