ALTER TABLE movimiento_stock DROP CONSTRAINT movimiento_stock_tipo_check;
ALTER TABLE movimiento_stock ADD CONSTRAINT ck_movimiento_stock_tipo
    CHECK (tipo IN ('CARGA', 'DESCARGA', 'VENTA', 'DEVOLUCION', 'AJUSTE'));
