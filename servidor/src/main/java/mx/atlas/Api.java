package mx.atlas;

import java.util.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class Api {
  private final Biblioteca biblioteca;
  private final Ollama ollama;

  Api(Biblioteca biblioteca, Ollama ollama) {
    this.biblioteca = biblioteca;
    this.ollama = ollama;
  }

  record Pagina(
      List<Biblioteca.Lector> lectores,
      List<Libro> libros,
      List<Biblioteca.Prestamo> prestamos,
      List<Integer> guardados,
      Motor.Panel recomendaciones,
      Ollama.Estado estado) {}

  record Busqueda(List<Integer> libros, boolean semantica, String aviso) {}

  @GetMapping("/estado")
  Ollama.Estado estado() {
    return ollama.estado();
  }

  @GetMapping("/lectores/{id}")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  Pagina inicio(@PathVariable int id) {
    var lectores = biblioteca.lectores();
    if (lectores.stream().noneMatch(l -> l.id() == id))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var libros = biblioteca.libros();
    var prestamos = biblioteca.prestamos(id);
    var mios = Motor.historial(prestamos);
    var estado = ollama.estado();
    var perfil = perfilPersonal(libros, mios, estado);
    var porPrestamo =
        Motor.porPrestamo(
            libros,
            prestamos,
            mios,
            estado.listo() ? biblioteca.similitudesPorLibro(mios, estado.modelo()) : Map.of());
    return new Pagina(
        lectores,
        libros,
        prestamos,
        biblioteca.guardados(id),
        new Motor.Panel(
            perfil, biblioteca.comunidad(id, mios), biblioteca.populares(), porPrestamo),
        estado);
  }

  private Motor.Perfil perfilPersonal(List<Libro> libros, Set<Integer> mios, Ollama.Estado estado) {
    return Motor.personal(
        libros,
        mios,
        estado.listo() ? biblioteca.similitudesPerfil(mios, estado.modelo()) : Map.of());
  }

  // Para clientes que solo necesitan la selección personal, sin calcular las otras filas.
  @GetMapping("/lectores/{id}/para-ti")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  Motor.Perfil personal(@PathVariable int id) {
    var mios = biblioteca.titulosPrestados(id);
    return perfilPersonal(biblioteca.libros(), mios, ollama.estado());
  }

  @GetMapping("/libros/{id}/similares")
  List<Integer> similares(@PathVariable int id) {
    var libros = biblioteca.libros();
    if (libros.stream().noneMatch(l -> l.id() == id))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var estado = ollama.estado();
    return Motor.similares(
        libros,
        id,
        estado.listo() ? biblioteca.similitudesPerfil(Set.of(id), estado.modelo()) : Map.of());
  }

  @GetMapping("/buscar")
  Busqueda buscar(@RequestParam String q, @RequestParam(defaultValue = "false") boolean semantica) {
    if (q.isBlank() || q.length() > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    if (semantica) {
      try {
        return new Busqueda(ollama.buscar(q), true, "");
      } catch (org.springframework.web.client.RestClientException | IllegalStateException ex) {
        return new Busqueda(
            Tfidf.buscar(biblioteca.libros(), q),
            false,
            "La búsqueda semántica no está disponible. Mostramos coincidencias de texto.");
      }
    }
    return new Busqueda(Tfidf.buscar(biblioteca.libros(), q), false, "");
  }

  @PostMapping("/lectores/{lector}/prestamos/{libro}")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Long> prestar(@PathVariable int lector, @PathVariable int libro) {
    return Map.of("id", biblioteca.prestar(lector, libro));
  }

  @PatchMapping("/lectores/{lector}/prestamos/{prestamo}/devolucion")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void devolver(@PathVariable int lector, @PathVariable long prestamo) {
    biblioteca.devolver(lector, prestamo);
  }

  @PutMapping("/lectores/{lector}/guardados/{libro}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void guardar(@PathVariable int lector, @PathVariable int libro) {
    biblioteca.guardar(lector, libro, true);
  }

  @DeleteMapping("/lectores/{lector}/guardados/{libro}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void quitar(@PathVariable int lector, @PathVariable int libro) {
    biblioteca.guardar(lector, libro, false);
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Map<String, String>> error(ResponseStatusException e) {
    String mensaje =
        e.getReason() == null ? "No se encontró el recurso solicitado." : e.getReason();
    return ResponseEntity.status(e.getStatusCode()).body(Map.of("mensaje", mensaje));
  }
}
