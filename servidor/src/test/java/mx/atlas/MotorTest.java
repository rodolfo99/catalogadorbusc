package mx.atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class MotorTest {
  private final List<Libro> libros =
      List.of(
          libro(1, "Python"),
          libro(2, "Aprendizaje automático"),
          libro(3, "Redes neuronales"),
          libro(4, "Java"),
          libro(5, "Historia"));
  private final Motor motor = new Motor(libros, Map.of());

  private static Libro libro(int id, String titulo) {
    return new Libro(id, titulo, "", "", 2024, 120, "", "");
  }

  private final Map<Integer, Set<Integer>> matriz =
      Map.of(
          1,
          Set.of(1, 2),
          2,
          Set.of(1, 2, 3),
          3,
          Set.of(1, 2, 3),
          4,
          Set.of(1, 4),
          5,
          Set.of(4, 5));

  @Test
  void ejemploDelCurso() {
    var resultado = motor.recomendar(1, matriz);
    assertEquals(List.of(3, 4), resultado.comunidad());
    assertEquals(1.633, resultado.paraTi().getFirst().votos(), 0.0001);
    assertEquals(0.5, resultado.paraTi().get(1).votos(), 0.0001);
    assertTrue(resultado.paraTi().stream().noneMatch(s -> matriz.get(1).contains(s.libro())));
  }

  @Test
  void lectorSinHistorial() {
    var panel = motor.recomendar(77, matriz);
    assertEquals(1, panel.paraTi().getFirst().libro());
    assertEquals(4, panel.paraTi().getFirst().popularidad());
    assertTrue(panel.comunidad().isEmpty());
  }

  @Test
  void busquedaSinAcentos() {
    assertEquals(List.of(2), Tfidf.buscar(libros, "  AUTOMATICO aprendizaje "));
  }

  @Test
  void normalizacion() {
    var tf = new Tfidf(libros);
    assertEquals(1, tf.coseno(1, 1), 1e-9);
    assertEquals(0, tf.coseno(1, 2), 1e-9);
    assertEquals(0, Motor.coseno(Set.of(), Set.of(1)));
  }

  @Test
  void sinVecinosSeUsaElContenido() {
    var m = new Motor(libros, Map.of(1, Map.of(4, 0.9, 3, 0.6)));
    var panel = m.recomendar(1, Map.of(1, Set.of(1)));
    assertEquals(4, panel.paraTi().getFirst().libro());
    assertEquals(0.65 * 0.9, panel.paraTi().getFirst().puntaje(), 1e-8);
  }
}
