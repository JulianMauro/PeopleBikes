import { test, expect } from './helpers/fixtures';
import { usuarioDelToken } from './helpers/api';
import { datosClienteNuevo } from './helpers/datos';
import { iniciarSesion, navPrincipal, tokenGuardado } from './helpers/ui';

test.describe('Registro e ingreso', () => {
	test('una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio', async ({ page, request }) => {
		// Email unico por corrida: el registro rechaza emails repetidos.
		const persona = datosClienteNuevo();

		await test.step('se registra con el formulario de "Crear cuenta"', async () => {
			await page.goto('/login');
			await page.getByRole('link', { name: 'Registrate' }).click();
			await expect(page.getByRole('heading', { name: 'Crear cuenta' })).toBeVisible();

			await page.getByLabel('Nombre', { exact: true }).fill(persona.nombre);
			await page.getByLabel('Apellido', { exact: true }).fill(persona.apellido);
			await page.getByLabel('Email').fill(persona.email);
			await page.getByLabel('Password').fill(persona.password);
			await page.getByRole('button', { name: 'Registrarme' }).click();
		});

		await test.step('queda adentro, en el inicio del cliente', async () => {
			await expect(page).toHaveURL((url) => url.pathname === '/');
			await expect(page.getByRole('heading', { name: 'Desbloquear bici' })).toBeVisible();
			await expect(navPrincipal(page)).toContainText(persona.nombre);
			await expect(navPrincipal(page)).toContainText('Usuario');
		});

		await test.step('cierra sesión y vuelve al login', async () => {
			await navPrincipal(page).getByRole('button', { name: 'Salir' }).click();
			await expect(page).toHaveURL(/\/login$/);
			await expect(page.getByRole('button', { name: 'Ingresar' })).toBeVisible();
			await expect(navPrincipal(page)).toHaveCount(0);
			expect(await tokenGuardado(page), 'al salir se borra el token del navegador').toBeNull();
		});

		await test.step('vuelve a ingresar con la cuenta recién creada', async () => {
			await iniciarSesion(page, persona);
			await expect(page).toHaveURL((url) => url.pathname === '/');
			await expect(page.getByRole('heading', { name: 'Desbloquear bici' })).toBeVisible();
			await expect(navPrincipal(page)).toContainText(persona.nombre);
		});

		await test.step('la sesión del navegador es la del usuario nuevo, con rol CLIENTE', async () => {
			const token = await tokenGuardado(page);
			expect(token).toBeTruthy();
			const usuario = await usuarioDelToken(request, token!);
			expect(usuario).toMatchObject({
				email: persona.email,
				nombre: persona.nombre,
				apellido: persona.apellido,
				rol: 'CLIENTE',
			});
		});
	});
});
