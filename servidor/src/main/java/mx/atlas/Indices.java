package mx.atlas;

import java.util.LinkedHashMap;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Indices {
  private final JdbcClient sql;

  Indices(JdbcClient sql) {
    this.sql = sql;
  }

  record Version(long catalogo, long tfidf, long vectores, long prestamos, long busquedas) {}

  Version version() {
    return sql.sql(
            """
            SELECT max(valor) FILTER (WHERE clave='catalogo') AS catalogo,
              max(valor) FILTER (WHERE clave='tfidf') AS tfidf,
              max(valor) FILTER (WHERE clave='vectores') AS vectores,
              max(valor) FILTER (WHERE clave='prestamos') AS prestamos,
              max(valor) FILTER (WHERE clave='busquedas') AS busquedas
            FROM revisiones
            """)
        .query(Version.class)
        .single();
  }

  // El bloqueo solo se toma al cambiar el catálogo. Una segunda petición que
  // espera al constructor vuelve a comprobar la revisión antes de reconstruir.
  @Scheduled(initialDelay = 100, fixedDelay = 30000)
  @Transactional
  public Version preparar() {
    Version v = version();
    if (v.tfidf() == v.catalogo()) return v;
    sql.sql("SELECT valor FROM revisiones WHERE clave='tfidf' FOR UPDATE")
        .query(Long.class)
        .single();
    v = version();
    if (v.tfidf() != v.catalogo()) {
      sql.sql("REFRESH MATERIALIZED VIEW pesos_tfidf").update();
      sql.sql("ANALYZE pesos_tfidf").update();
      sql.sql("UPDATE revisiones SET valor=? WHERE clave='tfidf'").param(v.catalogo()).update();
    }
    return version();
  }

  // Solo páginas pequeñas e inmutables, sin fichas ni textos de búsqueda.
  // El trabajo en PostgreSQL se hace fuera del bloqueo de la caché.
  static final class Cache<K, V> {
    private final LinkedHashMap<K, V> valores = new LinkedHashMap<>(16, 0.75f, true);
    private final int maximo;

    Cache(int maximo) {
      this.maximo = maximo;
    }

    V obtener(K clave, Supplier<V> consulta) {
      synchronized (valores) {
        var v = valores.get(clave);
        if (v != null) return v;
      }
      V nuevo = consulta.get();
      synchronized (valores) {
        valores.put(clave, nuevo);
        if (valores.size() > maximo) valores.pollFirstEntry();
      }
      return nuevo;
    }
  }
}
