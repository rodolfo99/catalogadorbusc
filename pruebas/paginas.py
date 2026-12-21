"""Contrasta la API paginada con el cálculo completo de referencia, sin escrituras."""
import argparse
import json
import math
from urllib.error import HTTPError
from urllib.request import Request, urlopen

parser = argparse.ArgumentParser()
parser.add_argument('--url', default='http://127.0.0.1:8088')
args = parser.parse_args()


def api(ruta, datos=None, codigo=200):
    cuerpo = None if datos is None else json.dumps(datos).encode()
    req = Request(args.url.rstrip('/') + '/api/' + ruta, data=cuerpo,
                  headers={'Content-Type': 'application/json'})
    try:
        with urlopen(req, timeout=30) as r:
            assert r.status == codigo
            return json.load(r)
    except HTTPError as e:
        if codigo == 200 or e.code != codigo:
            raise


def iguales(actual, referencia):
    assert len(actual) == len(referencia), (actual, referencia)
    for x, y in zip(actual, referencia):
        assert x.keys() == y.keys()
        for clave, valor in y.items():
            if isinstance(valor, float):
                assert math.isclose(valor, x[clave], rel_tol=1e-12, abs_tol=1e-12), (x, y)
            elif isinstance(valor, list):
                iguales(x[clave], valor)
            else:
                assert valor == x[clave], (x, y)


def compactas(tarjetas):
    for t in tarjetas:
        assert set(t) - {'portada'} == {'id', 'titulo', 'genero', 'autor'}
        if 'portada' in t:
            assert t['portada'].startswith(f"portadas/{t['id'] % 256:02x}/{t['id']}.jpg?v=")


def estante(ruta, esperados, limite):
    items = []
    while True:
        p = api(f'{ruta}?desde={len(items)}')
        assert len(p['items']) <= limite
        compactas(p['libros'])
        assert {x['libro'] for x in p['items']} <= {l['id'] for l in p['libros']}
        items.extend(p['items'])
        if not p['hayMas']:
            break
        assert p['items'] and len(items) < len(esperados)
    iguales(items, esperados)


def comprobar(id_lector):
    ruta = f'lectores/{id_lector}'
    todo = api(ruta)
    inicio = api(ruta + '/inicio')
    assert len(inicio['libros']) == 3
    assert not {'prestamos', 'busquedas', 'recomendaciones'} & inicio.keys()
    activos = [p for p in todo['prestamos'] if p['devolucion'] is None]
    assert inicio['activos'] == [{'id': p['id'], 'libro': p['libro']} for p in activos]
    assert api(ruta + '/prestamos?activos=true')['items'] == activos[:24]
    assert inicio['cuenta']['movimientos'] == len(todo['prestamos'])
    assert inicio['guardados'] == todo['guardados']
    assert api(ruta + '/historial') == todo['busquedas']['recientes']
    rec = todo['recomendaciones']
    estante(ruta + '/para-ti/pagina', rec['paraTi'], 12)
    estante(ruta + '/comunidad', rec['comunidad'], 12)
    estante('populares', rec['populares'], 10)
    estante(ruta + '/por-busquedas', todo['busquedas']['sugerencias'], 12)
    estante('mas-buscados', todo['busquedas']['masBuscados'], 10)
    prestamos = []
    while True:
        p = api(ruta + '/prestamos?desde=' + str(len(prestamos)))
        compactas(p['libros'])
        prestamos.extend(p['items'])
        if not p['hayMas']:
            break
        assert len(p['items']) == 24 and len(prestamos) < len(todo['prestamos'])
    assert prestamos == todo['prestamos']
    filas, lotes = [], []
    cursor = ''
    while True:
        p = api(ruta + '/por-prestamo?limite=2' + cursor)
        compactas(p['libros'])
        assert p['total'] == len(rec['porPrestamo'])
        assert len(p['filas']) == min(2, p['total'] - len(filas))
        filas.extend(p['filas'])
        lotes.append(len(p['filas']))
        if len(filas) == p['total']:
            break
        assert p['cursor'] == filas[-1]['prestamo']
        cursor = '&cursor=' + str(p['cursor'])
    iguales(filas, rec['porPrestamo'])
    print('OK', id_lector, rec['metodo'], '· lotes', lotes, '· orden, puntuaciones y exclusiones')


for lector in range(1, 5):
    comprobar(lector)
api('lectores/1/por-prestamo?limite=3', codigo=400)
api('lectores/1/por-prestamo?cursor=-1', codigo=400)
api('lectores/1/por-prestamo?cursor=' + str(api('lectores/2/prestamos')['items'][0]['id']), codigo=400)
api('lectores/5/por-prestamo', codigo=404)
api('lectores/5/historial', codigo=404)
api('libros?desde=-1', codigo=400)
api('libros/999999', codigo=404)
assert api('libros/1')['resumen']
assert 18 in api('buscar', {'texto': 'AUTOMATICO aprendizaje'})['libros']
libros = []
while True:
    pagina = api('libros?desde=' + str(len(libros)))
    compactas(pagina['items'])
    libros.extend(l['id'] for l in pagina['items'])
    if not pagina['hayMas']:
        break
    assert len(pagina['items']) == 24
assert libros == [l['id'] for l in api('lectores/1')['libros']]
assert all(x['genero'] == 'Novela' for x in api('libros?genero=Novela')['items'])
print('OK · fichas, catálogo paginado, filtros, cursores y lectores ocultos')
