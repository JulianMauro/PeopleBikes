// Prueba de carga de PeopleBikes con k6 (punto 29).
//
// Meta de la catedra: 50 usuarios concurrentes durante 5 minutos sobre 3 endpoints
// criticos, con p95 < 500 ms y menos de 1 % de errores.
//
// Endpoints criticos elegidos (los del flujo principal de un cliente):
//   1. POST /api/auth/login              -> todo usuario entra por aca
//   2. GET  /api/estaciones              -> el mapa y la pantalla de inicio
//   3. POST /api/viajes/iniciar + POST /api/viajes/finalizar -> sacar y devolver la bici
//
// Cada usuario virtual (VU) es un cliente con su propio plan pago, su bici y su anclaje:
// asi dos VU nunca pelean por la misma bici y un 409 seria un error real, no del script.
// Los datos se crean en setup() por la API, con nombres unicos por corrida.
//
// Correr: bash carga/correr.sh   (usa la imagen de k6 en Docker, no hay que instalar nada)

import http from 'k6/http';
import { check, sleep, fail } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost';
const API = `${BASE}/api`;
const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@mediconecta.com';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD || 'admin1234';
const USUARIOS = Number(__ENV.USUARIOS || 50);
const DURACION = __ENV.DURACION || '5m';
const PASSWORD = 'CargaK6-2026!';

const ESTACIONES = 5;
const ANCLAJES_POR_ESTACION = Math.ceil(USUARIOS / ESTACIONES) + 2;

export const options = {
	setupTimeout: '10m',
	scenarios: {
		clientes: {
			executor: 'constant-vus',
			vus: USUARIOS,
			duration: DURACION,
		},
	},
	thresholds: {
		// Metas globales de la catedra.
		http_req_failed: ['rate<0.01'],
		'http_req_duration{fase:carga}': ['p(95)<500'],
		// La misma meta, por endpoint: un endpoint lento no se esconde en el promedio.
		'http_req_duration{endpoint:login}': ['p(95)<500'],
		'http_req_duration{endpoint:estaciones}': ['p(95)<500'],
		'http_req_duration{endpoint:iniciar_viaje}': ['p(95)<500'],
		'http_req_duration{endpoint:finalizar_viaje}': ['p(95)<500'],
		checks: ['rate>0.99'],
	},
};

// ---- Ayudas -----------------------------------------------------------------

const JSON_HEADERS = { 'Content-Type': 'application/json' };

function llamar(metodo, ruta, cuerpo, token, tags) {
	const params = {
		headers: token ? { ...JSON_HEADERS, Authorization: `Bearer ${token}` } : JSON_HEADERS,
		tags: tags || { fase: 'preparacion' },
	};
	const body = cuerpo === undefined ? null : JSON.stringify(cuerpo);
	return http.request(metodo, API + ruta, body, params);
}

function exigir(res, esperado, que) {
	if (res.status !== esperado) {
		fail(`${que}: se esperaba ${esperado} y vino ${res.status} ${res.body}`);
	}
	return res.body ? res.json() : null;
}

function login(email, password, tags) {
	return llamar('POST', '/auth/login', { email, password }, null, tags);
}

// ---- Preparacion (una sola vez, no cuenta para las metricas de carga) ---------

export function setup() {
	const corrida = `${Date.now()}`.slice(-8);
	const admin = exigir(login(ADMIN_EMAIL, ADMIN_PASSWORD), 200, 'login admin').accessToken;

	const almacen = exigir(
		llamar('POST', '/almacenes', { nombre: `Deposito k6 ${corrida}`, direccion: 'Av. Carga 100, CABA', capacidad: USUARIOS + 10 }, admin),
		201, 'crear almacen');

	const estaciones = [];
	for (let e = 0; e < ESTACIONES; e++) {
		const est = exigir(llamar('POST', '/estaciones', {
			nombre: `Estacion k6 ${corrida}-${e + 1}`,
			direccion: `Av. de Mayo ${1000 + e * 100}, CABA`,
			latitud: -34.6 - e / 1000,
			longitud: -58.38 - e / 1000,
			capacidad: ANCLAJES_POR_ESTACION,
		}, admin), 201, 'crear estacion');
		for (let n = 1; n <= ANCLAJES_POR_ESTACION; n++) {
			exigir(llamar('POST', `/estaciones/${est.id}/anclajes`, { numero: n }, admin), 201, 'crear anclaje');
		}
		estaciones.push(est.id);
	}

	const bicis = [];
	for (let i = 0; i < USUARIOS; i++) {
		bicis.push(exigir(llamar('POST', '/bicicletas', { codigo: `K6-${corrida}-${i + 1}`, almacenId: almacen.id }, admin),
			201, 'crear bici'));
	}
	// Del almacen a las estaciones, repartidas: quedan ancladas y DISPONIBLES.
	const porEstacion = Math.ceil(USUARIOS / ESTACIONES);
	estaciones.forEach((estacionId, e) => {
		const lote = bicis.slice(e * porEstacion, (e + 1) * porEstacion).map((b) => b.id);
		if (lote.length) {
			exigir(llamar('POST', '/movimientos-bicis', { origenAlmacenId: almacen.id, destinoEstacionId: estacionId, bicicletaIds: lote }, admin),
				201, 'mover bicis');
		}
	});

	const plan = exigir(llamar('POST', '/membresias', {
		nombre: `Plan k6 ${corrida}`,
		tipo: 'MENSUAL',
		tiempoPermitidoMinutos: 60,
		precio: 0,
		tarifaMinutoExtra: 10,
		viajesPorDia: 1000,
		tiempoEsperaMinutos: 0,
	}, admin), 201, 'crear plan');

	const usuarios = [];
	for (let i = 0; i < USUARIOS; i++) {
		const email = `k6-${corrida}-${i + 1}@carga.test`;
		exigir(llamar('POST', '/auth/register', { nombre: 'Carga', apellido: `K6 ${i + 1}`, email, password: PASSWORD }), 201, 'registro');
		const token = exigir(login(email, PASSWORD), 200, 'login cliente').accessToken;
		exigir(llamar('POST', '/suscripciones', { membresiaId: plan.id }, token), 201, 'contratar plan');
		const pendiente = exigir(llamar('GET', '/pagos', undefined, token), 200, 'listar pagos')
			.find((p) => p.estado === 'PENDIENTE');
		if (pendiente) {
			exigir(llamar('POST', `/pagos/${pendiente.id}/confirmar`, { referenciaPasarela: `k6-${corrida}-${i + 1}` }, token),
				200, 'pagar plan');
		}
		const bici = exigir(llamar('GET', `/bicicletas/${bicis[i].id}`, undefined, admin), 200, 'ver bici');
		usuarios.push({ email, codigo: bici.codigo, anclajeId: bici.anclajeId });
	}
	return { usuarios };
}

