package com.gestionreparto.comun.tiemporeal;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/** El navegador solo escucha: los cambios se hacen siempre por la API REST. */
@Configuration
@EnableWebSocketMessageBroker
class TiempoRealConfig implements WebSocketMessageBrokerConfigurer {

    private final SeguridadStomp seguridad;
    private final ConexionesAbiertas conexiones;

    TiempoRealConfig(SeguridadStomp seguridad, ConexionesAbiertas conexiones) {
        this.seguridad = seguridad;
        this.conexiones = conexiones;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(seguridad);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(conexiones);
    }
}
