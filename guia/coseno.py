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

origen = int(sys.argv[1]) if len(sys.argv) > 1 else 1
if origen not in libros:
    raise SystemExit("Elige un ID del 1 al 32")
titulo, vector = libros[origen]
print(f"Libro de referencia · {titulo} · {len(vector)} dimensiones")
print("Primeras coordenadas", vector[:5])
similares = [(coseno(vector, otro), nombre) for i, (nombre, otro) in libros.items() if i != origen]
for similitud, nombre in sorted(similares, reverse=True)[:5]:
    print(f"{similitud:.4f}  {nombre}")
