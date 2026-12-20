package mx.atlas;

import static org.springframework.http.HttpStatus.*;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Repository
class Busquedas {
  private static final int LIMITE = 10;

  record Reciente(
      long id, String texto, boolean semantica, Instant fecha, Integer libro, Integer referencia) {}

  record Buscado(int libro, long cantidad) {}

  record Panel(
      int limite,
      List<Reciente> recientes,
      List<Motor.Sugerencia> sugerencias,
      String metodo,
      List<Buscado> masBuscados) {}

  private final JdbcClient sql;
  private final Biblioteca biblioteca;

  Busquedas(JdbcClient sql, Biblioteca biblioteca) {
    this.sql = sql;
    this.biblioteca = biblioteca;
  }

  // Las búsquedas abiertas por tema solo participan en el ranking al elegir un resultado.
  static Integer objetivo(
      String texto, List<Integer> resultados, Integer elegido, List<Libro> libros) {
    if (elegido != null) {
      if (!resultados.contains(elegido)) throw new ResponseStatusException(BAD_REQUEST);
      return elegido;
    }
    if (resultados.size() == 1) return resultados.getFirst();
    var clave = Tfidf.limpio(texto);
    var exactos =
        libros.stream()
            .filter(l -> resultados.contains(l.id()) && Tfidf.limpio(l.titulo()).equals(clave))
            .map(Libro::id)
            .toList();
    return exactos.size() == 1 ? exactos.getFirst() : null;
  }

  // Serializa altas y borrados del mismo lector incluso si hay varias pestañas.
  private void bloquearLector(int lector) {
    sql.sql("SELECT id FROM lectores WHERE id=? AND visible FOR NO KEY UPDATE")
        .param(lector)
        .query(Integer.class)
        .optional()
        .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
  }

  @Transactional
  public long registrar(
      int lector, String texto, boolean semantica, List<Integer> resultados, Integer elegido) {
    var titulo = objetivo(texto, resultados, elegido, biblioteca.libros());
    var ids = resultados.stream().map(Object::toString).collect(Collectors.joining(",", "{", "}"));
    bloquearLector(lector);
    long id =
        sql.sql(
                """
                INSERT INTO busquedas (lector,texto,semantica,resultados,libro)
                VALUES (?, ?, ?, CAST(? AS integer[]), ?) RETURNING id
                """)
            .param(lector)
            .param(texto)
            .param(semantica)
            .param(ids)
            .param(titulo)
            .query(Long.class)
            .single();
    // El recorte y el incremento son atómicos. No se conserva ningún dato
    // individual de la consulta que sale de las diez más recientes.
    sql.sql(
            """
            WITH anteriores AS (
              DELETE FROM busquedas WHERE id IN (
                SELECT id FROM busquedas WHERE lector=? ORDER BY id DESC OFFSET ?
              ) RETURNING libro
            )
            INSERT INTO busquedas_acumuladas(libro,cantidad)
            SELECT libro, count(*) FROM anteriores WHERE libro IS NOT NULL GROUP BY libro
            ON CONFLICT (libro) DO UPDATE
              SET cantidad=busquedas_acumuladas.cantidad + excluded.cantidad
            """)
        .params(lector, LIMITE)
        .update();
    return id;
  }

  void elegir(int lector, long busqueda, int libro) {
    // Un resultado abierto después de confirmar no crea una búsqueda adicional.
    int filas =
        sql.sql(
                """
                UPDATE busquedas b SET libro=coalesce(b.libro, ?)
                WHERE b.id=? AND b.lector=? AND ?=ANY(b.resultados)
                  AND EXISTS (SELECT FROM lectores l WHERE l.id=b.lector AND l.visible)
                """)
            .params(libro, busqueda, lector, libro)
            .update();
    if (filas == 0) throw new ResponseStatusException(NOT_FOUND);
  }

  @Transactional
  public void borrar(int lector) {
    bloquearLector(lector);
    sql.sql("DELETE FROM busquedas WHERE lector=?").param(lector).update();
  }

  private List<Reciente> recientes(int lector) {
    return sql.sql(
            """
            SELECT id, texto, semantica, fecha, libro, coalesce(libro, resultados[1]) AS referencia
            FROM busquedas WHERE lector=? ORDER BY id DESC LIMIT ?
            """)
        .params(lector, LIMITE)
        .query(Reciente.class)
        .list();
  }

  private List<Buscado> masBuscados() {
    return sql.sql(
            """
            SELECT libro, cantidad FROM totales_busquedas ORDER BY cantidad DESC, libro LIMIT 10
            """)
        .query(Buscado.class)
        .list();
  }

  static Set<Integer> referencias(List<Reciente> recientes) {
    var ids = new TreeSet<Integer>();
    for (var b : recientes) if (b.referencia() != null) ids.add(b.referencia());
    return ids;
  }

  Panel panel(int lector, List<Libro> libros, Set<Integer> prestados, Ollama.Estado estado) {
    var historial = recientes(lector);
    var origenes = referencias(historial);
    var perfil =
        Motor.personal(
            libros,
            origenes,
            estado.listo() ? biblioteca.similitudesPerfil(origenes, estado.modelo()) : Map.of());
    var sugerencias =
        perfil.paraTi().stream().filter(x -> !prestados.contains(x.libro())).limit(12).toList();
    return new Panel(LIMITE, historial, sugerencias, perfil.metodo(), masBuscados());
  }
}
