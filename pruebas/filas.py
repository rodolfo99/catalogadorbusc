"""Verifica las filas «Porque viste» con Chromium y la biblioteca de demostración."""
import argparse
from playwright.sync_api import expect, sync_playwright


def comprobar(pagina, url):
    consultas = []
    pagina.on('request', lambda r: consultas.append(r.url) if '/api/lectores/' in r.url else None)
    pagina.goto(url)
    filas = pagina.locator('.por-prestamo h2')
    boton = pagina.locator('.mas-prestamos button')
    avance = pagina.locator('#avance-prestamos')

    def cambiar(nombre):
        pagina.get_by_role('button', name='Cambiar lector').click()
        with pagina.expect_response(lambda r: '/api/lectores/' in r.url) as respuesta:
            pagina.get_by_role('button', name=nombre, exact=True).click()
        datos = respuesta.value.json()
        titulos = {l['id']: l['titulo'] for l in datos['libros']}
        return [f"Porque viste «{titulos[f['origen']]}»" for f in datos['recomendaciones']['porPrestamo']]

    iniciales = cambiar('Sofía')
    total = len(iniciales)
    assert total >= 5, 'Usa la biblioteca de demostración con los cinco préstamos de Sofía.'
    peticiones = len(consultas)
    visibles = 2
    expect(filas).to_have_text(iniciales[:visibles])
    while visibles < total:
        expect(avance).to_have_text(f'{visibles} de {total} filas')
        expect(boton).to_have_accessible_name('Mostrar más')
        expect(pagina.locator('.por-prestamo + .mas-prestamos')).to_have_count(1)
        boton.press('Enter')
        expect(filas.nth(visibles)).to_be_focused()
        visibles = min(visibles + 2, total)
        expect(filas).to_have_text(iniciales[:visibles])

    expect(avance).to_have_text(f'{total} de {total} filas')
    expect(boton).to_have_accessible_name('Mostrar menos')
    boton.click()
    expect(filas).to_have_text(iniciales[:2])
    expect(boton).to_have_accessible_name('Mostrar más')
    assert len(consultas) == peticiones, 'Desplegar filas volvió a pedir los datos del lector.'

    boton.click()
    expect(filas).to_have_count(4)
    otro = cambiar('Rodolfo')
    expect(filas).to_have_text(otro[:2])
    invitado = cambiar('Invitado')
    expect(filas).to_have_count(min(2, len(invitado)))
    expect(boton).to_have_count(int(len(invitado) > 2))


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--url', default='http://127.0.0.1:8088')
    parser.add_argument('--chromium', help='Ruta opcional a un ejecutable local de Chromium')
    args = parser.parse_args()
    with sync_playwright() as playwright:
        navegador = playwright.chromium.launch(executable_path=args.chromium)
        for ancho in (1440, 390):
            pagina = navegador.new_page(viewport={'width': ancho, 'height': 850})
            comprobar(pagina, args.url)
            pagina.close()
            print(f'OK · filas progresivas, orden, foco y cambio de perfil a {ancho} px')
        navegador.close()
