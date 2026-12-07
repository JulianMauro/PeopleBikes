"""Genera la coleccion y el entorno de Postman (puntos 35 y 37).

    python3 postman/generar-coleccion.py

La coleccion se edita aca y se regenera: asi los pedidos, los tests y el script comun de
contrato quedan en un solo lugar y se revisan en el diff.
"""
import json, os, uuid

def req(nombre, metodo, ruta, cuerpo=None, token=None, tests=(), crudo=None):
    headers = [{"key": "Content-Type", "value": "application/json"}] if (cuerpo is not None or crudo is not None) else []
    if token:
        headers.append({"key": "Authorization", "value": "Bearer {{" + token + "}}"})
    r = {"method": metodo, "header": headers,
         "url": {"raw": "{{baseUrl}}" + ruta, "host": ["{{baseUrl}}"],
                 "path": [p for p in ruta.split("?")[0].split("/") if p]}}
    if "?" in ruta:
        q = ruta.split("?", 1)[1]
        r["url"]["query"] = [{"key": kv.split("=")[0], "value": kv.split("=", 1)[1] if "=" in kv else None} for kv in q.split("&")]
    if cuerpo is not None:
        r["body"] = {"mode": "raw", "raw": json.dumps(cuerpo, ensure_ascii=False, indent=2), "options": {"raw": {"language": "json"}}}
    if crudo is not None:
        r["body"] = {"mode": "raw", "raw": crudo}
    item = {"name": nombre, "request": r}
    if tests:
        item["event"] = [{"listen": "test", "script": {"type": "text/javascript", "exec": list(tests)}}]
    return item

def status(c):
    return f"pm.test('responde {c}', () => pm.response.to.have.status({c}));"

def carpeta(nombre, descripcion, items):
    return {"name": nombre, "description": descripcion, "item": items}

CORRIDA = "{{corrida}}"

contrato = carpeta("0. Contrato", "Baja el contrato OpenAPI publicado. El script de la coleccion lo usa para validar cada respuesta.", [
    req("GET /api/docs (contrato OpenAPI)", "GET", "/api/docs", tests=[
        status(200),
        "const spec = pm.response.json();",
        "pm.test('es OpenAPI 3', () => pm.expect(spec.openapi).to.match(/^3\\./));",
        "pm.test('publica mas de 100 operaciones', () => pm.expect(Object.keys(spec.paths).length).to.be.above(100));",
        "pm.collectionVariables.set('openapi', JSON.stringify({ paths: spec.paths, components: spec.components }));",
    ]),
])