// ---- Carga: lo que hace cada cliente, una y otra vez durante 5 minutos --------

export default function (datos) {
	const yo = datos.usuarios[(__VU - 1) % datos.usuarios.length];

	const resLogin = login(yo.email, PASSWORD, { fase: 'carga', endpoint: 'login' });
	if (!check(resLogin, { 'login 200': (r) => r.status === 200 })) {
		sleep(1);
		return;
	}
	const token = resLogin.json().accessToken;
	sleep(0.5);

	const resEstaciones = llamar('GET', '/estaciones', undefined, token, { fase: 'carga', endpoint: 'estaciones' });
	check(resEstaciones, {
		'estaciones 200': (r) => r.status === 200,
		'estaciones trae la lista': (r) => r.status === 200 && Array.isArray(r.json()) && r.json().length > 0,
	});
	sleep(0.5);

	const resIniciar = llamar('POST', '/viajes/iniciar', { codigoBicicleta: yo.codigo }, token, { fase: 'carga', endpoint: 'iniciar_viaje' });
	const inicio = check(resIniciar, { 'iniciar viaje 201': (r) => r.status === 201 });
	sleep(1);

	if (inicio) {
		const resFinalizar = llamar('POST', '/viajes/finalizar', { anclajeDestinoId: yo.anclajeId }, token, { fase: 'carga', endpoint: 'finalizar_viaje' });
		check(resFinalizar, { 'finalizar viaje 200': (r) => r.status === 200 });
	}
	sleep(1);
}

// ---- Resumen: JSON completo y un texto corto con lo que pide la catedra -------

function ms(v) {
	return v === undefined ? '-' : `${v.toFixed(1)} ms`;
}

export function handleSummary(data) {
	const m = data.metrics;
	const fila = (nombre, clave) => {
		const met = m[clave];
		if (!met) return `  ${nombre.padEnd(18)} sin datos`;
		const v = met.values;
		const ok = met.thresholds ? Object.values(met.thresholds).every((t) => t.ok) : true;
		return `  ${nombre.padEnd(18)} p95 ${ms(v['p(95)']).padStart(10)}  mediana ${ms(v.med).padStart(10)}  max ${ms(v.max).padStart(10)}  ${ok ? 'OK' : 'NO CUMPLE'}`;
	};
	const fallidas = m.http_req_failed ? m.http_req_failed.values : { rate: 0, passes: 0, fails: 0 };
	const reqsCarga = m['http_reqs{fase:carga}'];
	const texto = [
		'',
		`PeopleBikes - prueba de carga: ${USUARIOS} usuarios, ${DURACION}`,
		`Fecha: ${new Date().toISOString()}  Destino: ${BASE}`,
		'',
		'Tiempos de respuesta (meta p95 < 500 ms):',
		fila('todos (carga)', 'http_req_duration{fase:carga}'),
		fila('login', 'http_req_duration{endpoint:login}'),
		fila('estaciones', 'http_req_duration{endpoint:estaciones}'),
		fila('iniciar viaje', 'http_req_duration{endpoint:iniciar_viaje}'),
		fila('finalizar viaje', 'http_req_duration{endpoint:finalizar_viaje}'),
		'',
		`Errores HTTP (meta < 1 %): ${(fallidas.rate * 100).toFixed(2)} %  (${fallidas.passes} de ${fallidas.passes + fallidas.fails} pedidos)`,
		`Checks OK: ${m.checks ? (m.checks.values.rate * 100).toFixed(2) : '-'} %`,
		`Pedidos totales: ${m.http_reqs.values.count}  (${m.http_reqs.values.rate.toFixed(1)} por segundo)`,
		`Iteraciones (sesiones completas): ${m.iterations ? m.iterations.values.count : 0}`,
		'',
	].join('\n');
	const salida = __ENV.SALIDA || 'carga/resultados';
	return {
		stdout: texto,
		[`${salida}/resumen.txt`]: texto,
		[`${salida}/resumen.json`]: JSON.stringify(data, null, 2),
	};
}
