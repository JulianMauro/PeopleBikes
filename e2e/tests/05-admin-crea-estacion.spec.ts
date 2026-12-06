import { test, expect } from './helpers/fixtures';
import type { Locator } from '@playwright/test';
import { ADMIN } from './helpers/api';
import { literal, sufijoUnico } from './helpers/datos';
import { iniciarSesion } from './helpers/ui';

/**
 * Campo del modal por su label, como lo encuentra un lector de pantalla.
 *
 * Al escribir este escenario, el componente Field dibujaba el <label> sin asociarlo al
 * input y getByLabel no los encontraba (defecto D-14). Ya corregido en Field.tsx:
 * si este test vuelve a fallar en getByLabel, el formulario perdio la accesibilidad.
 */
function campo(dialogo: Locator, etiqueta: string): Locator {
	return dialogo.getByLabel(etiqueta, { exact: false });
}

test.describe('Un admin crea una estación', () => {
	test('desde el panel de administración, la estación nueva aparece en el listado', async ({ page, adminApi }) => {
		const nombre = `E2E Estación ${sufijoUnico()}`;
		const direccion = 'Av. de Mayo 575, CABA';

		await test.step('el admin entra al panel y va a "Estaciones"', async () => {
			await iniciarSesion(page, ADMIN);
			await expect(page).toHaveURL(/\/admin$/);
			await expect(page.getByRole('heading', { name: 'Panel de administración' })).toBeVisible();

			await page.getByRole('navigation', { name: 'Secciones del panel' }).getByRole('link', { name: /^Estaciones/ }).click();
			await expect(page).toHaveURL(/\/admin\/estaciones$/);
			await expect(page.getByRole('heading', { name: 'Estaciones', exact: true })).toBeVisible();
		});

		await test.step('completa el alta en el modal "Nueva estación"', async () => {
			await page.getByRole('button', { name: '+ Nueva estación' }).click();
			const dialogo = page.getByRole('dialog', { name: 'Nueva estación' });
			await expect(dialogo).toBeVisible();

			await campo(dialogo, 'Nombre').fill(nombre);
			await campo(dialogo, 'Dirección').fill(direccion);
			await campo(dialogo, 'Capacidad').fill('6');
			await dialogo.getByRole('button', { name: 'Crear estación' }).click();

			await expect(dialogo).toBeHidden();
		});

		await test.step('la estación aparece en el listado con sus datos', async () => {
			const fila = page.getByRole('button', { name: literal(nombre) });
			await expect(fila).toBeVisible();
			await expect(fila).toContainText(direccion);
			await expect(fila).toContainText('6 anclajes máx.');
		});

		await test.step('y quedó guardada en el servidor, activa', async () => {
			const creadas = (await adminApi.listarEstaciones()).filter((e) => e.nombre === nombre);
			expect(creadas).toEqual([expect.objectContaining({ nombre, direccion, capacidad: 6, activa: true })]);
			adminApi.alTerminar('desactivar la estacion creada', () => adminApi.desactivarEstacion(creadas[0].id));
		});
	});
});
