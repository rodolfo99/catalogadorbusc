import {
  Component,
  afterNextRender,
  inject,
  Injector,
  computed,
  signal,
  ElementRef,
  ViewChild,
  viewChildren,
  HostListener,
  OnDestroy,
} from "@angular/core";
import { DecimalPipe, DatePipe, NgTemplateOutlet } from "@angular/common";
import { Icono } from "./icono";
import {
  Datos,
  Estado,
  Fila,
  Libro,
  Prestamo,
  PorPrestamo,
  Resultado,
  Seccion,
} from "./tipos";

async function api<T>(
  ruta: string,
  method = "GET",
  signal?: AbortSignal,
  datos?: object,
): Promise<T> {
  const r = await fetch("/api" + ruta, {
    method,
    signal,
    cache: "no-store",
    headers: datos ? { "Content-Type": "application/json" } : undefined,
    body: datos ? JSON.stringify(datos) : undefined,
  });
  if (!r.ok) {
    const error = await r.json().catch(() => ({}));
    throw new Error(
      error.mensaje || "No se pudo completar la operación. Inténtalo de nuevo.",
    );
  }
  return r.status === 204 ? (undefined as T) : r.json();
}

@Component({
  selector: "lumina-app",
  imports: [Icono, DecimalPipe, DatePipe, NgTemplateOutlet],
  templateUrl: "./app.html",
})
export class App implements OnDestroy {
  @ViewChild("entrada") entrada?: ElementRef<HTMLInputElement>;
  @ViewChild("dialogo") dialogo?: ElementRef<HTMLDialogElement>;
  private readonly injector = inject(Injector);
  private readonly bandas = viewChildren<ElementRef<HTMLElement>>("banda");
  private readonly titulosFila =
    viewChildren<ElementRef<HTMLElement>>("tituloFila");
  readonly secciones: Seccion[] = [
    "Inicio",
    "Explorar",
    "Mi lista",
    "Mis préstamos",
  ];
  readonly destacados = [1, 2, 3];
  readonly seccion = signal<Seccion>("Inicio");
  readonly portada = signal(1);
  readonly lector = signal(1);
  readonly datos = signal<Datos | null>(null);
  readonly motor = signal<Estado | null>(null);
  readonly perfil = signal(false);
  readonly genero = signal("Todos");
  readonly consulta = signal("");
  readonly buscando = signal(false);
  readonly semantica = signal(false);
  readonly historialAbierto = signal(false);
  readonly confirmarBorrado = signal(false);
  readonly resultados = signal<Resultado | null>(null);
  readonly fila = signal<Fila | null>(null);
  readonly mensaje = signal("");
  readonly error = signal("");
  readonly ocupado = signal(false);
  readonly cambiando = signal(false);
  readonly ficha = signal<Libro | null>(null);
  readonly afines = signal<number[]>([]);
  readonly pasoPrestamos = 2;
  private readonly limitePrestamos = signal(this.pasoPrestamos);
  readonly filasPrestamo = computed(() => {
    const filas = this.datos()?.recomendaciones.porPrestamo ?? [];
    const visibles = filas.slice(0, this.limitePrestamos());
    return {
      visibles,
      total: filas.length,
      hayMas: visibles.length < filas.length,
    };
  });
  private readonly desdePrestamo = signal<PorPrestamo | null>(null);
  private readonly fechaPrestamo = new Intl.DateTimeFormat("es-MX", {
    dateStyle: "long",
  });
  readonly modoHistorial = signal(false);
  readonly nombre = computed(
    () =>
      this.datos()?.lectores.find((l) => l.id === this.lector())?.nombre ?? "",
  );
  readonly activos = computed(
    () => this.datos()?.prestamos.filter((p) => !p.devolucion) ?? [],
  );
  readonly enInicio = computed(
    () =>
      this.seccion() === "Inicio" && !this.consulta().trim() && !this.fila(),
  );
  readonly generos = computed(() => [
    "Todos",
    ...Array.from(new Set(this.datos()?.libros.map((l) => l.genero))).sort(),
  ]);
  readonly porId = computed(
    () => new Map(this.datos()?.libros.map((l) => [l.id, l])),
  );
  readonly referencias = computed(() => {
    const ids = new Set(
      this.datos()?.busquedas.recientes.map((b) => b.referencia),
    );
    return [...ids]
      .filter((id): id is number => id != null)
      .map((id) => "«" + this.libro(id).titulo + "»");
  });
  readonly recomendacion = computed(() => {
    const r = this.datos()?.recomendaciones,
      id = this.ficha()?.id;
    if (!r || !id) return null;
    const propia = r.paraTi.find((x) => x.libro === id);
    const comunidad = r.comunidad.find((x) => x.libro === id);
    const indice = r.populares.findIndex((x) => x.libro === id);
    const popular = r.populares[indice];
    const fila = this.desdePrestamo();
    const sugerencia = fila?.sugerencias.find((x) => x.libro === id);
    const motivo =
      fila && sugerencia
        ? {
            titulo: this.libro(fila.origen).titulo,
            puntaje: sugerencia.puntaje,
          }
        : null;
    const b = this.datos()!.busquedas;
    const busqueda = b.sugerencias.find((x) => x.libro === id);
    const posicion = b.masBuscados.findIndex((x) => x.libro === id);
    const buscado = b.masBuscados[posicion];
    return propia || comunidad || popular || motivo || busqueda || buscado
      ? {
          propia,
          comunidad,
          popular,
          puesto: indice + 1,
          motivo,
          busqueda,
          buscado,
          ranking: posicion + 1,
        }
      : null;
  });
  readonly filas = computed(() => {
    const r = this.datos()?.recomendaciones;
    if (!r) return [];
    const historial =
      r.titulos === 1
        ? "el título que pediste prestado"
        : "los " + r.titulos + " títulos que pediste prestados";
    // Cada fila conserva su orden aunque un libro destaque por varios motivos.
    const filas: Fila[] = [
      {
        nombre: "Para ti, " + this.nombre(),
        descripcion: "Según el contenido de " + historial + ".",
        icono: "destello",
        ids: r.paraTi.map((x) => x.libro),
      },
      {
        nombre: "Lectores con gustos similares",
        descripcion:
          "Otros libros que pidieron quienes tienen títulos en común contigo.",
        icono: "comunidad",
        ids: r.comunidad.map((x) => x.libro),
      },
      {
        nombre: "Los más prestados",
        descripcion: r.titulos
          ? "En toda la biblioteca. Cada préstamo cuenta, incluso si se repite el título."
          : "Pide un libro para ver sugerencias basadas en tus préstamos.",
        icono: "tendencia",
        ids: r.populares.map((x) => x.libro),
      },
    ];
    const busquedas = this.datos()!.busquedas;
    const referencias = this.referencias();
    filas.push(
      {
        nombre: "Según tus búsquedas",
        descripcion:
          "Por tu interés en " +
          referencias.slice(0, 2).join(" y ") +
          (referencias.length > 2 ? ", entre otros títulos." : "."),
        icono: "buscar",
        ids: busquedas.sugerencias.map((x) => x.libro),
      },
      {
        nombre: "Los más buscados",
        descripcion:
          "Los títulos más buscados por los lectores de la biblioteca.",
        icono: "popular",
        ids: busquedas.masBuscados.map((x) => x.libro),
      },
    );
    for (const fila of this.filasPrestamo().visibles) {
      const origen = this.libro(fila.origen);
      filas.push({
        nombre: "Porque viste «" + origen.titulo + "»",
        descripcion:
          "Por tu préstamo del " +
          this.fechaPrestamo.format(new Date(fila.inicio)) +
          " · " +
          origen.genero,
        icono: "vista",
        porPrestamo: fila,
        ids: fila.sugerencias.map((x) => x.libro),
      });
    }
    return filas.filter((f) => f.ids.length);
  });
  readonly seleccion = computed(() => {
    const d = this.datos();
    if (!d) return [];
    if (this.fila()) return this.fila()!.ids;
    if (this.seccion() === "Mi lista" && !this.consulta().trim())
      return d.guardados;
    const ids = this.consulta().trim()
      ? (this.resultados()?.libros ?? [])
      : d.libros.map((l) => l.id);
    return ids.filter(
      (id) =>
        this.genero() === "Todos" || this.libro(id).genero === this.genero(),
    );
  });
  private carga = 0;
  private modificado = 0;
  private espera?: number;
  private notificacion?: number;
  private controlador?: AbortController;
  private resultadoElegido = false;
  private vigilancia = window.setInterval(() => this.comprobar(), 5500);

