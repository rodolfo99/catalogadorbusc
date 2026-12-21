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

  private final Busquedas busquedas;

  private final Catalogo catalogo;
  private final Recomendaciones recomendaciones;

  Api(
      Biblioteca biblioteca,
      Ollama ollama,
      Busquedas busquedas,
      Catalogo catalogo,
      Recomendaciones recomendaciones) {
    this.catalogo = catalogo;
    this.recomendaciones = recomendaciones;
    this.busquedas = busquedas;
    this.biblioteca = biblioteca;
    this.ollama = ollama;
  }

  record Pagina(
      List<Biblioteca.Lector> lectores,
      List<Libro> libros,
      List<Biblioteca.Prestamo> prestamos,
      List<Integer> guardados,
      Motor.Panel recomendaciones,
      Busquedas.Panel busquedas,
      Ollama.Estado estado) {}

  record Busqueda(
      List<Integer> libros,
      boolean semantica,
      String aviso,
      List<Catalogo.Tarjeta> tarjetas,
      boolean hayMas) {}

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
        busquedas.panel(id, libros, mios, estado),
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
  Motor.Perfil personal(@PathVariable int id) {
    biblioteca.comprobarLector(id);
    return recomendaciones.perfilCompleto(id, biblioteca.cuenta(id).titulos());
  }

  @GetMapping("/libros/{id}/similares")
  List<Integer> similares(@PathVariable int id) {
    catalogo.comprobarLibro(id);
    return recomendaciones.similares(recomendaciones.contexto(0), id).stream()
        .map(Motor.Sugerencia::libro)
        .toList();
  }

  record Consulta(String texto, boolean semantica, Integer libro, int desde, String genero) {}

  record Confirmada(
      long idBusqueda,
      List<Integer> libros,
      boolean semantica,
      String aviso,
      List<Catalogo.Tarjeta> tarjetas,
      boolean hayMas) {}

  private String validar(String texto) {
    if (texto == null || texto.length() > 200 || Tfidf.limpio(texto).isEmpty())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe un título, autor o tema.");
    return texto.strip().replaceAll("\\s+", " ");
  }

  // La vista previa, incluso al escribir con pausas, no guarda movimientos.
  @PostMapping("/buscar")
  Busqueda vistaPrevia(@RequestBody Consulta consulta) {
    return buscarPagina(
        validar(consulta.texto()), consulta.semantica(), consulta.desde(), consulta.genero());
  }

  @PostMapping("/lectores/{lector}/busquedas")
  @ResponseStatus(HttpStatus.CREATED)
  Confirmada confirmar(@PathVariable int lector, @RequestBody Consulta consulta) {
    biblioteca.comprobarLector(lector);
    var texto = validar(consulta.texto());
    var resultado = buscarPagina(texto, consulta.semantica(), 0, null);
    var id =
        busquedas.registrar(
            lector, texto, resultado.semantica(), resultado.libros(), consulta.libro());
    return new Confirmada(
        id,
        resultado.libros(),
        resultado.semantica(),
        resultado.aviso(),
        resultado.tarjetas(),
        resultado.hayMas());
  }

  @PutMapping("/lectores/{lector}/busquedas/{id}/libros/{libro}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void elegir(@PathVariable int lector, @PathVariable long id, @PathVariable int libro) {
    busquedas.elegir(lector, id, libro);
  }

  @DeleteMapping("/lectores/{lector}/busquedas")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void borrarBusquedas(@PathVariable int lector) {
    busquedas.borrar(lector);
  }

  @GetMapping("/buscar")
  Busqueda buscar(
      @RequestParam String q,
      @RequestParam(defaultValue = "false") boolean semantica,
      @RequestParam(defaultValue = "0") int desde,
      @RequestParam(required = false) String genero) {
    return buscarPagina(validar(q), semantica, desde, genero);
  }

  private Busqueda buscarPagina(String q, boolean semantica, int desde, String genero) {
    String aviso = "";
    if (semantica) {
      try {
        var ids = ollama.buscar(q);
        return new Busqueda(ids, true, "", catalogo.tarjetas(ids), false);
      } catch (org.springframework.web.client.RestClientException | IllegalStateException ex) {
        aviso = "La búsqueda semántica no está disponible. Mostramos coincidencias de texto.";
      }
    }
    var pagina = catalogo.buscar(q, genero, desde);
    return new Busqueda(
        pagina.items(), false, aviso, catalogo.tarjetas(pagina.items()), pagina.hayMas());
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
