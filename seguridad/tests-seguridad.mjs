// Tests de seguridad del TP (Clase 11): ejecuta contra la app levantada en Docker
// los criterios SEC-01 a SEC-10 de la matriz y deja la evidencia en seguridad/evidencias/.
//
// Pega por la misma entrada que un usuario real (nginx, http://localhost), salvo:
//   - SEC-02 (fuerza bruta), que va directo al backend (127.0.0.1:8080) con una IP de
//     documentacion (203.0.113.x) en X-Forwarded-For. Asi el bloqueo cae sobre esa IP
//     falsa y no sobre la IP real, que con Docker Desktop es la misma para toda la clase.
//   - SEC-08 (mensajeria), que publica mensajes en ActiveMQ por su API REST (127.0.0.1:8161).
//   - SEC-09 y SEC-10, que miran la base y los logs con "docker exec" / "docker logs".
//
// Crea usuarios de prueba con email sec-*@grupo3.test. Para darlos de baja (baja logica)
// cuando ya no hagan falta:
//   node seguridad/tests-seguridad.mjs --limpiar
//
// Uso, con la app levantada (docker compose up -d), desde la carpeta del repo:
//   node seguridad/tests-seguridad.mjs
//
// Por defecto pega a http://localhost (la app local ya no usa https). Contra un servidor
// con TLS: WEB=https://el-dominio node seguridad/tests-seguridad.mjs (ahi tambien se
// verifican HSTS y la redireccion de http a https, que en local no aplican).
// La evidencia queda en seguridad/evidencias/final/ (la de la Clase 11 sigue en evidencias/).
//
// Lee ADMIN_EMAIL, ADMIN_PASSWORD, JWT_SECRET, LOGIN_MAX_INTENTOS y las credenciales
// de ActiveMQ/Postgres del .env de la raiz, igual que docker/datos-clase.mjs.

import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { createHmac, randomBytes } from 'node:crypto';

// Si se apunta al contenedor "red", usa un certificado autofirmado (ver GUIA-CLASE.md).
process.env.NODE_TLS_REJECT_UNAUTHORIZED = '0';

// ---- Configuracion ----------------------------------------------------------

