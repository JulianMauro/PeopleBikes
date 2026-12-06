import { cloneElement, isValidElement, useId, type ReactNode } from 'react';

interface Props {
	label: string;
	helpText?: string;
	required?: boolean;
	htmlFor?: string;
	children: ReactNode;
}

type Control = { id?: string; 'aria-describedby'?: string };

/**
 * Campo de formulario con label de verdad (no placeholder) + texto de ayuda explicando qué es.
 *
 * El label queda asociado al control: con htmlFor si viene, y si no, con un id generado que se
 * le pone al hijo (cuando es un único input/select/textarea sin id). Sin esa asociación el
 * lector de pantalla no anuncia el nombre del campo (defecto D-14, lo encontró un E2E).
 */
export function Field({ label, helpText, required, htmlFor, children }: Props) {
	const generado = useId();
	const ayudaId = `${generado}-ayuda`;
	const hijoSinId = !htmlFor && isValidElement<Control>(children) && !children.props.id;
	const idControl = htmlFor ?? (hijoSinId ? generado : undefined);
	const control = hijoSinId
		? cloneElement(children, {
				id: generado,
				...(helpText ? { 'aria-describedby': ayudaId } : {}),
			})
		: children;
	return (
		<div className="campo">
			<label htmlFor={idControl}>
				{label}
				{required && <span className="solo-lectores"> (obligatorio)</span>}
				{required && (
					<span className="campo-requerido" aria-hidden="true">
						*
					</span>
				)}
			</label>
			{control}
			{helpText && (
				<p className="campo-ayuda" id={ayudaId}>
					{helpText}
				</p>
			)}
		</div>
	);
}
