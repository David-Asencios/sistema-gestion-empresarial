-- Validar referencias huérfanas antes de aplicar. No elimina ni corrige datos.
ALTER TABLE plantilla_alcance_servicios
    ADD INDEX idx_plantilla_servicio_catalogo (servicio_id),
    ADD CONSTRAINT fk_plantilla_servicio_catalogo FOREIGN KEY (servicio_id)
        REFERENCES servicios (id) ON UPDATE RESTRICT ON DELETE RESTRICT;

ALTER TABLE plantilla_alcance_productos
    ADD INDEX idx_plantilla_producto_catalogo (producto_id),
    ADD CONSTRAINT fk_plantilla_producto_catalogo FOREIGN KEY (producto_id)
        REFERENCES productos (id) ON UPDATE RESTRICT ON DELETE RESTRICT;
