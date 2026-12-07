import { createContext, useContext } from 'react';
import type { LoginRequest, RegisterRequest, UsuarioResponse } from '../types/dto';

export interface AuthContextValue {
	usuario: UsuarioResponse | null;
	cargando: boolean;
	login: (req: LoginRequest) => Promise<UsuarioResponse>;
	register: (req: RegisterRequest) => Promise<UsuarioResponse>;
	logout: () => void;
}

/**
 * Contexto de la sesion. El componente que lo llena es AuthProvider (AuthProvider.tsx): va en
 * otro archivo para que este solo exporte el hook y Vite pueda recargar el componente en caliente.
 */
export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
	const ctx = useContext(AuthContext);
	if (!ctx) throw new Error('useAuth debe usarse dentro de un AuthProvider');
	return ctx;
}
