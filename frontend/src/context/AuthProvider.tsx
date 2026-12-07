import { useEffect, useState, type ReactNode } from 'react';
import { authApi } from '../api/auth';
import { getAccessToken, guardarTokens, limpiarTokens } from '../api/client';
import type { LoginRequest, RegisterRequest, UsuarioResponse } from '../types/dto';
import { AuthContext } from './AuthContext';

export function AuthProvider({ children }: { children: ReactNode }) {
	const [usuario, setUsuario] = useState<UsuarioResponse | null>(null);
	// Sin token guardado no hay sesion que validar: arranca sin "cargando".
	const [cargando, setCargando] = useState(() => Boolean(getAccessToken()));

	// Al montar, si hay un access token guardado, valida la sesion contra /api/auth/me.
	useEffect(() => {
		if (!getAccessToken()) return;
		authApi
			.me()
			.then(setUsuario)
			.catch(() => limpiarTokens())
			.finally(() => setCargando(false));
	}, []);

	async function login(req: LoginRequest) {
		const auth = await authApi.login(req);
		guardarTokens(auth);
		setUsuario(auth.usuario);
		return auth.usuario;
	}

	async function register(req: RegisterRequest) {
		const auth = await authApi.register(req);
		guardarTokens(auth);
		setUsuario(auth.usuario);
		return auth.usuario;
	}

	function logout() {
		limpiarTokens();
		setUsuario(null);
	}

	return (
		<AuthContext.Provider value={{ usuario, cargando, login, register, logout }}>
			{children}
		</AuthContext.Provider>
	);
}
