package mx.atlas;

import java.util.*;

// Las tres filas son independientes. Una similitud no representa una probabilidad.
final class Motor {
  record Sugerencia(int libro, double puntaje) {}

  record Comunitaria(int libro, long vecinos, double votos) {}

  record Popular(int libro, long prestamos) {}

  record Perfil(List<Sugerencia> paraTi, String metodo, int titulos) {}

  record Panel(
      List<Sugerencia> paraTi,
      String metodo,
      int titulos,
      List<Comunitaria> comunidad,
      List<Popular> populares) {
    Panel(Perfil perfil, List<Comunitaria> comunidad, List<Popular> populares) {
      this(perfil.paraTi(), perfil.metodo(), perfil.titulos(), comunidad, populares);
    }
  }

  static Set<Integer> historial(List<Biblioteca.Prestamo> prestamos) {
    var titulos = new TreeSet<Integer>();
    for (var p : prestamos) titulos.add(p.libro());
    return titulos;
  }

  // Esta función desconoce los votos de vecinos y la popularidad del catálogo.
  static Perfil personal(List<Libro> libros, Set<Integer> mios, Map<Integer, Double> semantica) {
    if (mios.isEmpty()) return new Perfil(List.of(), "sin_historial", 0);
    boolean completo =
        !semantica.isEmpty()
            && libros.stream()
                .filter(l -> !mios.contains(l.id()))
                .allMatch(l -> Double.isFinite(semantica.getOrDefault(l.id(), Double.NaN)));
    var cosenos = completo ? semantica : new Tfidf(libros).similitudesPerfil(mios);
    var candidatos =
        libros.stream()
            .filter(l -> !mios.contains(l.id()))
            .map(l -> new Sugerencia(l.id(), Math.min(1.0, cosenos.getOrDefault(l.id(), 0.0))))
            .filter(s -> s.puntaje() > 0)
            .sorted(
                Comparator.comparingDouble(Sugerencia::puntaje)
                    .reversed()
                    .thenComparingInt(Sugerencia::libro))
            .toList();
    return new Perfil(candidatos, completo ? "embeddings" : "tfidf", mios.size());
  }

  // La ficha compara dos libros sin usar el historial del lector.
  static List<Integer> similares(List<Libro> libros, int origen, Map<Integer, Double> semantica) {
    var texto = new Tfidf(libros);
    return libros.stream()
        .filter(l -> l.id() != origen)
        .map(
            l -> {
              double palabras = texto.coseno(origen, l.id());
              Double vector = semantica.get(l.id());
              double afinidad =
                  vector == null ? palabras : 0.35 * palabras + 0.65 * Math.max(0, vector);
              return new Sugerencia(l.id(), afinidad);
            })
        .filter(s -> s.puntaje() > 0)
        .sorted(
            Comparator.comparingDouble(Sugerencia::puntaje)
                .reversed()
                .thenComparingInt(Sugerencia::libro))
        .map(Sugerencia::libro)
        .limit(12)
        .toList();
  }
}
