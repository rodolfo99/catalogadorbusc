"""Comprueba la carga progresiva en Chromium con la biblioteca de demostración."""
import argparse
from playwright.sync_api import expect, sync_playwright


def comprobar(pagina, url):
    consultas = []
    errores = []
    pagina.on('request', lambda r: consultas.append(r.url.split('/api/')[1]) if '/api/' in r.url else None)
    pagina.on('pageerror', lambda error: errores.append(str(error)))
    pagina.goto(url)
    filas = pagina.locator('.por-prestamo h2')
    boton = pagina.locator('.mas-prestamos button')
    avance = pagina.locator('#avance-prestamos')
    expect(pagina.locator('.fila').first).to_be_visible()
    assert not any('por-prestamo' in r or 'historial' in r for r in consultas)

    def cambiar(nombre, id_lector):
        # El cálculo de referencia se pide desde el test, fuera de Angular.
        datos = pagina.request.get(f'{url}/api/lectores/{id_lector}').json()
        titulos = {l['id']: l['titulo'] for l in datos['libros']}
        pagina.get_by_role('button', name='Cambiar lector').click()
        pagina.get_by_role('button', name=nombre, exact=True).click()
        expect(pagina.locator('.elegir b')).to_have_text(nombre)
        for _ in range(40):
            pagina.evaluate('window.scrollTo(0,document.body.scrollHeight)')
            pagina.wait_for_timeout(100)
            if pagina.locator('.proxima').count() == 0:
                break
        expect(pagina.locator('.proxima, .aviso')).to_have_count(0)
        return [f"Porque viste «{titulos[f['origen']]}»" for f in datos['recomendaciones']['porPrestamo']]

    iniciales = cambiar('Sofía', 2)
    total = len(iniciales)
    assert total >= 5, 'Usa la biblioteca de demostración con los cinco préstamos de Sofía.'
    visibles = 2
    expect(filas).to_have_text(iniciales[:visibles])
    assert consultas.count('lectores/2/por-prestamo?limite=2') == 1
    while visibles < total:
        expect(avance).to_have_text(f'{visibles} de {total} filas')
        expect(boton).to_have_accessible_name('Mostrar más')
        expect(pagina.locator('.por-prestamo + .mas-prestamos')).to_have_count(1)
        peticiones = len(consultas)
        with pagina.expect_response(lambda r: '/lectores/2/por-prestamo?' in r.url) as respuesta:
            boton.press('Enter')
        assert len(respuesta.value.json()['filas']) == min(2, total - visibles)
        expect(filas.nth(visibles)).to_be_focused()
        visibles = min(visibles + 2, total)
        expect(filas).to_have_text(iniciales[:visibles])
        nuevas = [r for r in consultas[peticiones:] if r != 'estado']
        assert len(nuevas) == 1 and 'cursor=' in nuevas[0], nuevas

    expect(avance).to_have_text(f'{total} de {total} filas')
    expect(boton).to_have_accessible_name('Mostrar menos')
    antes = consultas.count('lectores/2/por-prestamo?limite=2')
    boton.click()
    expect(filas).to_have_text(iniciales[:2])
    expect(boton).to_have_accessible_name('Mostrar más')
    assert consultas.count('lectores/2/por-prestamo?limite=2') == antes

    boton.click()
    expect(filas).to_have_count(4)
    otro = cambiar('Rodolfo', 1)
    expect(filas).to_have_text(otro[:2])
    invitado = cambiar('Invitado', 4)
    expect(filas).to_have_count(min(2, len(invitado)))
    expect(boton).to_have_count(int(len(invitado) > 2))
    assert not any(r in ('lectores/1','lectores/2','lectores/4') for r in consultas)
    pagina.get_by_role('button', name='Búsquedas recientes').click()
    expect(pagina.locator('.recientes')).to_be_visible()
    assert 'lectores/4/historial' in consultas
    assert not errores, errores


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--url', default='http://127.0.0.1:8088')
    parser.add_argument('--chromium', help='Ruta opcional a un ejecutable local de Chromium')
    args = parser.parse_args()
    with sync_playwright() as playwright:
        navegador = playwright.chromium.launch(executable_path=args.chromium)
        for ancho in (1440, 390):
            pagina = navegador.new_page(viewport={'width': ancho, 'height': 850})
            comprobar(pagina, args.url.rstrip('/'))
            pagina.close()
            print(f'OK · paginación en servidor, orden, foco y cambio de perfil a {ancho} px')
        navegador.close()