  constructor() {
    try {
      const id = Number(localStorage.getItem("lumina.lector"));
      if (Number.isSafeInteger(id) && id > 0) this.lector.set(id);
    } catch {
      /* La sesión también funciona sin almacenamiento local. */
    }
    void this.cargar();
  }
  ngOnDestroy() {
    clearInterval(this.vigilancia);
    clearTimeout(this.espera);
    clearTimeout(this.notificacion);
    this.controlador?.abort();
  }
  libro(id: number): Libro {
    return this.porId().get(id)!;
  }
  activo(id: number): Prestamo | undefined {
    return this.activos().find((p) => p.libro === id);
  }
  guardado(id: number) {
    return !!this.datos()?.guardados.includes(id);
  }
  async cargar() {
    if (this.cambiando()) return;
    const version = ++this.carga;
    try {
      const d = await api<Datos>("/lectores/" + this.lector());
      if (version !== this.carga) return;
      this.datos.set(d);
      this.motor.set(d.estado);
      this.error.set("");
      const actual = this.fila();
      if (actual)
        this.fila.set(
          this.filas().find((f) => f.icono === actual.icono) ?? null,
        );
    } catch {
      if (version !== this.carga) return;
      if (!this.datos() && this.lector() !== 1) {
        this.lector.set(1);
        void this.cargar();
        return;
      }
      this.error.set(
        "No pudimos cargar la biblioteca. Comprueba la conexión con el servidor.",
      );
    }
  }
  async comprobar() {
    if (document.hidden || !this.datos() || this.ocupado()) return;
    try {
      const estado = await api<Estado>("/estado");
      if (this.ocupado()) return;
      if (estado.fase !== this.datos()?.estado.fase) {
        await this.cargar();
        if (this.ficha()) this.cargarAfines(this.ficha()!.id);
      } else this.motor.set(estado);
    } catch {
      /* Los datos ya visibles se conservan si falla una consulta de estado. */
    }
  }
  // Hasta recibir la nueva página se conserva el perfil completo anterior.
  async cambiarPerfil(id: number) {
    this.perfil.set(false);
    this.cerrarHistorial();
    if (this.ocupado() || this.lector() === id) return;
    this.ocupado.set(true);
    this.cambiando.set(true);
    ++this.carga;
    this.mensaje.set("");
    try {
      const pagina = await api<Datos>("/lectores/" + id);
      this.cerrar();
      if (!this.enInicio()) this.ir("Inicio");
      this.limitePrestamos.set(this.pasoPrestamos);
      this.lector.set(id);
      this.datos.set(pagina);
      this.motor.set(pagina.estado);
      this.error.set("");
      // El navegador puede alinear la fila con la portada anterior al reordenar las tarjetas.
      // Espera a que las nuevas portadas estén en el DOM antes de volver a la primera.
      afterNextRender(
        () => {
          for (const banda of this.bandas()) {
            banda.nativeElement.scrollTo({ left: 0, behavior: "instant" });
          }
        },
        { injector: this.injector },
      );
      try {
        localStorage.setItem("lumina.lector", String(id));
      } catch {
        this.notificar("El navegador no permite recordar el perfil.");
      }
    } catch {
      this.notificar(
        "No se pudo cambiar de usuario. Sigue activo el perfil de " +
          this.nombre() +
          ".",
      );
    } finally {
      this.cambiando.set(false);
      this.ocupado.set(false);
    }
  }