admin = carpeta("1. Admin prepara la red", "Login del admin, almacen, estacion con 2 anclajes, una bici y un plan sin espera. HU-02, HU-09, HU-11, HU-12.", [
    req("Admin: login", "POST", "/api/auth/login", {"email": "{{adminEmail}}", "password": "{{adminPassword}}"}, tests=[
        status(200),
        "const r = pm.response.json();",
        "pm.test('trae access y refresh token', () => { pm.expect(r.accessToken).to.be.a('string'); pm.expect(r.refreshToken).to.be.a('string'); });",
        "pm.test('el usuario es ADMIN', () => pm.expect(r.usuario.rol).to.eql('ADMIN'));",
        "pm.collectionVariables.set('adminToken', r.accessToken);",
    ]),
    req("Admin: crear almacén", "POST", "/api/almacenes", {"nombre": "Depósito Newman " + CORRIDA, "direccion": "Av. Newman 100, CABA", "capacidad": 10}, "adminToken", [
        status(201), "pm.collectionVariables.set('almacenId', pm.response.json().id);",
    ]),
    req("Admin: crear estación", "POST", "/api/estaciones", {"nombre": "Estación Newman " + CORRIDA, "direccion": "Av. de Mayo 500, CABA", "latitud": -34.6085, "longitud": -58.3725, "capacidad": 2}, "adminToken", [
        status(201),
        "const e = pm.response.json();",
        "pm.test('queda activa con su capacidad', () => { pm.expect(e.activa).to.eql(true); pm.expect(e.capacidad).to.eql(2); });",
        "pm.collectionVariables.set('estacionId', e.id);",
    ]),
    req("Admin: anclaje 1", "POST", "/api/estaciones/{{estacionId}}/anclajes", {"numero": 1}, "adminToken", [
        status(201), "pm.collectionVariables.set('anclaje1Id', pm.response.json().id);",
    ]),
    req("Admin: anclaje 2", "POST", "/api/estaciones/{{estacionId}}/anclajes", {"numero": 2}, "adminToken", [
        status(201), "pm.collectionVariables.set('anclaje2Id', pm.response.json().id);",
    ]),
    req("Admin: anclaje 3 supera la capacidad (HU-09.2)", "POST", "/api/estaciones/{{estacionId}}/anclajes", {"numero": 3}, "adminToken", [
        status(409),
        "pm.test('el motivo habla de la capacidad', () => pm.expect(pm.response.json().detail).to.match(/capacidad/));",
    ]),
    req("Admin: alta de bici (HU-11.1)", "POST", "/api/bicicletas", {"codigo": "NM-" + CORRIDA, "almacenId": "{{almacenId}}"}, "adminToken", [
        status(201),
        "const b = pm.response.json();",
        "pm.test('queda DESACTIVADA en el almacén y sin anclaje', () => { pm.expect(b.estado).to.eql('DESACTIVADA'); pm.expect(b.almacenId).to.eql(Number(pm.collectionVariables.get('almacenId'))); pm.expect(b.anclajeId).to.eql(null); });",
        "pm.collectionVariables.set('biciId', b.id);",
        "pm.collectionVariables.set('biciCodigo', b.codigo);",
    ]),
    req("Admin: bici con código repetido (HU-11.2)", "POST", "/api/bicicletas", {"codigo": "NM-" + CORRIDA, "almacenId": "{{almacenId}}"}, "adminToken", [
        status(409),
    ]),
    req("Admin: traslado del almacén a la estación (HU-12.1)", "POST", "/api/movimientos-bicis", {"origenAlmacenId": "{{almacenId}}", "destinoEstacionId": "{{estacionId}}", "bicicletaIds": ["{{biciId}}"]}, "adminToken", [
        status(201),
        "pm.test('el traslado lleva la bici', () => pm.expect(pm.response.json().bicicletaIds).to.include(Number(pm.collectionVariables.get('biciId'))));",
    ]),
    req("Admin: la bici quedó DISPONIBLE en un anclaje", "GET", "/api/bicicletas/{{biciId}}", token="adminToken", tests=[
        status(200),
        "const b = pm.response.json();",
        "pm.test('DISPONIBLE y anclada', () => { pm.expect(b.estado).to.eql('DISPONIBLE'); pm.expect(b.anclajeId).to.be.a('number'); });",
        "pm.collectionVariables.set('anclajeBiciId', b.anclajeId);",
        "pm.collectionVariables.set('anclajeLibreId', b.anclajeId === Number(pm.collectionVariables.get('anclaje1Id')) ? pm.collectionVariables.get('anclaje2Id') : pm.collectionVariables.get('anclaje1Id'));",
    ]),
    req("Admin: crear plan sin espera", "POST", "/api/membresias", {"nombre": "Plan Newman " + CORRIDA, "tipo": "MENSUAL", "tiempoPermitidoMinutos": 60, "precio": 0, "tarifaMinutoExtra": 10, "viajesPorDia": 10, "tiempoEsperaMinutos": 0}, "adminToken", [
        status(201), "pm.collectionVariables.set('planId', pm.response.json().id);",
    ]),
])

