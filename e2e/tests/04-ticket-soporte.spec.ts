import { test, expect } from './helpers/fixtures';
import { ADMIN } from './helpers/api';
import { sufijoUnico } from './helpers/datos';
import { iniciarSesion, irA } from './helpers/ui';

test.describe('Abrir un ticket y que un admin lo tome', () => {
	test('un cliente reporta un problema y un admin, desde otra sesión, toma el ticket', async ({
		page,
		paginaAdmin,
		adminApi,
		cliente,
	}) => {
		// Motivo unico: identifica el ticket en las listas aunque haya otros abiertos.
		const motivo = `E2E ${sufijoUnico()}: la bici hace ruido en el freno delantero`;
		let ticketId = 0;

		await test.step('el cliente abre un ticket desde "Tickets"', async () => {
			await iniciarSesion(page, cliente.credenciales);
			await irA(page, 'Tickets');
			await expect(page.getByRole('heading', { name: 'Ayuda y tickets' })).toBeVisible();

			const formulario = page.locator('form').filter({ has: page.getByRole('heading', { name: 'Reportar un problema' }) });
			await formulario.getByLabel('Categoría').selectOption({ label: 'Bici con falla' });
			await formulario.getByLabel('¿Qué pasó?').fill(motivo);
			await formulario.getByRole('button', { name: 'Enviar ticket' }).click();

			// Primero lo que ve la persona: el ticket nuevo aparece en "Mis tickets".
			await expect(page.getByRole('listitem').filter({ hasText: motivo })).toBeVisible();
			const [ticket] = (await cliente.tickets()).filter((t) => t.motivo === motivo);
			expect(ticket, 'el ticket quedo guardado en el servidor').toBeDefined();
			expect(ticket.estado).toBe('ABIERTO');
			ticketId = ticket.id;
		});

		// En la vista del cliente el ticket esta en "Mis tickets" y su chat se abre solo.
		const ticketDelCliente = page.getByRole('listitem').filter({ hasText: motivo });
		const chatDelCliente = page.getByRole('region', { name: `Chat del ticket ${ticketId}`, exact: true });

		await test.step('el cliente lo ve esperando a un admin, sin chat habilitado', async () => {
			await expect(ticketDelCliente).toContainText(`Ticket #${ticketId}`);
			await expect(ticketDelCliente).toContainText('Esperando admin');
			await expect(ticketDelCliente).toContainText('Bici con falla');
			await expect(chatDelCliente).toContainText('Un administrador va a tomar tu ticket');
			await expect(chatDelCliente.getByRole('textbox', { name: 'Mensaje' })).toHaveCount(0);
		});

		await test.step('el admin, en otro navegador, lo ve en "Sin tomar" y lo toma', async () => {
			await iniciarSesion(paginaAdmin, ADMIN);
			await irA(paginaAdmin, 'Tickets');
			await expect(paginaAdmin.getByRole('heading', { name: 'Tickets de usuarios' })).toBeVisible();

			const sinTomar = paginaAdmin
				.locator('section')
				.filter({ has: paginaAdmin.getByRole('heading', { name: /^Sin tomar/ }) });
			const pendiente = sinTomar.getByRole('listitem').filter({ hasText: motivo });
			await expect(pendiente).toContainText(`Ticket #${ticketId}`);
			await expect(pendiente).toContainText('Esperando admin');

			await pendiente.getByRole('button', { name: 'Tomar' }).click();
		});

		await test.step('el admin lo ve en atención, con el chat abierto', async () => {
			const enAtencion = paginaAdmin
				.locator('section')
				.filter({ has: paginaAdmin.getByRole('heading', { name: /^En atención/ }) });
			await expect(enAtencion.getByRole('listitem').filter({ hasText: motivo })).toContainText('En atención');
			await expect(
				paginaAdmin.locator('section').filter({ has: paginaAdmin.getByRole('heading', { name: /^Sin tomar/ }) }),
			).not.toContainText(motivo);

			const chatDelAdmin = paginaAdmin.getByRole('region', { name: `Chat del ticket ${ticketId}`, exact: true });
			await expect(chatDelAdmin.getByRole('heading', { name: `Ticket #${ticketId}`, exact: true })).toBeVisible();
			await expect(chatDelAdmin.getByRole('textbox', { name: 'Mensaje' })).toBeVisible();
			await expect(chatDelAdmin.getByRole('button', { name: 'Marcar como resuelto' })).toBeVisible();
		});

		await test.step('el cliente ve el cambio de estado sin recargar la página', async () => {
			// La pantalla del cliente refresca sus tickets cada 5 s: se le da margen a ese ciclo.
			await expect(ticketDelCliente).toContainText('En atención', { timeout: 15_000 });
			await expect(chatDelCliente.getByRole('textbox', { name: 'Mensaje' })).toBeVisible();
		});

		await test.step('y el servidor lo confirma: ticket EN_CHAT asignado al admin', async () => {
			const ticket = (await cliente.tickets()).find((t) => t.id === ticketId);
			expect(ticket).toMatchObject({ estado: 'EN_CHAT', adminId: adminApi.usuario.id, usuarioId: cliente.usuario.id });
			// Cerrarlo al final deja vacia la lista "En atención" del admin para la proxima corrida.
			adminApi.alTerminar('resolver el ticket', () => adminApi.resolverTicket(ticketId));
		});
	});
});
