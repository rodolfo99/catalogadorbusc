package mx.atlas;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
class Ollama {
  record Estado(String modelo, String fase, int listos, int total, int dimensiones) {
    boolean listo() {
      return fase.equals("listo");
    }
  }

  private final Logger log = LoggerFactory.getLogger(Ollama.class);
  private final RestClient api;
  private final Biblioteca biblioteca;
  private final JdbcClient sql;
  final String modelo;
  private final boolean descargar;
  private volatile Estado estado;

  Ollama(
      @Value("${lumina.ollama}") String url,
      @Value("${lumina.modelo}") String modelo,
      @Value("${lumina.descargar}") boolean descargar,
      Biblioteca biblioteca,
      JdbcClient sql) {
    this.biblioteca = biblioteca;
    this.sql = sql;
    this.modelo = modelo;
    this.descargar = descargar;
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(3));
    factory.setReadTimeout(Duration.ofSeconds(45));
    api = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    estado = new Estado(modelo, "conectando", 0, 0, 0);
  }

  Estado estado() {
    return estado;
  }

  private String digest() {
    var json = api.get().uri("/api/tags").retrieve().body(JsonNode.class);
    for (var m : Objects.requireNonNull(json).path("models"))
      if (modelo.equals(m.path("name").asText())
          || (modelo + ":latest").equals(m.path("name").asText())) return m.path("digest").asText();
    return "";
  }

  private JsonNode vectores(List<String> textos) {
    var json =
        api.post()
            .uri("/api/embed")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("model", modelo, "input", textos))
            .retrieve()
            .body(JsonNode.class);
    var datos = Objects.requireNonNull(json).path("embeddings");
    if (datos.size() != textos.size() || datos.get(0).size() == 0)
      throw new IllegalStateException("Respuesta sin vectores");
    return datos;
  }

  List<Integer> buscar(String frase) {
    if (!estado.listo()) throw new IllegalStateException("El modelo se está preparando");
    return biblioteca.buscarVector(vectores(List.of(frase)).get(0).toString(), modelo);
  }

  // No bloquea el arranque. El modelo y las firmas sobreviven a los reinicios.
  @Scheduled(initialDelay = 1500, fixedDelay = 30000)
  void sincronizar() {
    try {
      var libros = biblioteca.libros();
      String version = digest();
      if (version.isBlank() && descargar) {
        estado = new Estado(modelo, "descargando", 0, libros.size(), 0);
        log.info("Descargando el modelo {} en el volumen de Ollama", modelo);
        var larga = new SimpleClientHttpRequestFactory();
        larga.setConnectTimeout(Duration.ofSeconds(5));
        larga.setReadTimeout(Duration.ofMinutes(30));
        api.mutate()
            .requestFactory(larga)
            .build()
            .post()
            .uri("/api/pull")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("model", modelo, "stream", false))
            .retrieve()
            .toBodilessEntity();
        version = digest();
      }
      if (version.isBlank()) throw new IllegalStateException("Modelo pendiente de descarga");
      indexar(libros, version);
    } catch (RuntimeException e) {
      estado =
          new Estado(modelo, "sin conexión", estado.listos(), estado.total(), estado.dimensiones());
      log.warn("Ollama no disponible. Reintento en 30 segundos. {}", e.getMessage());
    }
  }

  private void indexar(List<Libro> libros, String version) {
    var pendientes = new ArrayList<Libro>();
    var existentes = new HashMap<Integer, String>();
    int dimension =
        sql.sql(
                "SELECT id,firma,vector_dims(embedding) FROM libros WHERE modelo=? AND embedding IS"
                    + " NOT NULL")
            .param(modelo)
            .query(
                rs -> {
                  int d = 0;
                  while (rs.next()) {
                    existentes.put(rs.getInt(1), rs.getString(2));
                    d = rs.getInt(3);
                  }
                  return d;
                });
    for (var l : libros)
      if (!(version + "|" + l.contenido()).equals(existentes.get(l.id()))) pendientes.add(l);
    int n = libros.size() - pendientes.size();
    for (int i = 0; i < pendientes.size(); i += 4) {
      estado = new Estado(modelo, "indexando", n, libros.size(), dimension);
      var lote = pendientes.subList(i, Math.min(i + 4, pendientes.size()));
      var embeddings = vectores(lote.stream().map(Libro::contenido).toList());
      for (int j = 0; j < lote.size(); j++) {
        var l = lote.get(j);
        dimension = embeddings.get(j).size();
        sql.sql("UPDATE libros SET embedding=CAST(? AS vector), modelo=?, firma=? WHERE id=?")
            .params(embeddings.get(j).toString(), modelo, version + "|" + l.contenido(), l.id())
            .update();
        n++;
      }
    }
    estado = new Estado(modelo, "listo", n, libros.size(), dimension);
    if (!pendientes.isEmpty()) log.info("Índice completo: {} libros, {} dimensiones", n, dimension);
  }
}
