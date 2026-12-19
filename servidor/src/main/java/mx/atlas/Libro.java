package mx.atlas;

public record Libro(
    int id,
    String titulo,
    String autor,
    String genero,
    int anio,
    int paginas,
    String temas,
    String resumen) {
  String contenido() {
    return titulo + ". " + genero + ". " + temas + ". " + resumen;
  }
}
