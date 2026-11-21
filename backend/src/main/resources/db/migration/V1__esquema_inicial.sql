-- Línea base para bases vacías; conserva las tablas históricas sin reactivar módulos.

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `cliente_opciones` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `correo` varchar(100) DEFAULT NULL,
  `direccion` varchar(250) DEFAULT NULL,
  `nombre` varchar(100) NOT NULL,
  `predeterminada` bit(1) NOT NULL,
  `telefono` varchar(9) DEFAULT NULL,
  `telefono_alternativo` varchar(9) DEFAULT NULL,
  `tipo` enum('CONTACTO','DIRECCION') NOT NULL,
  `cliente_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_cliente_opcion` (`cliente_id`,`tipo`,`id`),
  CONSTRAINT `FKkh2a357kkvm7ucn34oioukouy` FOREIGN KEY (`cliente_id`) REFERENCES `clientes` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `clientes` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `correo` varchar(100) DEFAULT NULL,
  `direccion` varchar(250) DEFAULT NULL,
  `nombre_contacto` varchar(100) NOT NULL,
  `razon_social` varchar(100) NOT NULL,
  `ruc` varchar(11) DEFAULT NULL,
  `telefono` varchar(9) DEFAULT NULL,
  `telefono_alternativo` varchar(9) DEFAULT NULL,
  `nombre_comercial` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKrmhnmla9eqbpurqdiexnp41uj` (`ruc`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `cotizaciones` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `alcance_servicio` text,
  `codigo` varchar(30) NOT NULL,
  `estado` enum('ACEPTADA','BORRADOR','ENVIADA','RECHAZADA','VENCIDA') NOT NULL,
  `fecha_emision` date NOT NULL,
  `fecha_vencimiento` date DEFAULT NULL,
  `igv` decimal(12,2) NOT NULL,
  `subtotal` decimal(12,2) NOT NULL,
  `total` decimal(12,2) NOT NULL,
  `vigencia_dias` int NOT NULL,
  `cliente_id` bigint NOT NULL,
  `asunto` varchar(150) DEFAULT NULL,
  `comentario_interno` varchar(4000) DEFAULT NULL,
  `emitida_cliente_ruc` varchar(11) DEFAULT NULL,
  `emitida_cliente_razon_social` varchar(100) DEFAULT NULL,
  `emitida_cliente_contacto` varchar(100) DEFAULT NULL,
  `emitida_cliente_telefono` varchar(9) DEFAULT NULL,
  `emitida_cliente_correo` varchar(100) DEFAULT NULL,
  `emitida_cliente_direccion` varchar(250) DEFAULT NULL,
  `contacto_elegido_id` bigint DEFAULT NULL,
  `direccion_elegida_id` bigint DEFAULT NULL,
  `contacto_elegido_nombre` varchar(100) DEFAULT NULL,
  `contacto_elegido_telefono` varchar(9) DEFAULT NULL,
  `contacto_elegido_correo` varchar(100) DEFAULT NULL,
  `direccion_elegida_texto` varchar(250) DEFAULT NULL,
  `nombre_pdf` varchar(200) DEFAULT NULL,
  `pdf_adjunto` bit(1) DEFAULT NULL,
  `referencia_pdf` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKbdt0w88v5e7n6tkcruu6oh577` (`codigo`),
  KEY `fk_cotizaciones_cliente` (`cliente_id`),
  CONSTRAINT `fk_cotizaciones_cliente` FOREIGN KEY (`cliente_id`) REFERENCES `clientes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `detalles_cotizacion` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cantidad` decimal(10,2) NOT NULL,
  `descripcion` varchar(200) NOT NULL,
  `descuento_total` decimal(12,2) NOT NULL,
  `descuento_unitario` decimal(12,2) NOT NULL,
  `precio_unitario` decimal(12,2) NOT NULL,
  `subtotal` decimal(12,2) NOT NULL,
  `tipo_descuento` enum('MONTO','NINGUNO','PORCENTAJE') NOT NULL,
  `valor_descuento` decimal(12,2) NOT NULL,
  `cotizacion_id` bigint NOT NULL,
  `producto_id` bigint DEFAULT NULL,
  `servicio_id` bigint DEFAULT NULL,
  `cantidad_equipos` int DEFAULT NULL,
  `dias_alquiler` int DEFAULT NULL,
  `orden_permitida_al_emitir` bit(1) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKsnhqbuj2eu9s6r6qupnbiixmc` (`cotizacion_id`),
  KEY `FKsqkbeputg357yfpyum9j14wsc` (`producto_id`),
  KEY `FKd1vxrovvkt0suij16wdacnlaa` (`servicio_id`),
  CONSTRAINT `FKd1vxrovvkt0suij16wdacnlaa` FOREIGN KEY (`servicio_id`) REFERENCES `servicios` (`id`),
  CONSTRAINT `FKsnhqbuj2eu9s6r6qupnbiixmc` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones` (`id`),
  CONSTRAINT `FKsqkbeputg357yfpyum9j14wsc` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `equipos_alquiler` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `apto` bit(1) NOT NULL,
  `calibracion_hasta` date DEFAULT NULL,
  `codigo` varchar(30) NOT NULL,
  `concepto_id` bigint DEFAULT NULL,
  `motivo_bloqueo` varchar(1000) DEFAULT NULL,
  `nombre` varchar(100) NOT NULL,
  `serie` varchar(60) DEFAULT NULL,
  `tipo` enum('PRODUCTO','SERVICIO') DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKse3me3ncvv0dfcxon71wgpbk2` (`codigo`),
  UNIQUE KEY `UKqft249f8tvl5vd84nkgnf1uvx` (`serie`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gestiones_cotizacion` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `accion` varchar(250) DEFAULT NULL,
  `autor` varchar(100) NOT NULL,
  `autor_id` bigint DEFAULT NULL,
  `fecha` date DEFAULT NULL,
  `momento` datetime(6) NOT NULL,
  `nota` varchar(1000) DEFAULT NULL,
  `responsable` varchar(100) DEFAULT NULL,
  `responsable_id` bigint DEFAULT NULL,
  `tipo` enum('APERTURA','CIERRE','GESTION') NOT NULL,
  `cotizacion_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_gestion_cotizacion_id` (`cotizacion_id`,`id`),
  CONSTRAINT `FKka2jib295uj1quegtxvu42l2n` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `orden_trabajo_items` (
  `orden_id` bigint NOT NULL,
  `descripcion` varchar(200) NOT NULL,
  `cantidad` decimal(10,2) NOT NULL,
  `posicion` int NOT NULL,
  PRIMARY KEY (`orden_id`,`posicion`),
  CONSTRAINT `FKkp1rqf7mk77afyim02d7ucjw` FOREIGN KEY (`orden_id`) REFERENCES `ordenes_trabajo` (`id`),
  CONSTRAINT `orden_trabajo_items_chk_1` CHECK ((`posicion` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ordenes_trabajo` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `adelanto` enum('CONFIRMADO','NO_APLICA','PENDIENTE') NOT NULL,
  `alcance` text,
  `asunto` varchar(150) DEFAULT NULL,
  `cierre` datetime(6) DEFAULT NULL,
  `cliente` varchar(100) NOT NULL,
  `contacto` varchar(100) DEFAULT NULL,
  `documento` enum('ENTREGADO','NO_APLICA','PENDIENTE') NOT NULL,
  `entrega_documento` datetime(6) DEFAULT NULL,
  `estado` enum('CERRADA','EJECUTADA','EN_EJECUCION','PENDIENTE','PROGRAMADA') NOT NULL,
  `fin_real` datetime(6) DEFAULT NULL,
  `indicaciones` varchar(1000) DEFAULT NULL,
  `inicio_real` datetime(6) DEFAULT NULL,
  `motivo_reprogramacion` varchar(500) DEFAULT NULL,
  `nombre_documento` varchar(200) DEFAULT NULL,
  `observaciones` varchar(2000) DEFAULT NULL,
  `programada_para` datetime(6) DEFAULT NULL,
  `responsable` varchar(100) DEFAULT NULL,
  `responsable_id` bigint DEFAULT NULL,
  `sede` varchar(250) DEFAULT NULL,
  `telefono_contacto` varchar(9) DEFAULT NULL,
  `version` bigint NOT NULL,
  `cotizacion_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK9kwrvyp8eeesv1k80chag0vxo` (`cotizacion_id`),
  KEY `idx_orden_estado_id` (`estado`,`id`),
  CONSTRAINT `FKek7761omweihck64iolyce7x0` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pdf_cotizaciones_adjuntos` (
  `cotizacion_id` bigint NOT NULL,
  `contenido` longblob NOT NULL,
  PRIMARY KEY (`cotizacion_id`),
  CONSTRAINT `FK945bjlmfh6slxeosn9h3tx4ii` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pdf_cotizaciones_emitidas` (
  `cotizacion_id` bigint NOT NULL,
  `contenido` longblob NOT NULL,
  PRIMARY KEY (`cotizacion_id`),
  CONSTRAINT `FKjvs1aqkichb07qhf427rekeg` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `plantilla_alcance_productos` (
  `plantilla_id` bigint NOT NULL,
  `producto_id` bigint NOT NULL,
  PRIMARY KEY (`plantilla_id`,`producto_id`),
  CONSTRAINT `FK4ypdc3isw6jswqhngpkwf6aed` FOREIGN KEY (`plantilla_id`) REFERENCES `plantillas_alcance` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `plantilla_alcance_servicios` (
  `plantilla_id` bigint NOT NULL,
  `servicio_id` bigint NOT NULL,
  PRIMARY KEY (`plantilla_id`,`servicio_id`),
  CONSTRAINT `FKiw98sthjas8a9hu9va5o3x574` FOREIGN KEY (`plantilla_id`) REFERENCES `plantillas_alcance` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `plantillas_alcance` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `nombre` varchar(150) NOT NULL,
  `texto` text NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `productos` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `descripcion` text,
  `nombre` varchar(150) NOT NULL,
  `precio_referencial` decimal(10,2) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `secuencia_cotizacion` (
  `id` bigint NOT NULL,
  `ultimo_numero` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `servicios` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `descripcion` text,
  `nombre` varchar(150) NOT NULL,
  `precio_referencial` decimal(10,2) NOT NULL,
  `tipo` enum('ALQUILER','SERVICIO') DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `SPRING_SESSION` (
  `PRIMARY_ID` char(36) NOT NULL,
  `SESSION_ID` char(36) NOT NULL,
  `CREATION_TIME` bigint NOT NULL,
  `LAST_ACCESS_TIME` bigint NOT NULL,
  `MAX_INACTIVE_INTERVAL` int NOT NULL,
  `EXPIRY_TIME` bigint NOT NULL,
  `PRINCIPAL_NAME` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`PRIMARY_ID`),
  UNIQUE KEY `SESSION_ID` (`SESSION_ID`),
  KEY `SPRING_SESSION_IX2` (`EXPIRY_TIME`),
  KEY `SPRING_SESSION_IX3` (`PRINCIPAL_NAME`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `SPRING_SESSION_ATTRIBUTES` (
  `SESSION_PRIMARY_ID` char(36) NOT NULL,
  `ATTRIBUTE_NAME` varchar(200) NOT NULL,
  `ATTRIBUTE_BYTES` blob NOT NULL,
  PRIMARY KEY (`SESSION_PRIMARY_ID`,`ATTRIBUTE_NAME`),
  CONSTRAINT `SPRING_SESSION_ATTRIBUTES_FK` FOREIGN KEY (`SESSION_PRIMARY_ID`) REFERENCES `SPRING_SESSION` (`PRIMARY_ID`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `unidades_alquiler` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descripcion` varchar(200) NOT NULL,
  `devolucion_prevista` datetime(6) NOT NULL,
  `devolucion_real` datetime(6) DEFAULT NULL,
  `devuelto_apto` bit(1) DEFAULT NULL,
  `entrega_prevista` datetime(6) NOT NULL,
  `entrega_real` datetime(6) DEFAULT NULL,
  `estado` enum('CANCELADA','DEVUELTA','ENTREGADA','PROGRAMADA') NOT NULL,
  `observacion_devolucion` varchar(1000) DEFAULT NULL,
  `recibido_por` varchar(100) DEFAULT NULL,
  `detalle_id` bigint NOT NULL,
  `equipo_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_alquiler_equipo_estado` (`equipo_id`,`estado`,`entrega_prevista`),
  KEY `idx_alquiler_detalle_estado` (`detalle_id`,`estado`),
  CONSTRAINT `FK8gcom5wv8n7cx9kvgmifyysi3` FOREIGN KEY (`detalle_id`) REFERENCES `detalles_cotizacion` (`id`),
  CONSTRAINT `FKbl5cics2jub956jrh9581xfe` FOREIGN KEY (`equipo_id`) REFERENCES `equipos_alquiler` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `usuarios` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `clave_temporal_expira_en` datetime(6) DEFAULT NULL,
  `fecha_creacion` datetime(6) NOT NULL,
  `nombre_completo` varchar(100) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  `rol` enum('ADMINISTRADOR','COMERCIAL') NOT NULL,
  `username` varchar(50) NOT NULL,
  `version_seguridad` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKm2dvbwfge291euvmk6vkkocao` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;
