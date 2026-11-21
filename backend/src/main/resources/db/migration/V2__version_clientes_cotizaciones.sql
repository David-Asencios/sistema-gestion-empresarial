-- Cambio aditivo. No modifica importes, códigos ni documentos.
ALTER TABLE clientes ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE cotizaciones ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
