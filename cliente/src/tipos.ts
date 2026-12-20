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
}
export interface PorPrestamo {
  prestamo: number;
  origen: number;
  inicio: string;
  sugerencias: Sugerencia[];
}
export interface Comunitaria {
  libro: number;
  vecinos: number;
  votos: number;
}
export interface Popular {
  libro: number;
  prestamos: number;
}
export interface Datos {
  lectores: { id: number; nombre: string }[];
  libros: Libro[];
  prestamos: Prestamo[];
  guardados: number[];
  recomendaciones: {
    paraTi: Sugerencia[];
    metodo: 'embeddings' | 'tfidf' | 'sin_historial';
    titulos: number;
    comunidad: Comunitaria[];
    populares: Popular[];
    porPrestamo: PorPrestamo[];
  };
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
  descripcion: string;
  icono: 'destello' | 'comunidad' | 'tendencia' | 'vista';
  porPrestamo?: PorPrestamo;
}
export type Seccion = 'Inicio' | 'Explorar' | 'Mi lista' | 'Mis préstamos';