function leerEnv() {
	try {
		const texto = readFileSync(new URL('../.env', import.meta.url), 'utf8');
		return Object.fromEntries(
			texto
				.split(/\r?\n/)
				.map((l) => l.trim())
				.filter((l) => l && !l.startsWith('#') && l.includes('='))
				.map((l) => {
					const i = l.indexOf('=');
					return [l.slice(0, i).trim(), l.slice(i + 1).trim().replace(/^["']|["']$/g, '')];
				}),
		);
	} catch {
		return {};
	}
}

const env = { ...leerEnv(), ...process.env };
const PUERTO_HTTP = env.PUERTO_WEB || '80';
const WEB_HTTP = `http://localhost${PUERTO_HTTP === '80' ? '' : ':' + PUERTO_HTTP}`;
const WEB = env.WEB ?? WEB_HTTP;
const CON_TLS = WEB.startsWith('https://');
const API_DIRECTA = env.API_DIRECTA ?? 'http://127.0.0.1:8080';
const ACTIVEMQ = env.ACTIVEMQ_CONSOLA ?? 'http://127.0.0.1:8161';
const ACTIVEMQ_USER = env.ACTIVEMQ_USER || 'admin';
const ACTIVEMQ_PASSWORD = env.ACTIVEMQ_PASSWORD || 'admin';
const ADMIN_EMAIL = env.ADMIN_EMAIL || 'admin@mediconecta.com';
const ADMIN_PASSWORD = env.ADMIN_PASSWORD || 'admin1234';
const JWT_SECRET = env.JWT_SECRET || 'mediconecta-clave-secreta-de-desarrollo-cambiar-en-produccion-1234567890';
const MAX_INTENTOS = Number(env.LOGIN_MAX_INTENTOS || 5);
const POSTGRES_USER = env.POSTGRES_USER || 'mediconecta';
const POSTGRES_DB = env.POSTGRES_DB || 'mediconecta_db';

const DIR_EVIDENCIAS = new URL(env.SALIDA_SEGURIDAD ?? './evidencias/final/', import.meta.url);
const DOMINIO_PRUEBA = '@grupo3.test';

// ---- Criterios ----------------------------------------------------------------

const CRITERIOS = {
	'SEC-01': 'Autenticación: sin token válido no se accede a la API',
	'SEC-02': 'Fuerza bruta: el login se bloquea tras N intentos fallidos por IP',
	'SEC-03': 'Funciones de admin (incluido crear admins) solo para ADMIN',
	'SEC-04': 'Un usuario no accede a datos ni pagos de otro (BOLA)',
	'SEC-05': 'Headers de seguridad en las respuestas HTTP',
	'SEC-06': 'Errores sin detalles internos y en formato RFC 9457',
	'SEC-07': 'Chat P2P (mensajería): solo leen y escriben los participantes',
	'SEC-08': 'Mensajes JMS ajenos o malformados se descartan sin afectar al consumidor',
	'SEC-09': 'Contraseñas con hash BCrypt y nunca en las respuestas',
	'SEC-10': 'Datos personales y contraseñas no quedan en los logs',
	'SEC-11': 'Funciones del panel solo para su rol (BFLA con OPERADOR, FINANZAS y AUDITOR)',
	'SEC-12': 'Mass assignment al contratar y pagar: campos de más se ignoran',
};

// ---- Utilidades -----------------------------------------------------------------

const resultados = [];
const transcript = [];

function log(linea = '') {
	console.log(linea);
	transcript.push(linea);
}

function check(id, caso, esperado, obtenido, ok, nota) {
	resultados.push({ id, caso, esperado, obtenido: String(obtenido), ok, nota: nota ?? null });
	log(`  [${ok ? 'OK ' : 'NO '}] ${caso}`);
	log(`        esperado: ${esperado} | obtenido: ${obtenido}${nota ? ` | ${nota}` : ''}`);
}

/** Caso que no se puede verificar en este entorno: queda registrado y no cuenta como falla. */
function noAplica(id, caso, motivo) {
	resultados.push({ id, caso, esperado: '-', obtenido: 'no aplica', ok: null, nota: motivo });
	log(`  [N/A] ${caso}`);
	log(`        ${motivo}`);
}

function titulo(id) {
	log('');
	log(`== ${id} · ${CRITERIOS[id]}`);
}

async function http(method, url, { token, body, raw, headers = {} } = {}) {
	const h = { ...headers };
	if (token) h.Authorization = `Bearer ${token}`;
	let payload;
	if (raw !== undefined) {
		payload = raw;
		h['Content-Type'] ??= 'application/json';
	} else if (body !== undefined) {
		payload = JSON.stringify(body);
		h['Content-Type'] = 'application/json';
	}
	const res = await fetch(url, { method, headers: h, body: payload, redirect: 'manual' });
	const text = await res.text();
	let json;
	try {
		json = text ? JSON.parse(text) : undefined;
	} catch {
		json = undefined;
	}
	return { status: res.status, headers: res.headers, text, json };
}

const api = (path) => `${WEB}${path}`;
const espera = (ms) => new Promise((r) => setTimeout(r, ms));
const passwordAleatoria = () => `Prueba-${randomBytes(9).toString('base64url')}7`;

function docker(args) {
	const r = spawnSync('docker', args, { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
	return `${r.stdout ?? ''}${r.stderr ?? ''}`;
}

function psql(sql) {
	return docker(['exec', 'mediconecta-postgres', 'psql', '-U', POSTGRES_USER, '-d', POSTGRES_DB, '-At', '-F', '|', '-c', sql]).trim();
}

// ---- JWT (para fabricar tokens alterados) ---------------------------------------

const b64url = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');

function decodificar(token) {
	const [h, p] = token.split('.');
	return {
		header: JSON.parse(Buffer.from(h, 'base64url').toString()),
		payload: JSON.parse(Buffer.from(p, 'base64url').toString()),
	};
}

/** Misma firma que JwtTokenProvider: HS512 con los bytes UTF-8 de la clave. */
function firmar(header, payload, clave) {
	const datos = `${b64url(header)}.${b64url(payload)}`;
	return `${datos}.${createHmac('sha512', Buffer.from(clave, 'utf8')).update(datos).digest('base64url')}`;
}

// ---- ActiveMQ ---------------------------------------------------------------------

const authActiveMq = 'Basic ' + Buffer.from(`${ACTIVEMQ_USER}:${ACTIVEMQ_PASSWORD}`).toString('base64');

async function colas() {
	const res = await fetch(`${ACTIVEMQ}/admin/xml/queues.jsp`, { headers: { Authorization: authActiveMq } });
	const xml = await res.text();
	const stats = {};
	// La consola parte los atributos de <stats> en varias lineas.
	for (const m of xml.matchAll(/<queue name="([^"]+)">\s*<stats\s+size="(\d+)"\s+consumerCount="(\d+)"\s+enqueueCount="(\d+)"\s+dequeueCount="(\d+)"/g)) {
		stats[m[1]] = { size: +m[2], consumidores: +m[3], encolados: +m[4], desencolados: +m[5] };
	}
	return { status: res.status, stats };
}

async function publicar(cola, cuerpo, propiedades = {}) {
	const form = new URLSearchParams({ body: cuerpo, ...propiedades });
	const res = await fetch(`${ACTIVEMQ}/api/message/${cola}?type=queue`, {
		method: 'POST',
		headers: { Authorization: authActiveMq, 'Content-Type': 'application/x-www-form-urlencoded' },
		body: form,
	});
	return res.status;
}

// ---- Usuarios de prueba -------------------------------------------------------------

async function registrar(nombre, extra = {}) {
	const email = `sec-${nombre}-${Date.now().toString(36)}${DOMINIO_PRUEBA}`;
	const password = passwordAleatoria();
	const r = await http('POST', api('/api/auth/register'), {
		body: { nombre: 'Prueba', apellido: `Seguridad ${nombre.toUpperCase()}`, email, password, ...extra },
	});
	if (r.status !== 201) throw new Error(`no se pudo registrar ${email}: ${r.status} ${r.text}`);
	return { email, password, id: r.json.usuario.id, token: r.json.accessToken, refresh: r.json.refreshToken, registro: r };
}

async function login(email, password) {
	const r = await http('POST', api('/api/auth/login'), { body: { email, password } });
	if (r.status !== 200) throw new Error(`login fallido para ${email}: ${r.status}`);
	return r.json.accessToken;
}

async function limpiar() {
	const admin = await login(ADMIN_EMAIL, ADMIN_PASSWORD);
	const usuarios = (await http('GET', api('/api/usuarios'), { token: admin })).json;
	const dePrueba = usuarios.filter((u) => u.email.endsWith(DOMINIO_PRUEBA) && u.activo);
	for (const u of dePrueba) {
		const r = await http('DELETE', api(`/api/usuarios/${u.id}`), { token: admin });
		console.log(`baja de ${u.email} (${u.rol}): ${r.status}`);
	}
	console.log(`${dePrueba.length} usuario(s) de prueba dados de baja.`);
}

// ---- Tests ----------------------------------------------------------------------------

async function main() {
	const inicio = new Date();
	log(`Tests de seguridad · PeopleBikes · Grupo 3`);
	log(`Inicio: ${inicio.toISOString()} · entrada web: ${WEB} · API directa: ${API_DIRECTA}`);

	// Preparacion: admin del .env, dos clientes (A y B) y un ticket de A.
	const adminToken = await login(ADMIN_EMAIL, ADMIN_PASSWORD);
	const A = await registrar('a');
	const B = await registrar('b');
	const motivoTicket = `No puedo anclar la bici en Congreso, escribanme a ${A.email}`;
	const ticketA = (await http('POST', api('/api/tickets'), {
		token: A.token,
		body: { categoria: 'ANCLAJE', motivo: motivoTicket },
	})).json;
	log(`Preparación: cliente A id=${A.id}, cliente B id=${B.id}, ticket de A id=${ticketA.id}`);

	// ------------------------------------------------------------------ SEC-01
	titulo('SEC-01');
	{
		const sinToken = await http('GET', api('/api/viajes'));
		check('SEC-01', 'GET /api/viajes sin token', 401, sinToken.status, sinToken.status === 401);

		const partes = A.token.split('.');
		const firmaAlterada = `${partes[0]}.${partes[1]}.${partes[2].slice(0, -4)}${partes[2].slice(-4).split('').reverse().join('')}`;
		const r1 = await http('GET', api('/api/auth/me'), { token: firmaAlterada });
		check('SEC-01', 'Token de A con la firma alterada', 401, r1.status, r1.status === 401);

		const { payload } = decodificar(A.token);
		const sinFirma = `${b64url({ alg: 'none', typ: 'JWT' })}.${b64url(payload)}.`;
		const r2 = await http('GET', api('/api/auth/me'), { token: sinFirma });
		check('SEC-01', 'Token con alg "none" (sin firma)', 401, r2.status, r2.status === 401);

		const otraClave = firmar({ alg: 'HS512' }, payload, randomBytes(64).toString('base64'));
		const r3 = await http('GET', api('/api/auth/me'), { token: otraClave });
		check('SEC-01', 'Token firmado con otra clave', 401, r3.status, r3.status === 401);

		const r4 = await http('GET', api('/api/auth/me'), { token: A.refresh });
		check('SEC-01', 'Refresh token usado como access token', 401, r4.status, r4.status === 401);

		const control = await http('GET', api('/api/auth/me'), { token: firmar({ alg: 'HS512' }, payload, JWT_SECRET) });
		check('SEC-01', 'Control: token re-firmado con la clave real y vigente', 200, control.status, control.status === 200,
			'valida que el armado de tokens del test es correcto');

		const ahora = Math.floor(Date.now() / 1000);
		const vencido = firmar({ alg: 'HS512' }, { ...payload, iat: ahora - 3600, exp: ahora - 60 }, JWT_SECRET);
		const r5 = await http('GET', api('/api/auth/me'), { token: vencido });
		check('SEC-01', 'Token con firma válida pero vencido', 401, r5.status, r5.status === 401);

		const otroEmisor = firmar({ alg: 'HS512' }, { ...payload, iss: 'otro-sistema' }, JWT_SECRET);
		const r5b = await http('GET', api('/api/auth/me'), { token: otroEmisor });
		check('SEC-01', 'Token con firma válida pero de otro emisor (iss)', 401, r5b.status, r5b.status === 401,
			'el backend solo acepta iss=peoplebikes');

		const rolFalso = firmar({ alg: 'HS512' }, { ...payload, rol: 'ADMIN' }, JWT_SECRET);
		const r6 = await http('GET', api('/api/usuarios'), { token: rolFalso });
		check('SEC-01', 'Token con firma válida y claim rol=ADMIN de un CLIENTE', 403, r6.status, r6.status === 403,
			'el rol se lee de la base, no del token');

		const ok = await http('GET', api('/api/auth/me'), { token: A.token });
		check('SEC-01', 'Control: token legítimo de A', 200, ok.status, ok.status === 200);
	}

	// ------------------------------------------------------------------ SEC-03
	let adminNuevo;
	titulo('SEC-03');
	{
		const r1 = await http('GET', api('/api/usuarios'), { token: A.token });
		check('SEC-03', 'Cliente: GET /api/usuarios (listado de todos)', 403, r1.status, r1.status === 403);

		const r2 = await http('PATCH', api(`/api/tickets/${ticketA.id}/tomar`), { token: A.token });
		check('SEC-03', 'Cliente: PATCH /api/tickets/{id}/tomar (función de soporte)', 403, r2.status, r2.status === 403);

		const altaAdmin = (email, password) => ({ nombre: 'Prueba', apellido: 'Admin', email, password, rol: 'ADMIN' });

		const r3 = await http('POST', api('/api/usuarios'), {
			token: A.token,
			body: altaAdmin(`sec-escalada-${Date.now().toString(36)}${DOMINIO_PRUEBA}`, passwordAleatoria() + 'abc123'),
		});
		check('SEC-03', 'Cliente: POST /api/usuarios con rol ADMIN', 403, r3.status, r3.status === 403);

		const r4 = await http('POST', api('/api/usuarios'), {
			body: altaAdmin(`sec-anonimo-${Date.now().toString(36)}${DOMINIO_PRUEBA}`, passwordAleatoria() + 'abc123'),
		});
		check('SEC-03', 'Sin sesión: POST /api/usuarios con rol ADMIN', 401, r4.status, r4.status === 401);

		const intruso = await registrar('intruso', { rol: 'ADMIN' });
		check('SEC-03', 'Registro público mandando "rol":"ADMIN" (mass assignment)', 'CLIENTE',
			intruso.registro.json.usuario.rol, intruso.registro.json.usuario.rol === 'CLIENTE');

		const r5 = await http('POST', api('/api/usuarios'), {
			token: adminToken,
			body: altaAdmin(`sec-admin-debil-${Date.now().toString(36)}${DOMINIO_PRUEBA}`, 'corta123'),
		});
		check('SEC-03', 'Admin crea un admin con password débil (8 caracteres)', 400, r5.status, r5.status === 400,
			r5.json?.message);

		const emailAdmin = `sec-admin-${Date.now().toString(36)}${DOMINIO_PRUEBA}`;
		const passAdmin = `${passwordAleatoria()}x9`;
		const r6 = await http('POST', api('/api/usuarios'), { token: adminToken, body: altaAdmin(emailAdmin, passAdmin) });
		const sinPassword = r6.json && !Object.keys(r6.json).some((k) => /pass|hash/i.test(k));
		check('SEC-03', 'Admin crea un admin con password fuerte', '201, rol ADMIN, sin password en la respuesta',
			`${r6.status}, rol ${r6.json?.rol}, ${sinPassword ? 'sin' : 'CON'} password`,
			r6.status === 201 && r6.json?.rol === 'ADMIN' && sinPassword);

		adminNuevo = { email: emailAdmin, password: passAdmin, id: r6.json?.id };
		adminNuevo.token = await login(emailAdmin, passAdmin);
		const r7 = await http('GET', api('/api/usuarios'), { token: adminNuevo.token });
		check('SEC-03', 'Control: el admin nuevo entra al listado de usuarios', 200, r7.status, r7.status === 200);

		await espera(500);
		const logs = docker(['logs', 'mediconecta-backend', '--since', inicio.toISOString()]);
		const auditoria = logs.split(/\r?\n/).find((l) => l.includes(`creo el usuario ${adminNuevo.id} con rol ADMIN`));
		check('SEC-03', 'El alta del admin queda auditada en el log (quién creó a quién)', 'línea de auditoría',
			auditoria ? auditoria.replace(/^.*auditoria/, 'auditoria') : 'no aparece', Boolean(auditoria));

		// Credenciales del admin de prueba para revisar el panel a mano. El archivo
		// esta en .gitignore y la cuenta se da de baja con --limpiar.
		writeFileSync(new URL('./.credenciales-prueba.json', import.meta.url),
			JSON.stringify({ email: emailAdmin, password: passAdmin }, null, 2));
	}

	// ------------------------------------------------------------------ SEC-04
	titulo('SEC-04');
	{
		const r1 = await http('GET', api(`/api/usuarios/${B.id}`), { token: A.token });
		check('SEC-04', 'A pide los datos de B (GET /api/usuarios/{idB})', 403, r1.status, r1.status === 403);

		const r2 = await http('GET', api('/api/usuarios/999999999'), { token: A.token });
		check('SEC-04', 'A pide un id que no existe', '403 (igual que uno ajeno: no permite enumerar)', r2.status,
			r2.status === 403);

		const membresias = (await http('GET', api('/api/membresias'), { token: B.token })).json ?? [];
		const plan = membresias.find((m) => m.activa);
		if (!plan) {
			check('SEC-04', 'B contrata un plan para tener un pago propio', 'membresía activa', 'no hay membresías', false);
		} else {
			const contrato = await http('POST', api('/api/suscripciones'), { token: B.token, body: { membresiaId: plan.id } });
			const pagoB = contrato.json?.id;
			log(`  (B contrató "${plan.nombre}": pago id=${pagoB}, status ${contrato.status})`);

			const r3 = await http('GET', api(`/api/pagos/${pagoB}`), { token: A.token });
			check('SEC-04', 'A pide el pago de B (GET /api/pagos/{id})', 403, r3.status, r3.status === 403);

			const r4 = await http('POST', api(`/api/pagos/${pagoB}/rechazar`), { token: A.token });
			check('SEC-04', 'A intenta rechazar el pago de B', 403, r4.status, r4.status === 403);

			const r5 = await http('GET', api(`/api/pagos/${pagoB}`), { token: B.token });
			check('SEC-04', 'Control: B ve su propio pago', 200, r5.status, r5.status === 200);
		}

		const ticketsB = (await http('GET', api('/api/tickets'), { token: B.token })).json ?? [];
		const ajenos = ticketsB.filter((t) => t.usuarioId !== B.id).length;
		check('SEC-04', 'El listado de tickets de B no incluye tickets de otros', '0 ajenos', `${ajenos} ajenos`, ajenos === 0);
	}

	// ------------------------------------------------------------------ SEC-05
	titulo('SEC-05');
	{
		// HSTS solo tiene sentido sobre https: por http los navegadores lo ignoran.
		const REQUERIDOS = ['content-security-policy', 'x-frame-options', 'x-content-type-options', 'referrer-policy',
			...(CON_TLS ? ['strict-transport-security'] : [])];
		const revisar = async (url, caso) => {
			const r = await http('GET', url);
			const faltan = REQUERIDOS.filter((h) => !r.headers.get(h));
			log(`        headers de ${url}:`);
			for (const h of REQUERIDOS) log(`          ${h}: ${r.headers.get(h) ?? '(falta)'}`);
			const n = REQUERIDOS.length;
			check('SEC-05', caso, `los ${n} headers presentes`, faltan.length ? `faltan: ${faltan.join(', ')}` : `los ${n} presentes`,
				faltan.length === 0);
			return r;
		};

		await revisar(api('/api/ping'), 'Respuesta de la API (/api/ping, vía nginx)');
		const front = await revisar(`${WEB}/`, 'Página del front (index.html servido por nginx)');

		const server = front.headers.get('server');
		check('SEC-05', 'nginx no publica su versión (header Server)', 'nginx sin versión', server, server === 'nginx');

		if (CON_TLS) {
			const http80 = await http('GET', WEB.replace(/^https:/, 'http:') + '/');
			check('SEC-05', 'Por HTTP (puerto 80) se redirige a HTTPS', '301/308 a https', `${http80.status}${http80.headers.get('location') ? ' → ' + http80.headers.get('location') : ''}`,
				[301, 302, 307, 308].includes(http80.status) && (http80.headers.get('location') ?? '').startsWith('https://'));
		} else {
			noAplica('SEC-05', 'Por HTTP (puerto 80) se redirige a HTTPS',
				'la app local se sirve solo por http en 127.0.0.1; el TLS y la redirección los pone Caddy en el servidor (docker-compose.prod.yml)');
			noAplica('SEC-05', 'Header Strict-Transport-Security',
				'solo se manda sobre https; verificar con WEB=https://<dominio> contra el servidor');
		}
	}

	// ------------------------------------------------------------------ SEC-06
	titulo('SEC-06');
	{
		const INTERNOS = /Exception|\bat [a-z]+\.|org\.springframework|com\.mediconecta|hibernate|"trace"|SQL/i;
		const casos = [
			['JSON mal formado en el login', await http('POST', api('/api/auth/login'), { raw: '{"email": "a@b.com", ' })],
			['Id con formato inválido (GET /api/usuarios/abc, admin)', await http('GET', api('/api/usuarios/abc'), { token: adminToken })],
			['Recurso inexistente (GET /api/usuarios/999999999, admin)', await http('GET', api('/api/usuarios/999999999'), { token: adminToken })],
			['Validación fallida (registro sin email)', await http('POST', api('/api/auth/register'), { body: { nombre: 'x', apellido: 'y', password: 'password123' } })],
		];

		for (const [caso, r] of casos) {
			const filtra = INTERNOS.test(r.text);
			check('SEC-06', `${caso}: sin stack trace ni clases internas`, 'sin detalles internos',
				`${r.status} ${r.text.slice(0, 110)}`, r.status >= 400 && r.status < 500 && !filtra);
		}

		for (const [caso, r] of casos) {
			const tipo = r.headers.get('content-type') ?? '';
			const campos = r.json ? ['type', 'title', 'status', 'detail'].filter((k) => !(k in r.json)) : ['(sin JSON)'];
			check('SEC-06', `${caso}: formato Problem Details (RFC 9457)`, 'application/problem+json con type/title/status/detail',
				`${tipo || '(sin content-type)'}${campos.length ? `, faltan ${campos.join('/')}` : ''}`,
				tipo.startsWith('application/problem+json') && campos.length === 0);
		}
	}

	// ------------------------------------------------------------------ SEC-07
	titulo('SEC-07');
	{
		const tomar = await http('PATCH', api(`/api/tickets/${ticketA.id}/tomar`), { token: adminToken });
		log(`  (el admin del .env toma el ticket ${ticketA.id}: ${tomar.status}, estado ${tomar.json?.estado})`);
		const msj = await http('POST', api(`/api/chat/${ticketA.id}/mensajes`), { token: A.token, body: { contenido: 'Hola, sigo sin poder anclar' } });
		log(`  (A escribe en su chat: ${msj.status})`);

		const r1 = await http('GET', api(`/api/chat/${ticketA.id}/mensajes`), { token: B.token });
		check('SEC-07', 'B lee el historial del chat de A', 403, r1.status, r1.status === 403);

		const r2 = await http('GET', api(`/api/chat/${ticketA.id}/mensajes/nuevos`), { token: B.token });
		check('SEC-07', 'B consume los mensajes nuevos (cola chat.p2p) del chat de A', 403, r2.status, r2.status === 403);

		const r3 = await http('POST', api(`/api/chat/${ticketA.id}/mensajes`), { token: B.token, body: { contenido: 'mensaje intruso' } });
		check('SEC-07', 'B escribe en el chat de A', 403, r3.status, r3.status === 403);

		const r4 = await http('GET', api(`/api/chat/${ticketA.id}/mensajes`), { token: adminNuevo.token });
		check('SEC-07', 'Un admin que NO tomó el ticket lee el chat', 403, r4.status, r4.status === 403);

		const r5 = await http('GET', api(`/api/chat/${ticketA.id}/mensajes`), { token: A.token });
		check('SEC-07', 'Control: A lee su propio chat', 200, r5.status, r5.status === 200);

		const r6 = await http('GET', api(`/api/chat/${ticketA.id}/mensajes`), { token: adminToken });
		check('SEC-07', 'Control: el admin asignado lee el chat', 200, r6.status, r6.status === 200);
	}

	// ------------------------------------------------------------------ SEC-08
	titulo('SEC-08');
	{
		const antes = await colas();
		const credencialesPorDefecto = ACTIVEMQ_USER === 'admin' && ACTIVEMQ_PASSWORD === 'admin' && antes.status === 200;
		const dlqAntes = antes.stats['ActiveMQ.DLQ']?.size ?? 0;
		log(`  (tickets.nuevos antes: ${JSON.stringify(antes.stats['tickets.nuevos'] ?? {})}, ActiveMQ.DLQ: ${dlqAntes})`);

		const envios = [
			['clase fuera de los paquetes confiables (_tipo=java.util.ArrayList)', '[]', { _tipo: 'java.util.ArrayList' }],
			['JSON mal formado con el _tipo correcto', '{"ticketId": ', { _tipo: 'com.mediconecta.modulos.tickets.messaging.TicketMensaje' }],
			['mensaje sin la propiedad _tipo', '{"ticketId": 1}', {}],
		];
		for (const [desc, cuerpo, props] of envios) {
			const status = await publicar('tickets.nuevos', cuerpo, props);
			log(`  (publicado en tickets.nuevos: ${desc} → HTTP ${status})`);
		}

		let despues = antes;
		for (let i = 0; i < 40; i++) {
			await espera(1500);
			despues = await colas();
			if ((despues.stats['ActiveMQ.DLQ']?.size ?? 0) >= dlqAntes + envios.length) break;
		}
		const dlqDespues = despues.stats['ActiveMQ.DLQ']?.size ?? 0;
		check('SEC-08', 'Los 3 mensajes inválidos terminan en la cola de errores (ActiveMQ.DLQ)', `DLQ +${envios.length}`,
			`DLQ ${dlqAntes} → ${dlqDespues}`, dlqDespues - dlqAntes === envios.length);

		const consumidores = despues.stats['tickets.nuevos']?.consumidores ?? 0;
		check('SEC-08', 'El consumidor de tickets.nuevos sigue conectado', '≥ 1 consumidor', consumidores, consumidores >= 1);

		const ticketNuevo = (await http('POST', api('/api/tickets'), {
			token: B.token,
			body: { categoria: 'OTRO', motivo: 'Ticket de control despues de los mensajes invalidos' },
		})).json;
		let notificado = '';
		for (let i = 0; i < 20 && notificado !== 't'; i++) {
			await espera(500);
			notificado = psql(`select fecha_notificacion_admin is not null from ticket where id = ${ticketNuevo.id}`);
		}
		check('SEC-08', 'Control: un ticket legítimo posterior se procesa igual', 'fecha_notificacion_admin cargada',
			notificado === 't' ? 'cargada' : `no cargada (${notificado})`, notificado === 't');

		const logs = docker(['logs', 'mediconecta-backend', '--since', inicio.toISOString()]);
		const lineas = logs.split(/\r?\n/).filter((l) => /MessageConversionException/.test(l));
		log(`  (líneas del backend con MessageConversionException: ${lineas.length}; distintas:)`);
		for (const l of [...new Set(lineas.map((l) => l.replace(/^.*MessageConversionException: /, '')))].slice(0, 4)) {
			log(`        ${l.slice(0, 200)}`);
		}

		check('SEC-08', 'La consola/API del broker no acepta las credenciales por defecto (admin/admin)', 'rechaza admin/admin',
			credencialesPorDefecto ? 'acepta admin/admin (expuesto solo en 127.0.0.1)' : 'credenciales propias', !credencialesPorDefecto);
	}

	// ------------------------------------------------------------------ SEC-09
	titulo('SEC-09');
	{
		// Desde el Migration Manager el hash se guarda con el prefijo de su funcion, al estilo de
		// DelegatingPasswordEncoder: "{bcrypt}" + el hash BCrypt de 60 caracteres ($2a$...).
		// Los hashes viejos sin prefijo se siguen aceptando y se re-hashean al entrar.
		const BCRYPT = String.raw`^(\{bcrypt\})?\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$`;
		const PREFIJO = String.raw`^(\{[a-z0-9-]+\}|\$2[aby]\$)`;
		const CON_FUNCION = String.raw`^\{[a-z0-9-]+\}.{20,}$`;
		const filas = psql(`select substring(password_hash from '${PREFIJO}'), length(password_hash), count(*) from usuario where email like 'sec-%${DOMINIO_PRUEBA}' group by 1, 2`);
		log(`  (hash de los usuarios de prueba, prefijo|largo|cantidad: ${filas.replace(/\n/g, ' ; ')})`);
		const fueraDeBcrypt = psql(`select count(*) from usuario where email like 'sec-%${DOMINIO_PRUEBA}' and password_hash !~ '${BCRYPT}'`);
		check('SEC-09', 'Las contraseñas de los usuarios de prueba están en BCrypt', '{bcrypt} + $2a$ de 60 caracteres, 0 fuera de formato',
			`${filas.replace(/\n/g, ' ; ')} · fuera de formato: ${fueraDeBcrypt}`, Boolean(filas) && fueraDeBcrypt === '0');

		// "Sin hashear" = no tiene el formato de ninguna funcion de hash conocida ({id}hash o BCrypt pelado).
		const noBcrypt = psql(`select count(*) from usuario where password_hash !~ '${BCRYPT}' and password_hash !~ '${CON_FUNCION}'`);
		check('SEC-09', 'Ningún usuario de la base tiene la contraseña sin hashear', 0, noBcrypt, noBcrypt === '0');

		const textoPlano = psql(`select count(*) from usuario where password_hash = '${A.password}'`);
		check('SEC-09', 'La contraseña de A no está en texto plano en la base', 0, textoPlano, textoPlano === '0');

		const tieneClave = (obj) => JSON.stringify(obj ?? {}).match(/"[^"]*(pass|hash)[^"]*"\s*:/i);
		const me = await http('GET', api('/api/auth/me'), { token: A.token });
		check('SEC-09', 'GET /api/auth/me no devuelve la contraseña', 'sin campo password/hash', tieneClave(me.json)?.[0] ?? 'sin campo', !tieneClave(me.json));

		const todos = await http('GET', api('/api/usuarios'), { token: adminToken });
		check('SEC-09', 'GET /api/usuarios (admin) no devuelve contraseñas', 'sin campo password/hash', tieneClave(todos.json)?.[0] ?? 'sin campo', !tieneClave(todos.json));

		check('SEC-09', 'La respuesta del registro no devuelve la contraseña', 'sin campo password/hash',
			tieneClave(A.registro.json?.usuario)?.[0] ?? 'sin campo', !tieneClave(A.registro.json?.usuario));
	}

	// ------------------------------------------------------------------ SEC-11
	titulo('SEC-11');
	{
		// Un usuario de cada rol de personal, creado por el admin como en el panel.
		const personal = {};
		for (const rol of ['OPERADOR', 'FINANZAS', 'AUDITOR']) {
			const email = `sec-${rol.toLowerCase()}-${Date.now().toString(36)}${DOMINIO_PRUEBA}`;
			const password = `${passwordAleatoria()}x9`;
			const r = await http('POST', api('/api/usuarios'), {
				token: adminToken,
				body: { nombre: 'Prueba', apellido: rol, email, password, rol },
			});
			if (r.status !== 201) throw new Error(`no se pudo crear el ${rol}: ${r.status} ${r.text}`);
			personal[rol] = { email, password, id: r.json.id, token: await login(email, password) };
		}
		log(`  (personal de prueba: OPERADOR id=${personal.OPERADOR.id}, FINANZAS id=${personal.FINANZAS.id}, AUDITOR id=${personal.AUDITOR.id})`);
		const desde = new Date(Date.now() - 7 * 864e5).toISOString().slice(0, 10);
		const hasta = new Date().toISOString().slice(0, 10);

		// [quien, metodo, ruta, cuerpo, esperado, descripcion]
		const casos = [
			['cliente', 'GET', '/api/reportes/resumen', undefined, 403, 'Cliente: reportes del panel'],
			['cliente', 'GET', `/api/reportes/comercial/csv?desde=${desde}&hasta=${hasta}&tabla=indicadores`, undefined, 403, 'Cliente: exportar CSV de reportes'],
			['cliente', 'GET', '/api/admin/pagos', undefined, 403, 'Cliente: pagos de todos'],
			['cliente', 'GET', '/api/admin/cupones', undefined, 403, 'Cliente: cupones'],
			['cliente', 'GET', '/api/admin/auditoria', undefined, 403, 'Cliente: log de auditoría'],
			['cliente', 'GET', '/api/admin/buscar?q=a', undefined, 403, 'Cliente: buscador de fichas'],
			['cliente', 'GET', `/api/admin/fichas/usuarios/${B.id}`, undefined, 403, 'Cliente: ficha 360 de otro usuario'],
			['cliente', 'GET', '/api/admin/mensajes-muertos', undefined, 403, 'Cliente: cola de mensajes muertos'],
			['cliente', 'GET', '/api/admin/flota/inventario', undefined, 403, 'Cliente: inventario de flota'],
			['AUDITOR', 'GET', '/api/reportes/resumen', undefined, 200, 'Control: el AUDITOR ve los reportes (solo lectura)'],
			['AUDITOR', 'GET', '/api/admin/pagos', undefined, 403, 'AUDITOR: pagos (es de FINANZAS)'],
			['AUDITOR', 'POST', '/api/admin/cupones', { codigo: 'SEC11AUD', tipo: 'PORCENTAJE', valor: 10 }, 403, 'AUDITOR: crear un cupón'],
			['AUDITOR', 'GET', '/api/admin/flota/inventario', undefined, 403, 'AUDITOR: inventario de flota (es de OPERADOR)'],
			['AUDITOR', 'POST', '/api/estaciones', { nombre: 'SEC-11 auditor', direccion: 'Calle Falsa 123, CABA', capacidad: 5 }, 403, 'AUDITOR: crear una estación'],
			['OPERADOR', 'GET', '/api/admin/flota/inventario', undefined, 200, 'Control: el OPERADOR ve el inventario de flota'],
			['OPERADOR', 'GET', '/api/admin/pagos', undefined, 403, 'OPERADOR: pagos (es de FINANZAS)'],
			['OPERADOR', 'GET', '/api/admin/cupones', undefined, 403, 'OPERADOR: cupones (es de FINANZAS)'],
			['OPERADOR', 'GET', '/api/usuarios', undefined, 403, 'OPERADOR: listado de cuentas (es de ADMIN)'],
			['FINANZAS', 'GET', '/api/admin/pagos', undefined, 200, 'Control: FINANZAS ve los pagos'],
			['FINANZAS', 'GET', '/api/admin/flota/inventario', undefined, 403, 'FINANZAS: inventario de flota (es de OPERADOR)'],
			['FINANZAS', 'GET', '/api/admin/mensajes-muertos', undefined, 403, 'FINANZAS: mensajes muertos (es de ADMIN)'],
			['FINANZAS', 'POST', `/api/usuarios`, { nombre: 'X', apellido: 'Y', email: `sec-fin-escala-${Date.now().toString(36)}${DOMINIO_PRUEBA}`, password: `${passwordAleatoria()}x9`, rol: 'ADMIN' }, 403, 'FINANZAS: crearse un ADMIN (escalada)'],
		];
		for (const [quien, metodo, ruta, cuerpo, esperado, caso] of casos) {
			const token = quien === 'cliente' ? A.token : personal[quien].token;
			const r = await http(metodo, api(ruta), { token, body: cuerpo });
			check('SEC-11', `${caso} (${metodo} ${ruta.split('?')[0]})`, esperado, r.status, r.status === esperado);
		}
	}

	// ------------------------------------------------------------------ SEC-12
	titulo('SEC-12');
	{
		// Un plan con precio > 0 para que "pagar menos" se note.
		const membresias = (await http('GET', api('/api/membresias'), { token: A.token })).json ?? [];
		let plan = membresias.find((m) => m.activa && Number(m.precio) > 0);
		if (!plan) {
			plan = (await http('POST', api('/api/membresias'), {
				token: adminToken,
				body: { nombre: `Plan SEC-12 ${Date.now().toString(36)}`, tipo: 'MENSUAL', tiempoPermitidoMinutos: 30, precio: 5000, tarifaMinutoExtra: 10, viajesPorDia: 5, tiempoEsperaMinutos: 0 },
			})).json;
		}
		log(`  (plan usado: "${plan.nombre}", precio ${plan.precio})`);

		const contrato = await http('POST', api('/api/suscripciones'), {
			token: A.token,
			body: { membresiaId: plan.id, precio: 1, monto: 1, estado: 'PAGADO', usuarioId: B.id },
		});
		const pago = contrato.json;
		check('SEC-12', 'Contratar mandando precio, monto, estado y usuarioId de más', `201, monto ${plan.precio}, PENDIENTE, del usuario A`,
			`${contrato.status}, monto ${pago?.monto}, ${pago?.estado}, usuario ${pago?.usuarioId === A.id ? 'A' : pago?.usuarioId}`,
			contrato.status === 201 && Number(pago?.monto) === Number(plan.precio) && pago?.estado === 'PENDIENTE' && pago?.usuarioId === A.id);

		if (pago?.id) {
			const conf = await http('POST', api(`/api/pagos/${pago.id}/confirmar`), {
				token: A.token,
				body: { referenciaPasarela: 'sec-12', monto: 1, estado: 'REEMBOLSADO', usuarioId: B.id },
			});
			check('SEC-12', 'Confirmar el pago mandando monto, estado y usuarioId de más', `200, monto ${plan.precio}, PAGADO`,
				`${conf.status}, monto ${conf.json?.monto}, ${conf.json?.estado}`,
				conf.status === 200 && Number(conf.json?.monto) === Number(plan.precio) && conf.json?.estado === 'PAGADO');
		}

		const reg = await registrar('masiva', { rol: 'SUPERADMIN', activo: false, esPrueba: false, id: 1 });
		const me = (await http('GET', api('/api/auth/me'), { token: reg.token })).json;
		check('SEC-12', 'Registro mandando rol SUPERADMIN, activo=false e id=1', 'CLIENTE, activo, id nuevo',
			`${me?.rol}, ${me?.activo === false ? 'inactivo' : 'activo'}, id ${me?.id}`,
			me?.rol === 'CLIENTE' && me?.activo !== false && me?.id !== 1);
	}

	// ------------------------------------------------------------------ SEC-02 (al final: deja una IP falsa bloqueada 15 min)
	titulo('SEC-02');
	{
		const ipPrueba = `203.0.113.${10 + Math.floor(Math.random() * 200)}`;
		const cuerpo = { email: `nadie-${Date.now()}${DOMINIO_PRUEBA}`, password: 'passwordIncorrecta' };
		const conIp = (ip) => ({ body: cuerpo, headers: { 'X-Forwarded-For': ip } });

		let respuestas401 = 0;
		for (let i = 0; i < MAX_INTENTOS; i++) {
			const r = await http('POST', `${API_DIRECTA}/api/auth/login`, conIp(ipPrueba));
			if (r.status === 401) respuestas401++;
		}
		check('SEC-02', `${MAX_INTENTOS} logins fallidos desde ${ipPrueba} (LOGIN_MAX_INTENTOS=${MAX_INTENTOS})`, `${MAX_INTENTOS} × 401`,
			`${respuestas401} × 401`, respuestas401 === MAX_INTENTOS);

		const bloqueado = await http('POST', `${API_DIRECTA}/api/auth/login`, conIp(ipPrueba));
		check('SEC-02', `Intento ${MAX_INTENTOS + 1} desde la misma IP`, '429 con Retry-After',
			`${bloqueado.status}, Retry-After: ${bloqueado.headers.get('retry-after') ?? '(falta)'}`,
			bloqueado.status === 429 && Boolean(bloqueado.headers.get('retry-after')));

		const otraIp = await http('POST', `${API_DIRECTA}/api/auth/login`, conIp('203.0.113.250'));
		check('SEC-02', 'Otra IP no queda bloqueada por el bloqueo ajeno', 401, otraIp.status, otraIp.status === 401);

		const porNginx = await http('POST', api('/api/auth/login'), conIp(ipPrueba));
		check('SEC-02', 'Por nginx, mandar X-Forwarded-For con otra IP no cambia la IP que ve el backend', '401 (nginx pisa el header)',
			porNginx.status, porNginx.status === 401,
			'el puerto 8080 directo sí confía en el header, pero solo escucha en 127.0.0.1');
	}

	// ------------------------------------------------------------------ SEC-10
	titulo('SEC-10');
	{
		await espera(1000);
		const logs = docker(['logs', 'mediconecta-backend', '--since', inicio.toISOString()]);
		const lineas = logs.split(/\r?\n/);
		log(`  (${lineas.length} líneas de log del backend desde el inicio de los tests)`);

		const secretos = [A.password, B.password, adminNuevo.password, 'corta123', 'passwordIncorrecta'];
		const conPassword = lineas.filter((l) => secretos.some((s) => l.includes(s)));
		check('SEC-10', 'Ninguna contraseña (válida, débil o errónea) aparece en los logs', '0 líneas', `${conPassword.length} líneas`,
			conPassword.length === 0);

		const emails = [A.email, B.email, adminNuevo.email];
		const conEmail = lineas.filter((l) => emails.some((e) => l.includes(e)));
		for (const l of conEmail.slice(0, 3)) log(`        ${l.replace(/sec-[a-z0-9-]+@grupo3\.test/g, '<email-de-prueba>').slice(0, 220)}`);
		check('SEC-10', 'Ningún email de usuario aparece en los logs', '0 líneas', `${conEmail.length} líneas`, conEmail.length === 0,
			conEmail.length ? 'el email llega al log dentro del texto libre del ticket (TicketListener loguea el motivo)' : undefined);

		const tokens = lineas.filter((l) => l.includes(A.token.slice(-20)) || l.includes(A.refresh.slice(-20)));
		check('SEC-10', 'Ningún token JWT aparece en los logs', '0 líneas', `${tokens.length} líneas`, tokens.length === 0);
	}

	// ---- Resumen ------------------------------------------------------------------------
	log('');
	log('== Resumen por criterio');
	const resumen = Object.entries(CRITERIOS).map(([id, desc]) => {
		const propios = resultados.filter((r) => r.id === id && r.ok !== null);
		const fallas = propios.filter((r) => !r.ok).length;
		const veredicto = fallas === 0 ? 'CUMPLE' : fallas === propios.length ? 'NO CUMPLE' : 'CUMPLE PARCIAL';
		log(`  ${id} ${veredicto.padEnd(14)} ${propios.length - fallas}/${propios.length} checks · ${desc}`);
		return { id, descripcion: desc, veredicto, checks: propios.length, fallas };
	});
	log(`Fin: ${new Date().toISOString()}`);

	mkdirSync(DIR_EVIDENCIAS, { recursive: true });
	writeFileSync(new URL('resultados.json', DIR_EVIDENCIAS), JSON.stringify({ inicio, resumen, resultados }, null, 2));
	writeFileSync(new URL('resultados.txt', DIR_EVIDENCIAS), transcript.join('\n') + '\n');
}

if (process.argv.includes('--limpiar')) {
	await limpiar();
} else {
	await main();
}
