"""Comprueba los servicios a través del mismo puerto que usa Angular. Sin paquetes externos."""
import argparse
import json
import math
from urllib.request import urlopen, Request
from urllib.error import HTTPError

parser = argparse.ArgumentParser()
parser.add_argument('--url', default='http://127.0.0.1:8088')
parser.add_argument('--ollama', action='store_true', help='Requiere índice completo y prueba una consulta por significado')
parser.add_argument('--cpu', action='store_true', help='Prueba Ollama y comprueba que el modelo use solo CPU')
parser.add_argument('--url-ollama', default='http://127.0.0.1:11435', help='Dirección de Ollama para la prueba de CPU')
parser.add_argument('--prestamo', action='store_true', help='Registra y devuelve un libro. Deja historial en Invitado')
parser.add_argument('--busqueda', action='store_true', help='Confirma una búsqueda en Invitado y comprueba el contador. Deja historial')
parser.add_argument('--limite-busquedas', action='store_true',
                    help='Solo para pruebas con Invitado vacío. Registra once búsquedas y conserva las diez últimas')
args = parser.parse_args()


def api(ruta, metodo='GET', esperado=200, datos=None):
    req = Request(args.url.rstrip('/') + '/api/' + ruta, method=metodo)
    if datos is not None:
        req.data = json.dumps(datos).encode()
        req.add_header('Content-Type', 'application/json')
    try:
        with urlopen(req, timeout=70) as r:
            codigo, body = r.status, r.read()
    except HTTPError as e:
        codigo, body = e.code, e.read()
    assert codigo == esperado, (ruta, codigo, body[:300])
    return json.loads(body) if body else None


def comprobar_filas(pagina):
    movimientos = pagina['prestamos']
    prestados = {p['libro'] for p in movimientos}
    filas = pagina['recomendaciones']['porPrestamo']
    presentes = {f['prestamo'] for f in filas}
    # Con pocas coincidencias de vocabulario, algunas filas pueden quedar sin candidatos.
    assert [(f['prestamo'], f['origen'], f['inicio']) for f in filas] == [
        (p['id'], p['libro'], p['inicio']) for p in movimientos if p['id'] in presentes
    ]
    por_titulo = {}
    for fila in filas:
        sugerencias = fila['sugerencias']
        ids = [x['libro'] for x in sugerencias]
        assert 1 <= len(ids) == len(set(ids)) <= 12
        assert set(ids) <= titulos.keys() and prestados.isdisjoint(ids)
        assert all(0 < x['puntaje'] <= 1.0000001 for x in sugerencias)
        assert sugerencias == sorted(sugerencias, key=lambda x: (-x['puntaje'], x['libro']))
        assert por_titulo.setdefault(fila['origen'], sugerencias) == sugerencias
    print(' ', len(filas), 'filas por préstamo ·', max(0, len(filas) - 2), 'al desplegar')


def comprobar_busquedas(pagina):
    panel = pagina['busquedas']
    recientes = panel['recientes']
    assert len(recientes) <= panel['limite'] == 10
    assert recientes == sorted(recientes, key=lambda b: -b['id'])
    origenes = {b['referencia'] for b in recientes if b['referencia'] is not None}
    omitidos = {m['libro'] for m in pagina['prestamos']} | origenes
    sugerencias = panel['sugerencias']
    ids = [s['libro'] for s in sugerencias]
    assert len(ids) == len(set(ids)) <= 12 and omitidos.isdisjoint(ids)
    assert all(0 < s['puntaje'] <= 1 for s in sugerencias)
    assert sugerencias == sorted(sugerencias, key=lambda s: (-s['puntaje'], s['libro']))
    if not origenes:
        assert not sugerencias
    ranking = panel['masBuscados']
    assert ranking == datos['busquedas']['masBuscados']
    assert len(ranking) == len({b['libro'] for b in ranking}) <= 10
    assert ranking == sorted(ranking, key=lambda b: (-b['cantidad'], b['libro']))
    assert all(set(b) == {'libro', 'cantidad'} and b['cantidad'] > 0 for b in ranking)
    print(' ', len(recientes), 'consultas recientes ·', len(ids), 'sugerencias por búsqueda')


