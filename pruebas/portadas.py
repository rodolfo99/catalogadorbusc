"""Verifica las portadas de una página desde el navegador HTTP, sin generar imágenes."""
import argparse
import json
from urllib.request import urlopen

parser = argparse.ArgumentParser()
parser.add_argument('--url', default='http://127.0.0.1:8088')
parser.add_argument('--desde', type=int, default=32)
args = parser.parse_args()
raiz = args.url.rstrip('/') + '/'


def leer(ruta):
    with urlopen(raiz + ruta, timeout=20) as respuesta:
        return json.load(respuesta)


imagenes = set()
for tarjeta in leer('api/libros?desde=' + str(args.desde))['items']:
    if 'portada' not in tarjeta:
        continue
    ficha = leer('api/libros/' + str(tarjeta['id']))
    ruta = tarjeta['portada']
    assert ficha['portada'] == ruta
    assert ruta.startswith(f"portadas/{tarjeta['id'] % 256:02x}/{tarjeta['id']}.jpg?v=")
    with urlopen(raiz + ruta, timeout=20) as foto:
        assert foto.headers.get_content_type() == 'image/jpeg'
        jpg = foto.read()
        assert jpg.startswith(b'\xff\xd8') and jpg.endswith(b'\xff\xd9')
        assert jpg not in imagenes, 'Hay portadas idénticas'
        imagenes.add(jpg)
assert imagenes, 'Genera primero alguna portada en esta página o elige otro valor de --desde'
print(f'OK · {len(imagenes)} archivos JPEG distintos, publicados en las tarjetas y las fichas')
