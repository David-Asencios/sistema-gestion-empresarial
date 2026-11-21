package com.gestioncomercial.backend;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.net.URI;
import java.sql.*;
import static org.assertj.core.api.Assertions.*;

/** Escrituras solo en una base desechable cuyo nombre se verifica antes de conectar.
 * Cada prueba revierte sus filas; no ejecuta DDL ni desactiva las claves foráneas. */
@EnabledIfEnvironmentVariable(named = "INTEGRIDAD_MYSQL_TEST", matches = "true")
class IntegridadPlantillasMySqlTests {
    private Connection db;

    @BeforeEach
    void conectarBaseDeEnsayoMigrada() throws Exception {
        String url = System.getenv("INTEGRIDAD_MYSQL_URL");
        if (url == null || !url.startsWith("jdbc:mysql://")) throw new IllegalArgumentException("Falta URL de ensayo");
        URI uri = URI.create(url.substring(5));
        String nombre = uri.getPath().substring(1);
        if (!nombre.matches("sistema_gestion_comercial_integridad_[0-9_]+")) {
            throw new IllegalArgumentException("Las pruebas requieren una base desechable de integridad.");
        }
        db = DriverManager.getConnection(url, System.getenv("INTEGRIDAD_MYSQL_USERNAME"), System.getenv("INTEGRIDAD_MYSQL_PASSWORD"));
        db.setAutoCommit(false);
        assertThat(texto("SELECT DATABASE()")).isEqualTo(nombre);
        assertThat(numero("SELECT @@FOREIGN_KEY_CHECKS")).isEqualTo(1);
        assertThat(numero("SELECT COUNT(*) FROM flyway_schema_history WHERE version='3' AND type='SQL' AND success=1")).isEqualTo(1);
    }

    @AfterEach
    void revertirFilas() throws Exception {
        if (db != null) {
            try { db.rollback(); } finally { db.close(); }
        }
    }

    @ParameterizedTest @ValueSource(strings = {"servicios", "productos"})
    void rechazaAsociarConceptoInexistente(String catalogo) throws Exception {
        long plantilla = plantilla();
        assertThat(numero("SELECT COUNT(*) FROM " + catalogo + " WHERE id=" + Long.MAX_VALUE)).isZero();
        SQLException ex = catchThrowableOfType(() -> asociar(catalogo, plantilla, Long.MAX_VALUE), SQLException.class);
        comprobar(ex, 1452, catalogo);
        assertThat(numero("SELECT COUNT(*) FROM " + puente(catalogo) + " WHERE plantilla_id=" + plantilla)).isZero();
    }

    @ParameterizedTest @ValueSource(strings = {"servicios", "productos"})
    void permiteDesactivarPeroImpideBorrarConceptoUsado(String catalogo) throws Exception {
        long concepto = concepto(catalogo), plantilla = plantilla();
        asociar(catalogo, plantilla, concepto);
        ejecutar("UPDATE " + catalogo + " SET activo=0 WHERE id=?", concepto);
        assertThat(numero("SELECT COUNT(*) FROM " + puente(catalogo) + " WHERE plantilla_id=" + plantilla)).isEqualTo(1);
        SQLException ex = catchThrowableOfType(() -> ejecutar("DELETE FROM " + catalogo + " WHERE id=?", concepto), SQLException.class);
        comprobar(ex, 1451, catalogo);
        assertThat(numero("SELECT COUNT(*) FROM " + catalogo + " WHERE id=" + concepto)).isEqualTo(1);
    }

    @ParameterizedTest @ValueSource(strings = {"servicios", "productos"})
    void rechazaCambiarLaAsociacionAUnConceptoInexistente(String catalogo) throws Exception {
        long concepto = concepto(catalogo), plantilla = plantilla();
        asociar(catalogo, plantilla, concepto);
        SQLException ex = catchThrowableOfType(() -> ejecutar("UPDATE " + puente(catalogo) + " SET " + columna(catalogo) + "=? WHERE plantilla_id=?", Long.MAX_VALUE, plantilla), SQLException.class);
        comprobar(ex, 1452, catalogo);
        assertThat(numero("SELECT " + columna(catalogo) + " FROM " + puente(catalogo) + " WHERE plantilla_id=" + plantilla)).isEqualTo(concepto);
    }