estado = api('estado')
print('Motor', estado)
datos = api('lectores/1')
assert len(datos['libros']) == 32 and len(datos['lectores']) == 4
assert {l['id'] for l in datos['lectores']} == {1, 2, 3, 4}
titulos = {l['id']: l['titulo'] for l in datos['libros']}
top = datos['recomendaciones']['populares']
assert len(top) <= 10 and all(x['prestamos'] > 0 for x in top)
assert top == sorted(top, key=lambda x: (-x['prestamos'], x['libro']))

for lector in datos['lectores']:
    ruta = f"lectores/{lector['id']}"
    pagina = api(ruta)
    leidos = {p['libro'] for p in pagina['prestamos']}
    rec = pagina['recomendaciones']
    assert rec['titulos'] == len(leidos) and rec['populares'] == top
    personal = api(ruta + '/para-ti')
    # Si justo terminó la indexación, repite la comparación con el nuevo método.
    if personal['metodo'] != rec['metodo']:
        rec = api(ruta)['recomendaciones']
    assert all(personal[k] == rec[k] for k in ('titulos', 'metodo'))
    assert len(personal['paraTi']) == len(rec['paraTi'])
    for actual, referencia in zip(personal['paraTi'], rec['paraTi']):
        assert actual['libro'] == referencia['libro']
        # PostgreSQL y Java pueden acumular los mismos productos en distinto orden.
        assert math.isclose(actual['puntaje'], referencia['puntaje'], rel_tol=1e-12, abs_tol=1e-12)
    if not leidos:
        assert rec['metodo'] == 'sin_historial' and not rec['paraTi'] and not rec['comunidad']
    elif args.ollama or args.cpu:
        assert rec['metodo'] == 'embeddings' or len(leidos) == len(titulos)
    assert all(0 < x['puntaje'] <= 1 for x in rec['paraTi'])
    assert all(0 < x['votos'] <= x['vecinos'] for x in rec['comunidad'])
    print(lector['nombre'], '·', rec['metodo'])
    comprobar_filas(pagina)
    comprobar_busquedas(pagina)
    for fila, valor in [('paraTi', 'puntaje'), ('comunidad', 'votos'), ('populares', 'prestamos')]:
        lista = rec[fila]
        ids = [x['libro'] for x in lista]
        assert len(ids) == len(set(ids)) and set(ids) <= titulos.keys()
        assert lista == sorted(lista, key=lambda x: (-x[valor], x['libro']))
        if fila != 'populares':
            assert leidos.isdisjoint(ids)
        print(' ', fila, '·', ', '.join(titulos[i] for i in ids[:3]) or 'Sin sugerencias')
assert 1 not in api('libros/1/similares')
assert 18 in api('buscar?q=aprendizaje%20automatico')['libros']
assert not api('buscar?q=zzzzzzz')['libros']
api('lectores/9999', esperado=404)
api('lectores/9999/para-ti', esperado=404)
api('lectores/5/para-ti', esperado=404)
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
    conteos = {x['libro']: x['prestamos'] for x in antes['recomendaciones']['populares']}
    libro = next((i for i in [*conteos, *titulos] if i not in usados), None)
    if not libro:
        raise SystemExit('Invitado ya tiene todos los títulos en su lista o historial.')
    otro = api('lectores/1')['recomendaciones']
    guardado = f'{perfil}/guardados/{libro}'
    api(guardado, 'PUT', 204)
    try:
        guardados = api(perfil)
        assert libro in guardados['guardados']
        if guardados['recomendaciones']['metodo'] == antes['recomendaciones']['metodo']:
            assert guardados['recomendaciones'] == antes['recomendaciones']
    finally:
        api(guardado, 'DELETE', 204)
    ruta = f'{perfil}/prestamos/{libro}'
    numero = api(ruta, 'POST', 201)['id']
    try:
        api(ruta, 'POST', 409)
        api(f'lectores/2/prestamos/{numero}/devolucion', 'PATCH', 404)
        actual = api(perfil)
        assert any(p['id'] == numero and not p['devolucion'] for p in actual['prestamos'])
        rec = actual['recomendaciones']
        comprobar_filas(actual)
        assert rec['titulos'] == antes['recomendaciones']['titulos'] + 1
        assert all(s['libro'] != libro for fila in ('paraTi', 'comunidad') for s in rec[fila])
        if libro in conteos:
            assert next(x['prestamos'] for x in rec['populares'] if x['libro'] == libro) == conteos[libro] + 1
        distinto = api('lectores/1')
        assert distinto['recomendaciones']['populares'] == rec['populares']
        if distinto['recomendaciones']['metodo'] == otro['metodo']:
            assert distinto['recomendaciones']['paraTi'] == otro['paraTi']
            assert distinto['recomendaciones']['porPrestamo'] == otro['porPrestamo']
    finally:
        api(f'{perfil}/prestamos/{numero}/devolucion', 'PATCH', 204)
    final = api(perfil)
    assert any(p['id'] == numero and p['devolucion'] for p in final['prestamos'])
    if final['recomendaciones']['metodo'] == rec['metodo']:
        assert final['recomendaciones'] == rec
    print('OK · lista, préstamo, duplicado, devolución e historial')