cuenta = carpeta("2. Cuenta del cliente", "Registro, ingreso y permisos. HU-01, HU-02, HU-03.", [
    req("Registro (HU-01.1)", "POST", "/api/auth/register", {"nombre": "Nora", "apellido": "Newman", "email": "newman-" + CORRIDA + "@grupo3.test", "password": "Newman-2026!"}, tests=[
        status(201),
        "const r = pm.response.json();",
        "pm.test('queda CLIENTE y con sesión', () => { pm.expect(r.usuario.rol).to.eql('CLIENTE'); pm.expect(r.accessToken).to.be.a('string'); });",
        "pm.test('la respuesta no trae la contraseña', () => pm.expect(pm.response.text()).to.not.include('Newman-2026!'));",
    ]),
    req("Registro con email repetido (HU-01.2)", "POST", "/api/auth/register", {"nombre": "Nora", "apellido": "Newman", "email": "newman-" + CORRIDA + "@grupo3.test", "password": "Newman-2026!"}, tests=[
        status(409),
    ]),
    req("Registro con datos inválidos (HU-01.3)", "POST", "/api/auth/register", {"nombre": "", "apellido": "Newman", "email": "no-es-un-email", "password": "123"}, tests=[
        status(400),
    ]),
    req("Registro mandando rol ADMIN (HU-01.4)", "POST", "/api/auth/register", {"nombre": "Mal", "apellido": "Intencionado", "email": "newman-rol-" + CORRIDA + "@grupo3.test", "password": "Newman-2026!", "rol": "ADMIN"}, tests=[
        status(201),
        "pm.test('el rol se ignora: queda CLIENTE', () => pm.expect(pm.response.json().usuario.rol).to.eql('CLIENTE'));",
    ]),
    req("Login con contraseña incorrecta (HU-02.2)", "POST", "/api/auth/login", {"email": "newman-" + CORRIDA + "@grupo3.test", "password": "otra-clave-1"}, tests=[
        status(401),
    ]),
    req("Login (HU-02.1)", "POST", "/api/auth/login", {"email": "newman-" + CORRIDA + "@grupo3.test", "password": "Newman-2026!"}, tests=[
        status(200), "pm.collectionVariables.set('clienteToken', pm.response.json().accessToken);",
    ]),
    req("Mis datos", "GET", "/api/auth/me", token="clienteToken", tests=[
        status(200),
        "pm.test('es el usuario logueado', () => pm.expect(pm.response.json().email).to.eql('newman-' + pm.collectionVariables.get('corrida') + '@grupo3.test'));",
    ]),
    req("Mis datos sin token (HU-02.4)", "GET", "/api/auth/me", tests=[status(401)]),
    req("Un cliente no lista usuarios (HU-03.3)", "GET", "/api/usuarios", token="clienteToken", tests=[status(403)]),
])

viaje = carpeta("3. Plan y viaje", "Contratar, pagar, sacar y devolver la bici, con sus errores. HU-04 a HU-07.", [
    req("Sacar bici sin plan vigente (HU-06.2)", "POST", "/api/viajes/iniciar", {"codigoBicicleta": "{{biciCodigo}}"}, "clienteToken", [
        status(403),
        "pm.test('el motivo habla del plan', () => pm.expect(pm.response.json().detail).to.match(/plan|membres|suscrip/i));",
    ]),
    req("Contratar el plan (HU-04.1)", "POST", "/api/suscripciones", {"membresiaId": "{{planId}}"}, "clienteToken", [
        status(201),
        "const p = pm.response.json();",
        "pm.test('deja un pago PENDIENTE', () => pm.expect(p.estado).to.eql('PENDIENTE'));",
        "pm.collectionVariables.set('pagoId', p.id);",
    ]),
    req("Confirmar el pago (HU-05.1)", "POST", "/api/pagos/{{pagoId}}/confirmar", {"referenciaPasarela": "newman-" + CORRIDA}, "clienteToken", [
        status(200),
        "pm.test('queda PAGADO', () => pm.expect(pm.response.json().estado).to.eql('PAGADO'));",
    ]),
    req("Confirmar el mismo pago otra vez (HU-05.2)", "POST", "/api/pagos/{{pagoId}}/confirmar", {"referenciaPasarela": "newman-" + CORRIDA}, "clienteToken", [
        "// Idempotente a proposito: un webhook repetido de la pasarela devuelve el estado actual sin volver a aplicar nada.",
        status(200),
        "pm.test('sigue PAGADO', () => pm.expect(pm.response.json().estado).to.eql('PAGADO'));",
    ]),
    req("El plan se activó una sola vez (HU-05.2)", "GET", "/api/suscripciones", token="clienteToken", tests=[
        status(200),
        "const activas = pm.response.json().filter(s => s.estado === 'ACTIVA');",
        "pm.test('hay exactamente un plan activo', () => pm.expect(activas).to.have.lengthOf(1));",
        "pm.test('es el plan contratado', () => pm.expect(activas[0].membresiaId).to.eql(Number(pm.collectionVariables.get('planId'))));",
    ]),
    req("Ver estaciones", "GET", "/api/estaciones", token="clienteToken", tests=[
        status(200),
        "pm.test('incluye la estación nueva', () => pm.expect(pm.response.json().map(e => e.id)).to.include(Number(pm.collectionVariables.get('estacionId'))));",
    ]),
    req("Sacar una bici que no existe (HU-06.4)", "POST", "/api/viajes/iniciar", {"codigoBicicleta": "NO-EXISTE-" + CORRIDA}, "clienteToken", [
        status(404),
    ]),
    req("Sacar la bici (HU-06.1)", "POST", "/api/viajes/iniciar", {"codigoBicicleta": "{{biciCodigo}}"}, "clienteToken", [
        status(201),
        "const v = pm.response.json();",
        "pm.test('el viaje queda abierto con la bici pedida', () => {",
        "  pm.expect(v.fechaFin).to.eql(null);",
        "  pm.expect(v.codigoBicicleta).to.eql(pm.collectionVariables.get('biciCodigo'));",
        "});",
    ]),
    req("Sacar otra con un viaje en curso (HU-06.5)", "POST", "/api/viajes/iniciar", {"codigoBicicleta": "{{biciCodigo}}"}, "clienteToken", [
        status(409),
    ]),
    req("Viaje en curso", "GET", "/api/viajes/actual", token="clienteToken", tests=[
        status(200),
        "pm.test('es la bici que saqué', () => pm.expect(JSON.stringify(pm.response.json())).to.include(pm.collectionVariables.get('biciCodigo')));",
    ]),
    req("Devolver en un anclaje que no existe", "POST", "/api/viajes/finalizar", {"anclajeDestinoId": 999999999}, "clienteToken", [
        status(404),
    ]),
    req("Devolver la bici (HU-07.1)", "POST", "/api/viajes/finalizar", {"anclajeDestinoId": "{{anclajeLibreId}}"}, "clienteToken", [
        status(200),
        "const v = pm.response.json();",
        "pm.test('el viaje queda cerrado en el anclaje elegido', () => {",
        "  pm.expect(v.fechaFin).to.be.a('string');",
        "  pm.expect(v.anclajeDestinoId).to.eql(Number(pm.collectionVariables.get('anclajeLibreId')));",
        "});",
    ]),
    req("Devolver sin viaje en curso (HU-07.4)", "POST", "/api/viajes/finalizar", {"anclajeDestinoId": "{{anclajeBiciId}}"}, "clienteToken", [
        status(409),
    ]),
])

