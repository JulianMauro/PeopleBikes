import { test, expect } from './helpers/fixtures';
import { literal, sufijoUnico } from './helpers/datos';
import { iniciarSesion, irA } from './helpers/ui';

test.describe('Contratar un plan y pagarlo en modo simulado', () => {
	test('un cliente contrata un plan, lo paga y queda con la suscripción activa', async ({ page, adminApi, cliente }) => {
		// Plan propio de esta corrida (nombre unico): no depende de los planes que ya existan.
		const plan = await adminApi.crearMembresia({ nombre: `E2E Plan ${sufijoUnico()}`, precio: 1500 });
		adminApi.alTerminar('desactivar el plan contratado', () => adminApi.desactivarMembresia(plan.id));

		await iniciarSesion(page, cliente.credenciales);

		await test.step('elige el plan en "Planes" y se genera el pago pendiente', async () => {
			await irA(page, 'Planes');
			await expect(page.getByRole('heading', { name: 'Planes y precios' })).toBeVisible();

			await page.getByRole('button', { name: `Contratar ${plan.nombre}` }).click();

			await expect(page.getByText(/Se generó el pago #\d+ por \$1500/)).toBeVisible();
			// Mientras el pago esta pendiente, el boton del plan pasa a ser "Pagar".
			await expect(page.getByRole('button', { name: `Pagar ${plan.nombre}` })).toBeVisible();
		});

		await test.step('va a pagarlo desde el aviso de pago pendiente', async () => {
			await page.getByRole('link', { name: 'Mi cuenta → Pagos' }).click();
			await expect(page.getByRole('heading', { name: 'Mi cuenta' })).toBeVisible();

			const pagos = page.getByRole('table', { name: 'Tus pagos, pendientes y confirmados' });
			const pagoPlan = pagos.getByRole('row').filter({ hasText: 'MEMBRESIA' });
			await expect(pagoPlan).toHaveCount(1);
			await expect(pagoPlan).toContainText('$1500');
			await expect(pagoPlan).toContainText('PENDIENTE');

			// Modo simulado (sin token de Mercado Pago): "Pagar" confirma el pago en el acto.
			await pagoPlan.getByRole('button', { name: 'Pagar', exact: true }).click();

			await expect(pagoPlan).toContainText('PAGADO');
			await expect(pagoPlan.getByRole('button', { name: 'Pagar', exact: true })).toHaveCount(0);
		});

		await test.step('la suscripción figura activa', async () => {
			await expect(page.getByText(/Tenés un plan vigente hasta/)).toBeVisible();
			const historial = page.getByRole('table', { name: /Historial de suscripciones/ });
			const fila = historial.getByRole('row').filter({ hasText: literal(plan.nombre) });
			await expect(fila).toHaveCount(1);
			await expect(fila.getByRole('cell').first()).toHaveText('Activo');
		});

		await test.step('y el servidor lo confirma', async () => {
			const pagosApi = await cliente.pagos();
			expect(pagosApi).toHaveLength(1);
			expect(pagosApi[0]).toMatchObject({ concepto: 'MEMBRESIA', membresiaId: plan.id, monto: 1500, estado: 'PAGADO' });
			expect(pagosApi[0].referenciaPasarela).toMatch(/^SIM-/);

			const suscripciones = await cliente.suscripciones();
			expect(suscripciones).toEqual([expect.objectContaining({ membresiaId: plan.id, estado: 'ACTIVA' })]);
		});
	});
});
