export interface Libro {
  id: number;
  titulo: string;
  autor: string;
  genero: string;
  anio: number;
  paginas: number;
  temas: string;
  resumen: string;
}
export interface Prestamo {
  id: number;
  libro: number;
  inicio: string;
  devolucion: string | null;
}
export interface Estado {
  modelo: string;
  fase: string;
  listos: number;
  total: number;
  dimensiones: number;
}
export interface Sugerencia {
  libro: number;
  puntaje: number;
  origen: number;
  tfidf: number;
  semantica: number | null;
  contenido: number;
  vecinos: number;
  votos: number;
  colaborativo: number;
  popularidad: number;
}
export interface Datos {
  lectores: { id: number; nombre: string }[];
  libros: Libro[];
  prestamos: Prestamo[];
  guardados: number[];
  recomendaciones: { paraTi: Sugerencia[]; comunidad: number[]; populares: number[] };
  similares: number[];
  estado: Estado;
}
export interface Resultado {
  libros: number[];
  semantica: boolean;
  aviso: string;
}
export interface Fila {
  nombre: string;
  ids: number[];
  icono: 'destello' | 'leer' | 'comunidad' | 'tendencia';
}
export type Seccion = 'Inicio' | 'Explorar' | 'Mi lista' | 'Mis préstamos';
