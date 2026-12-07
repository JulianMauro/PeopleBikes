package com.mediconecta.modulos.pago.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.mercadopago.FirmaWebhookMercadoPago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.service.WebhookLogService;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * El webhook es publico: el id del pago lo arma quien manda el pedido. Con firma invalida se
 * rechaza y queda en el log, y ese id no puede inventar otra linea del log (log injection).
 */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class MercadoPagoControllerTest {

	@Mock
	private MercadoPagoService mercadoPagoService;
	@Mock
	private FirmaWebhookMercadoPago firmaWebhook;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private WebhookLogService webhookLogService;
	@InjectMocks
	private MercadoPagoController controller;

	@Test
	void conFirmaInvalidaSeRechaza_yElIdNoParteLaLineaDelLog(CapturedOutput salida) {
		String id = "123\r\nINFO pago 123 confirmado";
		when(webhookLogService.recibir("payment", id, "req-1")).thenReturn(7L);
		when(firmaWebhook.esValida("firma-falsa", "req-1", id)).thenReturn(false);

		var respuesta = controller.webhook(Map.of("type", "payment", "data.id", id), null, "firma-falsa", "req-1");

		assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		verify(webhookLogService).resolver(7L, ResultadoWebhook.FIRMA_INVALIDA, "La firma x-signature no coincide");
		verify(mercadoPagoService, never()).procesarNotificacion(any());
		assertThat(salida.getOut()).contains("webhook de MP con firma invalida para el pago 123__INFO pago 123 confirmado")
				.doesNotContain("\nINFO pago 123 confirmado");
	}
}