  ir(seccion: Seccion) {
    this.limpiar();
    this.perfil.set(false);
    this.fila.set(null);
    this.seccion.set(seccion);
    this.modoHistorial.set(false);
    this.genero.set("Todos");
    window.scrollTo(0, 0);
  }
  alternarPrestamos() {
    const { visibles, total, hayMas } = this.filasPrestamo();
    if (!hayMas) {
      this.limitePrestamos.set(this.pasoPrestamos);
      return;
    }
    // El botón se desplaza al final. Retomar la lectura en la primera fila nueva.
    const primeraNueva = this.filas().length;
    this.limitePrestamos.set(
      Math.min(total, visibles.length + this.pasoPrestamos),
    );
    afterNextRender(
      () => {
        const titulo = this.titulosFila()[primeraNueva]?.nativeElement;
        titulo?.focus({ preventScroll: true });
        titulo?.scrollIntoView({ block: "start" });
      },
      { injector: this.injector },
    );
  }
  mostrarFila(f: Fila) {
    this.fila.set(f);
    window.scrollTo(0, 0);
  }
  desplazar(div: HTMLElement, sentido: number) {
    const fin = div.scrollWidth - div.clientWidth;
    const salto = div.clientWidth * 0.85 * sentido;
    const left =
      sentido > 0 && div.scrollLeft >= fin - 3
        ? 0
        : sentido < 0 && div.scrollLeft < 3
          ? fin
          : div.scrollLeft + salto;
    div.scrollTo({ left, behavior: "smooth" });
  }
  cambiarPortada(salto: number) {
    this.portada.set(((this.portada() - 1 + salto + 3) % 3) + 1);
  }
  abrirHistorial() {
    if (!this.consulta().trim()) {
      this.perfil.set(false);
      this.historialAbierto.set(true);
    }
  }
  cerrarHistorial() {
    this.historialAbierto.set(false);
    this.confirmarBorrado.set(false);
  }
  borrarHistorial() {
    this.cerrarHistorial();
    return this.modificar(
      "/busquedas",
      "DELETE",
      "Se borró el historial de búsquedas de " + this.nombre() + ".",
    );
  }
  limpiar() {
    this.cerrarHistorial();
    this.resultadoElegido = false;
    clearTimeout(this.espera);
    this.controlador?.abort();
    this.consulta.set("");
    this.buscando.set(false);
    this.resultados.set(null);
    this.semantica.set(false);
    this.genero.set("Todos");
  }
  buscar(texto: string, semantica = false, confirmar = true) {
    if (this.cambiando()) return;
    this.limpiar();
    this.fila.set(null);
    this.consulta.set(texto);
    this.perfil.set(false);
    if (!texto.trim()) return;
    window.scrollTo(0, 0);
    this.semantica.set(semantica);
    this.buscando.set(true);
    const lector = this.lector();
    const control = (this.controlador = new AbortController());
    this.espera = window.setTimeout(
      async () => {
        try {
          // La vista previa se cancela al escribir de nuevo. Una consulta confirmada
          // conserva el lector original aunque el usuario abandone los resultados.
          const resultado = await api<Resultado>(
            confirmar ? "/lectores/" + lector + "/busquedas" : "/buscar",
            "POST",
            confirmar ? undefined : control.signal,
            { texto: texto.trim(), semantica },
          );
          if (!control.signal.aborted && lector === this.lector()) {
            this.resultados.set(resultado);
            this.semantica.set(resultado.semantica);
          }
          if (confirmar && lector === this.lector()) void this.cargar();
        } catch (error) {
          if (!control.signal.aborted)
            this.resultados.set({
              libros: [],
              semantica: false,
              aviso:
                error instanceof Error
                  ? error.message
                  : "No se pudo completar la búsqueda.",
            });
        } finally {
          if (!control.signal.aborted) this.buscando.set(false);
        }
      },
      confirmar ? 0 : 220,
    );
  }