    @ParameterizedTest @ValueSource(strings = {"servicios", "productos"})
    void permiteEliminarDespuesDeQuitarLaAsociacion(String catalogo) throws Exception {
        long concepto = concepto(catalogo), plantilla = plantilla();
        asociar(catalogo, plantilla, concepto);
        assertThat(ejecutar("DELETE FROM " + puente(catalogo) + " WHERE plantilla_id=?", plantilla)).isEqualTo(1);
        assertThat(ejecutar("DELETE FROM " + catalogo + " WHERE id=?", concepto)).isEqualTo(1);
        assertThat(numero("SELECT COUNT(*) FROM plantillas_alcance WHERE id=" + plantilla)).isEqualTo(1);
    }

    @ParameterizedTest @ValueSource(strings = {"servicios", "productos"})
    void impideCambiarElIdDeUnConceptoReferenciado(String catalogo) throws Exception {
        long concepto = concepto(catalogo), plantilla = plantilla();
        asociar(catalogo, plantilla, concepto);
        SQLException ex = catchThrowableOfType(() -> ejecutar("UPDATE " + catalogo + " SET id=? WHERE id=?", Long.MAX_VALUE, concepto), SQLException.class);
        comprobar(ex, 1451, catalogo);
    }

    @Test
    void registraRestriccionesEIndicesEnElEsquemaReal() throws Exception {
        assertThat(numero("""
                SELECT COUNT(*) FROM information_schema.REFERENTIAL_CONSTRAINTS
                WHERE CONSTRAINT_SCHEMA=DATABASE()
                AND CONSTRAINT_NAME IN ('fk_plantilla_servicio_catalogo','fk_plantilla_producto_catalogo')
                AND DELETE_RULE='RESTRICT' AND UPDATE_RULE='RESTRICT'
                """)).isEqualTo(2);
        assertThat(numero("""
                SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA=DATABASE()
                AND INDEX_NAME IN ('idx_plantilla_servicio_catalogo','idx_plantilla_producto_catalogo')
                AND SEQ_IN_INDEX=1
                """)).isEqualTo(2);
    }

    private void comprobar(SQLException ex, int codigo, String catalogo) {
        assertThat((Throwable) ex).isNotNull();
        assertThat(ex.getSQLState()).isEqualTo("23000");
        // MySQL devuelve en este entorno 1216/1217 a la cuenta limitada;
        // también se aceptan las variantes que incluyen el detalle (1452/1451).
        assertThat(ex.getErrorCode()).isIn(codigo, codigo == 1452 ? 1216 : 1217);
        assertThat(ex.getMessage()).isNotBlank();
    }
    private static String puente(String c) { return "plantilla_alcance_" + c; }
    private static String columna(String c) { return c.equals("servicios") ? "servicio_id" : "producto_id"; }
    private void asociar(String c, long p, long id) throws Exception { ejecutar("INSERT INTO " + puente(c) + " (plantilla_id," + columna(c) + ") VALUES (?,?)", p, id); }
    private long plantilla() throws Exception { return insertar("INSERT INTO plantillas_alcance (nombre,texto) VALUES ('Ensayo de integridad','Texto de prueba')"); }
    private long concepto(String c) throws Exception {
        return insertar(c.equals("servicios")
                ? "INSERT INTO servicios (nombre,precio_referencial,activo,tipo) VALUES ('Ensayo de integridad',10,1,'SERVICIO')"
                : "INSERT INTO productos (nombre,precio_referencial,activo) VALUES ('Ensayo de integridad',10,1)");
    }
    private long insertar(String sql) throws Exception {
        try (var s=db.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS)) {
            s.executeUpdate();
            try (var r=s.getGeneratedKeys()) { r.next(); return r.getLong(1); }
        }
    }
    private int ejecutar(String sql, long... valores) throws SQLException {
        try (var s=db.prepareStatement(sql)) {
            for(int i=0;i<valores.length;i++) s.setLong(i+1,valores[i]);
            return s.executeUpdate();
        }
    }
    private long numero(String sql) throws SQLException { try(var s=db.createStatement();var r=s.executeQuery(sql)){r.next();return r.getLong(1);} }
    private String texto(String sql) throws SQLException { try(var s=db.createStatement();var r=s.executeQuery(sql)){r.next();return r.getString(1);} }
}
