"""Comprueba los servicios a través del mismo puerto que usa Angular. Sin paquetes externos."""
import argparse
import json
from urllib.request import urlopen, Request
from urllib.error import HTTPError

parser = argparse.ArgumentParser()
parser.add_argument('--url', default='http://127.0.0.1:8088')
parser.add_argument('--ollama', action='store_true', help='Requiere índice completo y prueba una consulta por significado')
parser.add_argument('--cpu', action='store_true', help='Prueba Ollama y comprueba que el modelo use solo CPU')
parser.add_argument('--url-ollama', default='http://127.0.0.1:11435', help='Dirección de Ollama para la prueba de CPU')
parser.add_argument('--prestamo', action='store_true', help='Registra y devuelve un libro. Deja historial en Invitado')
args = parser.parse_args()


def api(ruta, metodo='GET', esperado=200):
    req = Request(args.url.rstrip('/') + '/api/' + ruta, method=metodo)
    try:
        with urlopen(req, timeout=70) as r:
            codigo, body = r.status, r.read()
    except HTTPError as e:
        codigo, body = e.code, e.read()
    assert codigo == esperado, (ruta, codigo, body[:300])
    return json.loads(body) if body else None


estado = api('estado')
print('Motor', estado)
datos = api('lectores/1')
assert len(datos['libros']) == 32 and len(datos['lectores']) == 4
assert {l['id'] for l in datos['lectores']} == {1, 2, 3, 4}
titulos = {l['id']: l['titulo'] for l in datos['libros']}
for lector in datos['lectores']:
    pagina = api(f"lectores/{lector['id']}")
    leidos = {p['libro'] for p in pagina['prestamos']}
    sugerencias = pagina['recomendaciones']
    ids = [s['libro'] for s in sugerencias['paraTi']] if leidos else sugerencias['populares']
    assert leidos.isdisjoint(ids) and len(ids) == len(set(ids))
    assert set(ids) <= titulos.keys()
    print(lector['nombre'], '·', ', '.join(titulos[i] for i in ids[:3]) or 'Sin sugerencias pendientes')
assert 1 not in api('libros/1/similares')
assert 18 in api('buscar?q=aprendizaje%20automatico')['libros']
assert not api('buscar?q=zzzzzzz')['libros']
api('lectores/9999', esperado=404)
print('OK · catálogo, perfiles, similitud, búsqueda y exclusiones')

if args.ollama or args.cpu:
    assert estado['fase'] == 'listo' and estado['listos'] == estado['total'] == 32
    assert estado['dimensiones'] > 0
    r = api('buscar?q=machine%20learning&semantica=true')
    assert r['semantica'] and r['libros']
    print('OK · búsqueda semántica', r['libros'][:3])

if args.cpu:
    # La búsqueda anterior carga el modelo aunque los vectores ya estén en PostgreSQL.
    with urlopen(args.url_ollama.rstrip('/') + '/api/ps', timeout=15) as r:
        modelos = json.load(r)['models']
    nombres = {estado['modelo'], estado['modelo'] + ':latest'}
    cargado = next((m for m in modelos if m['name'] in nombres), None)
    assert cargado is not None, 'No se encontró el modelo activo en el puerto indicado'
    assert cargado.get('size_vram') == 0, 'El modelo usa memoria de GPU o no informa su uso'
    print('OK ·', cargado['name'], 'en CPU, 0 bytes de VRAM')

if args.prestamo:
    perfil = 'lectores/4'
    antes = api(perfil)
    usados = set(antes['guardados']) | {p['libro'] for p in antes['prestamos']}
    libro = next((l['id'] for l in antes['libros'] if l['id'] not in usados), None)
    if not libro:
        raise SystemExit('Invitado ya tiene todos los títulos en su lista o historial.')
    guardado = f'{perfil}/guardados/{libro}'
    api(guardado, 'PUT', 204)
    try:
        assert libro in api(perfil)['guardados']
    finally:
        api(guardado, 'DELETE', 204)
    ruta = f'{perfil}/prestamos/{libro}'
    numero = api(ruta, 'POST', 201)['id']
    try:
        api(ruta, 'POST', 409)
        api(f'lectores/2/prestamos/{numero}/devolucion', 'PATCH', 404)
        actual = api(perfil)
        assert any(p['id'] == numero and not p['devolucion'] for p in actual['prestamos'])
        assert all(s['libro'] != libro for s in actual['recomendaciones']['paraTi'])
    finally:
        api(f'{perfil}/prestamos/{numero}/devolucion', 'PATCH', 204)
    assert any(p['id'] == numero and p['devolucion'] for p in api(perfil)['prestamos'])
    print('OK · lista, préstamo, duplicado, devolución e historial')