  private async elegirResultado(resultado: Resultado, id: number) {
    const lector = this.lector();
    const ruta = "/lectores/" + lector + "/busquedas";
    this.resultadoElegido = true;
    try {
      if (resultado.idBusqueda) {
        await api(ruta + "/" + resultado.idBusqueda + "/libros/" + id, "PUT");
      } else {
        const guardado = await api<Resultado>(ruta, "POST", undefined, {
          texto: this.consulta().trim(),
          semantica: false,
          libro: id,
        });
        if (this.resultados() === resultado) this.resultados.set(guardado);
      }
      if (lector === this.lector()) await this.cargar();
    } catch {
      if (this.resultados() === resultado) {
        this.resultadoElegido = false;
        this.notificar("No pudimos guardar la búsqueda.");
      }
    }
  }

  ver(id: number, fila?: PorPrestamo) {
    const resultado = this.resultados();
    if (
      !this.dialogo?.nativeElement.open &&
      !this.resultadoElegido &&
      resultado?.libros.includes(id)
    )
      void this.elegirResultado(resultado, id);
    this.desdePrestamo.set(fila ?? null);
    this.ficha.set(this.libro(id));
    this.abrir();
    this.cargarAfines(id);
  }
  private cargarAfines(id: number) {
    this.afines.set([]);
    const v = ++this.modificado;
    api<number[]>("/libros/" + id + "/similares")
      .then((ids) => {
        if (v === this.modificado) this.afines.set(ids);
      })
      .catch(() => {
        if (v === this.modificado) this.afines.set([]);
      });
  }
  ayuda() {
    this.ficha.set(null);
    this.abrir();
  }
  abrir() {
    this.perfil.set(false);
    const dialog = this.dialogo!.nativeElement;
    if (!dialog.open) dialog.showModal();
    dialog.scrollTop = 0;
  }
  cerrar() {
    this.dialogo?.nativeElement.close();
  }
  notificar(texto: string) {
    clearTimeout(this.notificacion);
    this.mensaje.set(texto);
    this.notificacion = window.setTimeout(() => this.mensaje.set(""), 3300);
  }
  private async modificar(ruta: string, metodo: string, mensaje: string) {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    try {
      await api("/lectores/" + this.lector() + ruta, metodo);
      await this.cargar();
      this.notificar(mensaje);
    } catch (e) {
      await this.cargar();
      this.notificar(
        e instanceof Error ? e.message : "No se guardaron los cambios.",
      );
    } finally {
      this.ocupado.set(false);
    }
  }
  prestar(id: number) {
    const p = this.activo(id);
    if (p) return this.devolver(p);
    return this.modificar(
      "/prestamos/" + id,
      "POST",
      "Préstamo registrado. Actualizamos tus recomendaciones.",
    );
  }
  devolver(p: Prestamo) {
    return this.modificar(
      "/prestamos/" + p.id + "/devolucion",
      "PATCH",
      "Libro devuelto. Se conserva en tu historial.",
    );
  }
  guardar(id: number) {
    const esta = this.guardado(id);
    return this.modificar(
      "/guardados/" + id,
      esta ? "DELETE" : "PUT",
      esta ? "Eliminado de Mi lista." : "Guardado en Mi lista.",
    );
  }
  @HostListener("document:click", ["$event"])
  fuera(e: Event) {
    if (!(e.target as HTMLElement)?.closest(".perfil")) this.perfil.set(false);
    if (!(e.target as HTMLElement)?.closest(".buscar")) this.cerrarHistorial();
  }
  @HostListener("document:keydown", ["$event"])
  teclas(e: KeyboardEvent) {
    if (this.dialogo?.nativeElement.open) return;
    if (e.key === "Escape") {
      if (this.historialAbierto()) this.cerrarHistorial();
      else if (this.perfil()) this.perfil.set(false);
      else this.limpiar();
    }
    if (
      e.key === "/" &&
      !(e.target instanceof HTMLInputElement) &&
      !e.ctrlKey &&
      !e.metaKey
    ) {
      e.preventDefault();
      this.entrada?.nativeElement.focus();
    }
  }
}