errores = carpeta("4. Errores", "Todo error sale en Problem Details (RFC 9457) sin detalles internos. Lo verifica el script de la colección.", [
    req("JSON mal formado", "POST", "/api/auth/login", token=None, crudo="{ esto no es JSON", tests=[status(400)]),
    req("Ruta inexistente", "GET", "/api/no-existe", token="clienteToken", tests=[status(404)]),
    req("Parámetro sin nombre en la URL (D-25)", "GET", "/api/tickets?=", token="clienteToken", tests=[status(400)]),
    req("Id con formato inválido", "GET", "/api/bicicletas/abc", token="adminToken", tests=[status(400)]),
])

PRE = [
    "// Un sufijo por corrida: la colección se puede correr muchas veces sobre la misma base.",
    "if (!pm.collectionVariables.get('corrida')) {",
    "  pm.collectionVariables.set('corrida', String(Date.now()).slice(-9));",
    "}",
]

TEST = [
    "// Se corre despues de CADA pedido.",
    "// 1) Todo error tiene que salir en Problem Details (RFC 9457), sin detalles internos.",
    "// 2) Toda respuesta exitosa tiene que cumplir el esquema que publica el contrato (/api/docs).",
    "const codigo = pm.response.code;",
    "const metodo = pm.request.method.toLowerCase();",
    "const ruta = pm.request.url.getPath();",
    "if (codigo >= 400) {",
    "  pm.test(`error ${codigo} en Problem Details (RFC 9457)`, () => {",
    "    pm.expect(pm.response.headers.get('Content-Type')).to.include('application/problem+json');",
    "    const p = pm.response.json();",
    "    pm.expect(p).to.include.keys('type', 'title', 'status', 'detail', 'instance');",
    "    pm.expect(p.status).to.eql(codigo);",
    "  });",
    "  pm.test('el error no muestra detalles internos', () => {",
    "    pm.expect(pm.response.text()).to.not.match(/Exception|\\tat |org\\.springframework|org\\.hibernate|SQL/);",
    "  });",
    "} else if (pm.collectionVariables.get('openapi') && ruta !== '/api/docs') {",
    "  const spec = JSON.parse(pm.collectionVariables.get('openapi'));",
    "  const entrada = Object.entries(spec.paths).find(([plantilla, ops]) => ops[metodo]",
    "    && new RegExp('^' + plantilla.replace(/\\{[^}]+\\}/g, '[^/]+') + '$').test(ruta));",
    "  pm.test(`contrato: ${metodo.toUpperCase()} ${ruta} está publicado en /api/docs`, () => pm.expect(entrada, 'operación no documentada').to.be.ok);",
    "  if (entrada) {",
    "    const respuestas = entrada[1][metodo].responses || {};",
    "    if (!respuestas[String(codigo)]) {",
    "      // springdoc documenta 200 para todo: las altas responden 201 (ver informe de ejecución).",
    "      console.log(`contrato: ${codigo} no documentado en ${metodo.toUpperCase()} ${entrada[0]} (documenta ${Object.keys(respuestas).join(', ')})`);",
    "    }",
    "    const doc = respuestas[String(codigo)] || respuestas['200'] || respuestas['default'];",
    "    const contenido = doc && doc.content && (doc.content['application/json'] || doc.content['*/*']);",
    "    if (contenido && contenido.schema && pm.response.text()) {",
    "      // springdoc no marca como nullable los campos opcionales que la API devuelve en null (D-26).",
    "      // Se valida con esos campos aceptando null: el tipo de todo valor presente se sigue exigiendo,",
    "      // y el desvio queda en el log para el informe.",
    "      const aceptarNull = (s) => {",
    "        if (Array.isArray(s)) return s.map(aceptarNull);",
    "        if (!s || typeof s !== 'object') return s;",
    "        const c = {};",
    "        Object.keys(s).forEach(k => { c[k] = aceptarNull(s[k]); });",
    "        if (c.properties) {",
    "          const requeridos = c.required || [];",
    "          Object.keys(c.properties).forEach(k => {",
    "            if (!requeridos.includes(k)) c.properties[k] = { anyOf: [c.properties[k], { type: 'null' }] };",
    "          });",
    "        }",
    "        return c;",
    "      };",
    "      const Ajv = require('ajv');",
    "      const opciones = { allErrors: true, unknownFormats: 'ignore', schemaId: 'auto', strict: false, validateFormats: false };",
    "      const esquema = Object.assign({}, contenido.schema, { components: spec.components });",
    "      const cuerpo = pm.response.json();",
    "      const estricto = new Ajv(opciones);",
    "      if (!estricto.validate(esquema, cuerpo)) {",
    "        console.log(`contrato: null no documentado en ${metodo.toUpperCase()} ${entrada[0]}: ${estricto.errorsText(estricto.errors)}`);",
    "      }",
    "      pm.test(`contrato: el cuerpo cumple el esquema de ${metodo.toUpperCase()} ${entrada[0]}`, () => {",
    "        const ajv = new Ajv(opciones);",
    "        const valido = ajv.validate(aceptarNull(esquema), cuerpo);",
    "        pm.expect(valido, ajv.errorsText(ajv.errors)).to.be.true;",
    "      });",
    "    }",
    "  }",
    "}",
]

