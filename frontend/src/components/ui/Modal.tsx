import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { createPortal } from 'react-dom';

interface Props {
	title: string;
	description?: string;
	onClose: () => void;
	children: ReactNode;
	/** Botones de acción (confirmar/cancelar). Si no se pasa, el modal solo tiene la X para cerrar. */
	footer?: ReactNode;
	/** Para contenido con mas informacion que un formulario corto (ej. gestionar un usuario). */
	ancho?: boolean;
}

const FOCUSABLES =
	'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Modal generico: titulo + descripcion de que es esta accion, contenido libre, footer de acciones.
 * Cierra con Escape, con click en el fondo, o con la X — siempre alguna forma obvia de salir sin guardar.
 *
 * Accesibilidad: el foco entra al abrir, queda atrapado adentro mientras esta abierto
 * (Tab y Shift+Tab circulan), y vuelve al elemento que lo abrio al cerrar.
 */
export function Modal({ title, description, onClose, children, footer, ancho = false }: Props) {
	const cajaRef = useRef<HTMLDivElement>(null);
	const tituloId = useId();
	const descripcionId = useId();

	/*
	 * Quien abrio el modal, capturado en el primer render y no en el efecto:
	 * para cuando corren los efectos, un hijo pudo haberse llevado el foco,
	 * y guardariamos un elemento que esta por desaparecer.
	 */
	const [disparador] = useState<HTMLElement | null>(() => document.activeElement as HTMLElement | null);

	// onClose suele llegar como arrow inline, o sea con identidad nueva en cada render.
	// Si el efecto dependiera de el, se desmontaria y remontaria todo el tiempo: se perderia
	// la referencia al disparador y el foco saltaria fuera del modal mientras se escribe.
	const onCloseRef = useRef(onClose);
	useEffect(() => {
		onCloseRef.current = onClose;
	}, [onClose]);

	useEffect(() => {
		const caja = cajaRef.current;

		// Un formulario marca con data-autofocus el campo a completar primero, y el foco va ahi
		// (el lector de pantalla igual anuncia el titulo del dialogo al entrar). Sin marca, va al
		// contenedor: asi se lee el titulo antes que la primera accion. Lo hace el modal y no el
		// atributo autoFocus porque el foco al abrir es parte de lo que el modal ya administra.
		if (caja && !caja.contains(document.activeElement)) {
			(caja.querySelector<HTMLElement>('[data-autofocus]') ?? caja).focus();
		}

		function onKeyDown(e: KeyboardEvent) {
			if (e.key === 'Escape') {
				onCloseRef.current();
				return;
			}
			if (e.key !== 'Tab') return;
			if (!caja) return;
			const focusables = Array.from(caja.querySelectorAll<HTMLElement>(FOCUSABLES)).filter(
				(el) => el.offsetParent !== null,
			);
			if (focusables.length === 0) {
				e.preventDefault();
				caja.focus();
				return;
			}

			const primero = focusables[0];
			const ultimo = focusables[focusables.length - 1];
			const activo = document.activeElement;

			if (e.shiftKey && (activo === primero || activo === caja)) {
				e.preventDefault();
				ultimo.focus();
			} else if (!e.shiftKey && activo === ultimo) {
				e.preventDefault();
				primero.focus();
			}
		}

		document.addEventListener('keydown', onKeyDown);
		return () => {
			document.removeEventListener('keydown', onKeyDown);
			// Solo devolvemos el foco si el disparador sigue en el documento.
			if (disparador?.isConnected) disparador.focus();
		};
	}, [disparador]);

	// role="presentation" en el fondo: no es un control. Cerrar con un clic afuera es un atajo
	// del mouse; con el teclado se cierra con Escape (ver el keydown de arriba).
	return createPortal(
		<div className="modal-fondo" role="presentation" onClick={onClose}>
			<div
				ref={cajaRef}
				className={ancho ? 'modal-caja modal-caja-ancha' : 'modal-caja'}
				role="dialog"
				aria-modal="true"
				aria-labelledby={tituloId}
				aria-describedby={description ? descripcionId : undefined}
				tabIndex={-1}
				onClick={(e) => e.stopPropagation()}
			>
				<div className="modal-encabezado">
					<div>
						<h2 id={tituloId}>{title}</h2>
						{description && (
							<p id={descripcionId} className="modal-descripcion">
								{description}
							</p>
						)}
					</div>
					<button type="button" className="modal-cerrar" onClick={onClose} aria-label="Cerrar">
						{/* SVG dibujado y no el caracter "✕": un glifo de texto cambia de forma,
						    peso y alineacion segun la fuente que resuelva el navegador. */}
						<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true" focusable="false">
							<path
								d="M4 4l8 8M12 4l-8 8"
								stroke="currentColor"
								strokeWidth="1.75"
								strokeLinecap="round"
							/>
						</svg>
					</button>
				</div>
				<div className="modal-contenido">{children}</div>
				{footer && <div className="modal-footer">{footer}</div>}
			</div>
		</div>,
		document.body,
	);
}