if args.limite_busquedas:
    perfil = 'lectores/4'
    historial = api(perfil)['busquedas']
    if historial['recientes']:
        raise SystemExit('Esta prueba requiere un Invitado sin búsquedas en una base de pruebas.')
    otro = api('lectores/1')['busquedas']['recientes']
    primero = historial['masBuscados'][0]
    libro = primero['libro']
    ruta = perfil + '/busquedas'
    inicial = api(ruta, 'POST', 201, {'texto': titulos[libro], 'libro': libro})['idBusqueda']
    ids = []
    for i in range(10):
        respuesta = api(ruta, 'POST', 201, {'texto': f'zzpruebasinresultados{i}'})
        assert not respuesta['libros']
        ids.append(respuesta['idBusqueda'])
    final = api(perfil)['busquedas']
    assert [b['id'] for b in final['recientes']] == ids[::-1]
    assert not final['sugerencias']
    assert final['masBuscados'][0] == {'libro': libro, 'cantidad': primero['cantidad'] + 1}
    assert api('lectores/1')['busquedas']['recientes'] == otro
    api(f'{ruta}/{inicial}/libros/{libro}', 'PUT', 404)
    print('OK · la búsqueda 11 elimina la primera, conserva el conteo y actualiza las referencias')


if args.busqueda:
    perfil = 'lectores/4'
    antes = api(perfil)
    otro = api('lectores/1')
    consulta = {'texto': 'Inteligencia artificial', 'semantica': False}
    previa = api('buscar', 'POST', datos=consulta)
    assert 9 in previa['libros'] and 'idBusqueda' not in previa
    assert api(perfil)['busquedas']['recientes'] == antes['busquedas']['recientes']
    resultado = api(perfil + '/busquedas', 'POST', 201, consulta)
    numero = resultado['idBusqueda']
    api(f'lectores/1/busquedas/{numero}/libros/9', 'PUT', 404)
    api(f'{perfil}/busquedas/{numero}/libros/9', 'PUT', 204)
    despues = api(perfil)
    ajeno = api('lectores/1')
    assert [r['id'] for r in despues['busquedas']['recientes']] == (
        [numero] + [r['id'] for r in antes['busquedas']['recientes'][:9]]
    )
    assert despues['busquedas']['recientes'][0]['libro'] == 9
    assert otro['busquedas']['recientes'] == ajeno['busquedas']['recientes']
    assert despues['busquedas']['masBuscados'] == ajeno['busquedas']['masBuscados']
    if antes['estado']['fase'] == despues['estado']['fase']:
        assert antes['recomendaciones'] == despues['recomendaciones']
        assert otro['busquedas']['sugerencias'] == ajeno['busquedas']['sugerencias']
    def total(pagina):
        return next((x['cantidad'] for x in pagina['busquedas']['masBuscados'] if x['libro'] == 9), None)
    if total(antes) is not None:
        assert total(despues) == total(antes) + 1
    print('OK · vista previa, confirmación, aislamiento y un solo conteo al abrir el título')
