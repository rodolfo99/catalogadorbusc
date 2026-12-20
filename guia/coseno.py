"""Compara los vectores exportados del catálogo. Solo necesita Python 3."""
import csv
import json
import math
import sys
from pathlib import Path


def coseno(a, b):
    if len(a) != len(b):
        raise ValueError("Los vectores deben compartir la misma dimensión")
    producto = sum(x * y for x, y in zip(a, b))
    norma_a = math.sqrt(sum(x ** 2 for x in a))
    norma_b = math.sqrt(sum(y ** 2 for y in b))
    return producto / (norma_a * norma_b) if norma_a and norma_b else 0.0


with Path(__file__).with_name("vectores.csv").open(encoding="utf-8") as f:
    libros = {int(r["id"]): (r["titulo"], json.loads(r["embedding"])) for r in csv.DictReader(f)}

# El orden y las repeticiones del historial no cambian el perfil.
try:
    ids = sorted({int(valor) for valor in sys.argv[1:]} or {1})
except ValueError:
    raise SystemExit("Indica los ID de los libros separados por espacios")
if not set(ids) <= libros.keys():
    raise SystemExit("Elige ID del 1 al 32")

vectores = [libros[i][1] for i in ids]
perfil = [sum(columna) / len(ids) for columna in zip(*vectores)]
print("Títulos del perfil ·", ", ".join(libros[i][0] for i in ids))
print("Primeras coordenadas del promedio", perfil[:5])
similares = [(coseno(perfil, otro), i, nombre) for i, (nombre, otro) in libros.items() if i not in ids]
for similitud, i, nombre in sorted(similares, key=lambda x: (-x[0], x[1]))[:5]:
    if similitud > 0:
        print(f"{similitud:.4f}  {nombre}")
