package mx.atlas;

import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
class Biblioteca {
  private final JdbcClient sql;
  private final JdbcTemplate jdbc;

  Biblioteca(JdbcClient sql, JdbcTemplate jdbc) {
    this.sql = sql;
    this.jdbc = jdbc;
  }

  record Lector(int id, String nombre) {}

  record Prestamo(long id, int libro, Instant inicio, Instant devolucion) {}

  List<Libro> libros() {
    return sql.sql(
            """
            SELECT id, titulo, autor, genero, anio, paginas, temas, resumen
            FROM libros ORDER BY id
            """)
        .query(Libro.class)
        .list();
  }

  List<Lector> lectores() {
    return sql.sql("SELECT id,nombre FROM lectores WHERE visible ORDER BY id")
        .query(Lector.class)
        .list();
  }

  void comprobar(int lector, int libro) {
    if (!sql.sql(
            """
            SELECT EXISTS(SELECT FROM lectores WHERE visible AND id=?)
               AND EXISTS(SELECT FROM libros WHERE id=?)
            """)
        .params(lector, libro)
        .query(Boolean.class)
        .single()) throw new ResponseStatusException(NOT_FOUND);
  }

  List<Prestamo> prestamos(int lector) {
    return sql.sql(
            """
            SELECT id,libro,inicio,devolucion FROM prestamos
            WHERE lector=? ORDER BY inicio DESC,id DESC
            """)
        .param(lector)
        .query(Prestamo.class)
        .list();
  }

  List<Integer> guardados(int lector) {
    return sql.sql("SELECT libro FROM guardados WHERE lector=? ORDER BY fecha DESC")
        .param(lector)
        .query(Integer.class)
        .list();
  }

  void guardar(int lector, int libro, boolean guardar) {
    comprobar(lector, libro);
    sql.sql(
            guardar
                ? "INSERT INTO guardados(lector,libro) VALUES (?,?) ON CONFLICT DO NOTHING"
                : "DELETE FROM guardados WHERE lector=? AND libro=?")
        .params(lector, libro)
        .update();
  }

  long prestar(int lector, int libro) {
    comprobar(lector, libro);
    return sql.sql(
            """
            INSERT INTO prestamos(lector,libro) VALUES (?,?)
            ON CONFLICT DO NOTHING RETURNING id
            """)
        .params(lector, libro)
        .query(Long.class)
        .optional()
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Ya tienes un préstamo activo de este libro."));
  }

  void devolver(int lector, long prestamo) {
    int n =
        sql.sql(
                """
                UPDATE prestamos SET devolucion=now()
                WHERE id=? AND lector=? AND devolucion IS NULL
                AND EXISTS (SELECT FROM lectores WHERE id=lector AND visible)
                """)
            .params(prestamo, lector)
            .update();
    if (n == 0) throw new ResponseStatusException(NOT_FOUND, "Préstamo activo no encontrado.");
  }

  // Matriz binaria dispersa: repetir un préstamo no suma otro voto.
  Map<Integer, Set<Integer>> historiales() {
    var mapa = new TreeMap<Integer, Set<Integer>>();
    jdbc.query(
        "SELECT DISTINCT lector,libro FROM prestamos",
        rs -> {
          mapa.computeIfAbsent(rs.getInt(1), k -> new TreeSet<>()).add(rs.getInt(2));
        });
    return mapa;
  }

  // Comparamos solo los registros de referencia con el catálogo.
  Map<Integer, Map<Integer, Double>> cosenos(Collection<Integer> referencias, String modelo) {
    var mapa = new HashMap<Integer, Map<Integer, Double>>();
    if (referencias.isEmpty()) return mapa;
    sql.sql(
            """
            SELECT r.id origen, c.id candidato, 1 - (r.embedding <=> c.embedding) sim
            FROM libros r JOIN libros c ON c.id<>r.id AND c.modelo=r.modelo
            WHERE r.id IN (:ids) AND r.modelo=:modelo
              AND r.embedding IS NOT NULL AND c.embedding IS NOT NULL
            """)
        .param("ids", referencias)
        .param("modelo", modelo)
        .query(
            rs -> {
              while (rs.next())
                mapa.computeIfAbsent(rs.getInt(1), k -> new HashMap<>())
                    .put(rs.getInt(2), rs.getDouble(3));
              return 0;
            });
    return mapa;
  }

  List<Integer> buscarVector(String vector, String modelo) {
    return sql.sql(
            """
            SELECT id FROM libros WHERE embedding IS NOT NULL AND modelo=?
            ORDER BY embedding <=> CAST(? AS vector), id LIMIT 12
            """)
        .params(modelo, vector)
        .query(Integer.class)
        .list();
  }
}
