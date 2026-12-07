import type { Page } from '@playwright/test';
import { test, expect } from '../tests/helpers/fixtures';
import { ADMIN } from '../tests/helpers/api';
import { iniciarSesion } from '../tests/helpers/ui';

/**
 * Ninguna pantalla se tiene que poder desplazar a lo ancho: en un celular de 360 px, en una
 * tablet de 768 y en una notebook de 1280. Las tablas anchas pueden tener su propio
 * desplazamiento, pero la pagina entera no.
 */
const ANCHOS = [360, 768, 1280];
const PUBLICAS = ['/login', '/register'];
const CLIENTE = ['/', '/estaciones', '/mapa', '/planes', '/tickets', '/cuenta'];
const PANEL = ['/admin', '/admin/estaciones', '/admin/flota', '/admin/movimientos', '/admin/pagos', '/admin/usuarios', '/admin/reportes/operacion'];

async function sinDesbordeHorizontal(page: Page, ruta: string, ancho: number): Promise<void> {
	await page.goto(ruta);
	await page.waitForLoadState('networkidle');
	const medidas = await page.evaluate(() => ({
		pagina: document.documentElement.scrollWidth,
		ventana: window.innerWidth,
		// Lo que asoma fuera de la ventana y no queda recortado por un contenedor con scroll
		// (un position: absolute se recorta solo si su contenedor posicionado esta adentro del scroll).
		culpables: Array.from(document.querySelectorAll('body *'))
			.filter((el) => el.getBoundingClientRect().right > window.innerWidth + 1)
			.filter((el) => {
				// Un elemento en flujo lo recorta cualquier ancestro con overflow; uno absoluto, solo
				// los que estan en o por encima de su contenedor posicionado.
				let contenedorVisto = getComputedStyle(el).position !== 'absolute';
				for (let a = el.parentElement; a && a !== document.body; a = a.parentElement) {
					const estilo = getComputedStyle(a);
					const posicionado = estilo.position !== 'static';
					if (estilo.overflowX !== 'visible' && (contenedorVisto || posicionado)) return false;
					if (posicionado) contenedorVisto = true;
				}
				return true;
			})
			.slice(0, 3)
			.map((el) => `${el.tagName.toLowerCase()}.${String((el as HTMLElement).className)}`.slice(0, 80)),
	}));
	expect.soft(medidas.pagina, `${ruta} a ${ancho} px se desborda: ${medidas.culpables.join(' | ')}`).toBeLessThanOrEqual(medidas.ventana + 1);
}

for (const ancho of ANCHOS) {
	test.describe(`${ancho} px`, () => {
		test.use({ viewport: { width: ancho, height: 800 } });

		test('pantallas públicas', async ({ page }) => {
			for (const ruta of PUBLICAS) await sinDesbordeHorizontal(page, ruta, ancho);
		});

		test('pantallas del cliente', async ({ page, cliente }) => {
			await iniciarSesion(page, cliente.credenciales);
			for (const ruta of CLIENTE) await sinDesbordeHorizontal(page, ruta, ancho);
		});

		test('panel de administración', async ({ page }) => {
			await iniciarSesion(page, ADMIN);
			for (const ruta of PANEL) await sinDesbordeHorizontal(page, ruta, ancho);
		});
	});
}
