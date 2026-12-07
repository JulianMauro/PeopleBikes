package com.mediconecta.mensajeria.config;

import java.util.List;

import org.apache.activemq.ActiveMQConnectionFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jms.autoconfigure.DefaultJmsListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.config.DefaultJmsListenerContainerFactory;
import org.springframework.jms.connection.SingleConnectionFactory;


/**
 * Suscripciones a topicos. Son DURABLES: si la app esta apagada cuando se publica, el broker le
 * guarda el mensaje a cada suscriptor. Para eso el broker tiene que reconocer al cliente, y por
 * eso los topicos usan una conexion propia con clientId (una sola por broker: con varias
 * instancias del backend, cada una necesitaria el suyo).
 */
@Configuration
public class TopicoConfig implements DisposableBean {

	private final SingleConnectionFactory conexion;

	public TopicoConfig(@Value("${spring.activemq.broker-url}") String url,
			@Value("${spring.activemq.user:}") String usuario,
			@Value("${spring.activemq.password:}") String clave) {
		ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(usuario, clave, url);
		// La app no manda ObjectMessage (JmsConfig usa JSON). Si llegara uno, solo se deserializan
		// clases de los paquetes de mensajeria, nunca cualquier clase del classpath (java:S5301).
		factory.setTrustAllPackages(false);
		factory.setTrustedPackages(List.of(
				"com.mediconecta.modulos.tickets.messaging",
				"com.mediconecta.modulos.chatP2P.messaging",
				"com.mediconecta.modulos.viaje.messaging"));
		JmsConfig.aplicarLimites(factory);
		// No es un @Bean: si lo fuera, Spring Boot dejaria de crear la conexion comun de la app.
		this.conexion = new SingleConnectionFactory(factory);
		this.conexion.setClientId("peoplebikes-backend");
		this.conexion.setReconnectOnException(true);
	}

	@Bean
	public DefaultJmsListenerContainerFactory topicoListenerFactory(
			DefaultJmsListenerContainerFactoryConfigurer configurador) {
		DefaultJmsListenerContainerFactory factory = new DefaultJmsListenerContainerFactory();
		configurador.configure(factory, conexion);
		factory.setPubSubDomain(true);
		factory.setSubscriptionDurable(true);
		return factory;
	}

	@Override
	public void destroy() {
		conexion.destroy();
	}
}
