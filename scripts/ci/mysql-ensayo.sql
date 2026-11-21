-- Exclusivo del contenedor desechable de CI. Nunca ejecutar sobre una base de trabajo.
-- CREATE falla si ya existe: no se borran ni reutilizan bases o cuentas previas.
CREATE DATABASE sistema_gestion_comercial_integridad_101 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE sistema_gestion_comercial_integridad_102 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'ci_integridad_read'@'%' IDENTIFIED BY 'ci-only-read';
CREATE USER 'ci_integridad_write'@'%' IDENTIFIED BY 'ci-only-write';
GRANT SELECT ON sistema_gestion_comercial_integridad_101.* TO 'ci_integridad_read'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON sistema_gestion_comercial_integridad_102.* TO 'ci_integridad_write'@'%';
