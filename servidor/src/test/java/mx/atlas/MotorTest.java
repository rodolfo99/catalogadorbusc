package mx.atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class MotorTest {
  private final List<Libro> libros =
      List.of(
          libro(1, "Python"),
          libro(2, "Aprendizaje automático"),
          libro(3, "Python y aprendizaje"),
          libro(4, "Java"),
          libro(5, "Historia"));

  private static Libro libro(int id, String titulo) {
    return new Libro(id, titulo, "", "", 2024, 120, "", "");
  }

  @Test
  void personalExcluyePrestadosYDesempataPorId() {
    var perfil = Motor.personal(libros, Set.of(1, 2), Map.of(1, 0.98, 3, 0.85, 4, 0.85, 5, 0.12));
    assertEquals("embeddings", perfil.metodo());
    assertEquals(List.of(3, 4, 5), perfil.paraTi().stream().map(Motor.Sugerencia::libro).toList());
    assertEquals(0.85, perfil.paraTi().getFirst().puntaje());
  }

  @Test
  void personalIndependienteDeVotosYPopularidad() {
    var perfil = Motor.personal(libros, Set.of(1, 2), Map.of());
    var a = new Motor.Panel(perfil, List.of(), List.of());
    var b =
        new Motor.Panel(
            perfil,
            List.of(new Motor.Comunitaria(4, 100, 85.3)),
            List.of(new Motor.Popular(5, 1234)));
    assertEquals(a.paraTi(), b.paraTi());
    assertEquals(List.of(3), b.paraTi().stream().map(Motor.Sugerencia::libro).toList());
    assertEquals(2, b.titulos());
  }

  @Test
  void centroDeDosVectoresOrtogonales() {
    var libros =
        List.of(libro(1, "Bosque"), libro(2, "Costa"), libro(3, "Bosque Costa"), libro(4, "Costa"));
    var valores = new Tfidf(libros).similitudesPerfil(Set.of(1, 2));
    assertEquals(1 / Math.sqrt(2), valores.get(4), 1e-9);
    assertTrue(valores.get(3) > valores.get(4));
  }

  @Test
  void incompletoUsaSoloTexto() {
    var p = Motor.personal(libros, Set.of(1), Map.of(5, 1.0));
    assertEquals("tfidf", p.metodo());
    assertEquals(List.of(3), p.paraTi().stream().map(Motor.Sugerencia::libro).toList());
  }

  @Test
  void sinHistorialSoloHayTopGlobal() {
    var p =
        new Motor.Panel(
            Motor.personal(libros, Set.of(), Map.of()),
            List.of(),
            List.of(new Motor.Popular(5, 7)));
    assertTrue(p.paraTi().isEmpty());
    assertTrue(p.comunidad().isEmpty());
    assertEquals(7, p.populares().getFirst().prestamos());
    assertEquals("sin_historial", p.metodo());
  }

  @Test
  void unTituloDevueltoYRepetidoCuentaUnaVez() {
    var hoy = Instant.now();
    var historial =
        Motor.historial(
            List.of(
                new Biblioteca.Prestamo(1, 1, hoy, hoy),
                new Biblioteca.Prestamo(2, 1, hoy, null),
                new Biblioteca.Prestamo(3, 2, hoy, hoy)));
    assertEquals(Set.of(1, 2), historial);
  }

  @Test
  void busquedaSinAcentos() {
    assertEquals(List.of(2), Tfidf.buscar(libros, "  AUTOMATICO aprendizaje "));
  }

  @Test
  void laFichaNoSeRecomiendaASiMisma() {
    var ids = Motor.similares(libros, 1, Map.of(1, 1.0, 3, 0.7));
    assertEquals(List.of(3), ids);
  }
}
