import { test, expect } from './helpers/fixtures';
import { iniciarSesion, irA } from './helpers/ui';

test.describe('Sacar y devolver una bici', () => {
	test('un cliente con plan activo desbloquea una bici y la devuelve en otra estación', async ({
		page,
		adminApi,
		escenarioViaje,
	}) => {
		// Preparado por el fixture: bici anclada en "origen", "destino" con un anclaje libre,
		// y un cliente con el plan ya pagado.
		const { cliente, plan, bici, origen, anclajeOrigen, destino, anclajeDestino } = escenarioViaje;
		expect(bici, 'precondicion: la bici arranca anclada en la estacion de origen').toMatchObject({
			estado: 'DISPONIBLE',
			anclajeId: anclajeOrigen.id,
		});

		await iniciarSesion(page, cliente.credenciales);

		await test.step('desbloquea la bici con su código', async () => {
			await expect(page.getByRole('heading', { name: 'Desbloquear bici' })).toBeVisible();
			await page.getByLabel('Código de la bici').fill(bici.codigo);
			await page.getByRole('button', { name: 'Desbloquear', exact: true }).click();

			await expect(page.getByRole('heading', { name: 'Viaje en curso' })).toBeVisible();
			await expect(page.getByText(bici.codigo, { exact: true })).toBeVisible();
			await expect(page.getByText(`Tu plan incluye ${plan.tiempoPermitidoMinutos} min`)).toBeVisible();
		});

		await test.step('la devuelve en un anclaje libre de otra estación', async () => {
			// El nombre accesible de un <select> dentro de su <label> incluye la opcion elegida
			// ("Estación Elegí una estación"), por eso se ancla al comienzo.
			const estacion = page.getByRole('combobox', { name: /^Estación/ });
			const anclaje = page.getByRole('combobox', { name: /^Anclaje/ });

			// La opcion dice cuantos lugares libres tiene la estacion: destino tiene exactamente uno.
			await estacion.selectOption({ label: `${destino.nombre} — 1 lugar libre` });
			await anclaje.selectOption({ label: `#${anclajeDestino.numero}` });
			await page.getByRole('button', { name: 'Devolver bici' }).click();

			await expect(page.getByText(/^Bici devuelta\. Viaje de \d+ min\.$/)).toBeVisible();
			// Sin viaje en curso, el inicio vuelve a ofrecer desbloquear.
			await expect(page.getByRole('heading', { name: 'Desbloquear bici' })).toBeVisible();
			await expect(page.getByRole('heading', { name: 'Viaje en curso' })).toHaveCount(0);
		});

		await test.step('el viaje aparece terminado en "Mi cuenta"', async () => {
			await irA(page, 'Mi cuenta');
			const viajes = page.getByRole('table', { name: /Historial de tus viajes/ });
			const fila = viajes.getByRole('row').filter({ hasText: bici.codigo });
			await expect(fila).toHaveCount(1);
			// Columnas: Bici | Inicio | Duración | Excedió. Un viaje abierto diria "en curso".
			const celdas = fila.getByRole('cell');
			await expect(celdas.nth(2)).toHaveText(/^\d+ min$/);
			await expect(celdas.nth(3)).toHaveText('no');
		});

		await test.step('y el servidor lo confirma: viaje cerrado y bici anclada en destino', async () => {
			const viajes = await cliente.viajes();
			expect(viajes).toHaveLength(1);
			expect(viajes[0]).toMatchObject({
				codigoBicicleta: bici.codigo,
				anclajeOrigenId: anclajeOrigen.id,
				anclajeDestinoId: anclajeDestino.id,
				excedioTiempo: false,
			});
			expect(viajes[0].fechaFin).not.toBeNull();

			expect(await adminApi.obtenerBicicleta(bici.id)).toMatchObject({
				estado: 'DISPONIBLE',
				anclajeId: anclajeDestino.id,
			});
			expect(await adminApi.listarAnclajes(destino.id)).toEqual([
				expect.objectContaining({ id: anclajeDestino.id, estado: 'OCUPADO' }),
			]);
			expect(await adminApi.listarAnclajes(origen.id)).toEqual([
				expect.objectContaining({ id: anclajeOrigen.id, estado: 'LIBRE' }),
			]);
		});
	});
});
