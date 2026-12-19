package mx.atlas;

import java.util.*;

// Todas las puntuaciones pertenecen al catálogo de demostración. No son probabilidades.
final class Motor {
  record Sugerencia(
      int libro,
      double puntaje,
      int origen,
      double tfidf,
      Double semantica,
      double contenido,
      int vecinos,
      double votos,
      double colaborativo,
      int popularidad) {}

  record Panel(List<Sugerencia> paraTi, List<Integer> comunidad, List<Integer> populares) {}

  record Afinidad(int origen, double texto, Double semantica, double valor) {}

  private final List<Libro> libros;
  private final Tfidf tfidf;
  private final Map<Integer, Map<Integer, Double>> vectores;

  Motor(List<Libro> libros, Map<Integer, Map<Integer, Double>> vectores) {
    this.libros = libros;
    this.vectores = vectores;
    tfidf = new Tfidf(libros);
  }

  // Coseno de dos vectores binarios: coincidencias / raíz del producto de tamaños.
  static double coseno(Set<Integer> a, Set<Integer> b) {
    if (a.isEmpty() || b.isEmpty()) return 0;
    return a.stream().filter(b::contains).count() / Math.sqrt((double) a.size() * b.size());
  }

  private Afinidad comparar(int origen, int candidato) {
    double palabras = tfidf.coseno(origen, candidato);
    Double sem = vectores.getOrDefault(origen, Map.of()).get(candidato);
    double valor = sem == null ? palabras : 0.35 * palabras + 0.65 * Math.max(0, sem);
    return new Afinidad(origen, palabras, sem, valor);
  }

  List<Integer> similares(int origen, Set<Integer> excluir) {
    return libros.stream()
        .filter(l -> l.id() != origen && !excluir.contains(l.id()))
        .map(l -> Map.entry(l.id(), comparar(origen, l.id()).valor()))
        .filter(e -> e.getValue() > 0)
        .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed())
        .map(Map.Entry::getKey)
        .limit(12)
        .toList();
  }

  Panel recomendar(int lector, Map<Integer, Set<Integer>> historiales) {
    Set<Integer> mios = historiales.getOrDefault(lector, Set.of());
    Map<Integer, Double> votos = new HashMap<>();
    Map<Integer, Integer> vecinos = new HashMap<>(), popularidad = new HashMap<>();
    for (var otro : historiales.entrySet()) {
      if (otro.getKey() == lector) continue;
      double peso = coseno(mios, otro.getValue());
      for (int id : otro.getValue()) {
        if (mios.contains(id)) continue;
        popularidad.merge(id, 1, Integer::sum);
        if (peso > 0) {
          votos.merge(id, peso, Double::sum);
          vecinos.merge(id, 1, Integer::sum);
        }
      }
    }

    // Escalamos por el mayor voto acumulado para combinar señales de distinta escala.
    double max = votos.values().stream().mapToDouble(x -> x).max().orElse(0);
    var sugerencias = new ArrayList<Sugerencia>();
    for (var libro : libros) {
      int id = libro.id();
      if (mios.contains(id)) continue;
      var mejor =
          mios.stream()
              .map(o -> comparar(o, id))
              .max(Comparator.comparingDouble(Afinidad::valor))
              .orElse(new Afinidad(0, 0, null, 0));
      double suma = votos.getOrDefault(id, 0.0), col = max == 0 ? 0 : suma / max;
      int pop = popularidad.getOrDefault(id, 0);
      double total =
          mios.isEmpty() ? pop : max == 0 ? mejor.valor() : 0.55 * col + 0.45 * mejor.valor();
      if (total > 0)
        sugerencias.add(
            new Sugerencia(
                id,
                total,
                mejor.origen(),
                mejor.texto(),
                mejor.semantica(),
                mejor.valor(),
                vecinos.getOrDefault(id, 0),
                suma,
                col,
                pop));
    }
    sugerencias.sort(
        Comparator.comparingDouble(Sugerencia::puntaje)
            .reversed()
            .thenComparingInt(Sugerencia::libro));

    List<Integer> comunidad =
        sugerencias.stream()
            .filter(s -> s.vecinos() > 0)
            .sorted(Comparator.comparingDouble(Sugerencia::votos).reversed())
            .map(Sugerencia::libro)
            .toList();
    List<Integer> populares =
        popularidad.entrySet().stream()
            .sorted(
                Map.Entry.<Integer, Integer>comparingByValue()
                    .reversed()
                    .thenComparing(Map.Entry.comparingByKey()))
            .map(Map.Entry::getKey)
            .toList();
    return new Panel(sugerencias, comunidad, populares);
  }
}
