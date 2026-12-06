import { expect, type Locator, type Page } from '@playwright/test';

/** Barra superior de la app: solo existe con sesion iniciada. */
export function navPrincipal(page: Page): Locator {
	return page.getByRole('navigation', { name: 'Navegación principal' });
}

/** Ir a una pestaña de la barra superior (Inicio, Planes, Tickets, Mi cuenta...), como lo haria la persona. */
export async function irA(page: Page, pestana: string): Promise<void> {
	await navPrincipal(page).getByRole('link', { name: pestana, exact: true }).click();
}

/** El token que guarda el front al iniciar sesion (ver frontend/src/api/client.ts). */
export function tokenGuardado(page: Page): Promise<string | null> {
	return page.evaluate(() => localStorage.getItem('peoplebikes.accessToken'));
}

/**
 * Ingreso por el formulario de login. Espera a salir de /login: el cliente va a
 * Inicio y el personal (admin) al panel, asi que el destino lo valida cada test.
 *
 * Solo se usa con credenciales validas: 5 logins fallidos desde la misma IP
 * bloquean el login por 15 minutos (429) y tirarian abajo el resto de la corrida.
 */
export async function iniciarSesion(page: Page, credenciales: { email: string; password: string }): Promise<void> {
	await page.goto('/login');
	await page.getByLabel('Email').fill(credenciales.email);
	await page.getByLabel('Password').fill(credenciales.password);
	await page.getByRole('button', { name: 'Ingresar' }).click();
	await expect(page).not.toHaveURL(/\/login$/);
	await expect(navPrincipal(page)).toBeVisible();
}