coleccion = {
    "info": {
        "_postman_id": str(uuid.uuid5(uuid.NAMESPACE_URL, "peoplebikes-newman")),
        "name": "PeopleBikes API",
        "description": "Flujo principal de la API de PeopleBikes con sus casos negativos, y pruebas de contrato: cada respuesta exitosa se valida contra el esquema publicado en /api/docs y cada error contra Problem Details (RFC 9457).\n\nCorrer con Newman: bash postman/correr.sh (Docker, contra la app levantada con docker compose up --build).\nEn Postman: importar la colección y el entorno postman/local.postman_environment.json.",
        "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
    },
    "event": [
        {"listen": "prerequest", "script": {"type": "text/javascript", "exec": PRE}},
        {"listen": "test", "script": {"type": "text/javascript", "exec": TEST}},
    ],
    "variable": [{"key": k, "value": ""} for k in ["corrida", "openapi", "adminToken", "clienteToken", "almacenId", "estacionId", "anclaje1Id", "anclaje2Id", "biciId", "biciCodigo", "anclajeBiciId", "anclajeLibreId", "planId", "pagoId"]],
    "item": [contrato, admin, cuenta, viaje, errores],
}

entorno = {
    "id": str(uuid.uuid5(uuid.NAMESPACE_URL, "peoplebikes-local")),
    "name": "PeopleBikes local",
    "values": [
        {"key": "baseUrl", "value": "http://localhost", "type": "default", "enabled": True},
        {"key": "adminEmail", "value": "admin@mediconecta.com", "type": "default", "enabled": True},
        {"key": "adminPassword", "value": "admin1234", "type": "secret", "enabled": True},
    ],
    "_postman_variable_scope": "environment",
}

base = os.path.dirname(os.path.abspath(__file__)) + "/"
json.dump(coleccion, open(base + "PeopleBikes.postman_collection.json", "w"), ensure_ascii=False, indent=2)
json.dump(entorno, open(base + "local.postman_environment.json", "w"), ensure_ascii=False, indent=2)
n = sum(len(c["item"]) for c in coleccion["item"])
print("pedidos:", n)
