-- Los pagos anteriores quedan sin medio: no se sabe cual fue
ALTER TABLE pago ADD COLUMN medio VARCHAR(20) CHECK (medio IN ('EFECTIVO', 'ELECTRONICO'));
