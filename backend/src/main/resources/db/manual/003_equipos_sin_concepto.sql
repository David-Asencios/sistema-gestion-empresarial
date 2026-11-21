-- En instalaciones anteriores, conserva las asociaciones antiguas y permite registrar equipos sin ellas.
SELECT GROUP_CONCAT(CONCAT('MODIFY COLUMN ', COLUMN_NAME, ' ', COLUMN_TYPE, ' NULL')
                    ORDER BY ORDINAL_POSITION SEPARATOR ', ')
INTO @columnas_equipo
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'equipos_alquiler'
  AND COLUMN_NAME IN ('tipo', 'concepto_id')
  AND IS_NULLABLE = 'NO';

SET @migracion_equipo = IF(@columnas_equipo IS NULL, 'DO 0',
    CONCAT('ALTER TABLE equipos_alquiler ', @columnas_equipo));
PREPARE migracion_equipo FROM @migracion_equipo;
EXECUTE migracion_equipo;
DEALLOCATE PREPARE migracion_equipo;
