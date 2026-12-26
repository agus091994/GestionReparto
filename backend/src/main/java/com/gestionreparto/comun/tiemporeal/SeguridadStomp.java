package com.gestionreparto.comun.tiemporeal;

import com.gestionreparto.comun.seguridad.AutenticadorJwt;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import java.security.Principal;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

@Component
class SeguridadStomp implements ChannelInterceptor {

    /** El nombre del principal es el id: es la dirección de los mensajes a un usuario. */
    record Conectado(UsuarioActual usuario) implements Principal {
        @Override
        public String getName() {
            return usuario.id().toString();
        }
    }

    private final JwtDecoder decoder;
    private final AutenticadorJwt autenticador;
    private final ConexionesAbiertas conexiones;

    SeguridadStomp(JwtDecoder decoder, AutenticadorJwt autenticador, ConexionesAbiertas conexiones) {
        this.decoder = decoder;
        this.autenticador = autenticador;
        this.conexiones = conexiones;
    }

    @Override
    public Message<?> preSend(Message<?> mensaje, MessageChannel canal) {
        var stomp = MessageHeaderAccessor.getAccessor(mensaje, StompHeaderAccessor.class);
        if (stomp == null || stomp.getCommand() == null) {
            return mensaje; // latidos
        }
        var comando = stomp.getCommand();
        if (comando == StompCommand.CONNECT || comando == StompCommand.STOMP) {
            var usuario = autenticar(stomp.getFirstNativeHeader("Authorization"));
            stomp.setUser(new Conectado(usuario));
            conexiones.asociar(stomp.getSessionId(), usuario.id());
        } else if (comando == StompCommand.SUBSCRIBE) {
            autorizar(stomp.getUser(), stomp.getDestination());
        } else if (comando == StompCommand.SEND) {
            throw new AccessDeniedException("El canal es solo de lectura");
        }
        return mensaje;
    }

    private UsuarioActual autenticar(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new AccessDeniedException("Falta el token");
        }
        Authentication auth = autenticador.autenticar(decoder.decode(header.substring(7)));
        return (UsuarioActual) auth.getPrincipal();
    }

    private static void autorizar(Principal principal, String destino) {
        if (principal instanceof Conectado(var usuario) && destino != null) {
            // Destino exacto, sin comodines que puedan abarcar los canales del admin
            boolean propio = destino.startsWith("/user/queue/");
            boolean deAdmin = destino.startsWith("/topic/admin/") && usuario.esAdmin();
            if ((propio || deAdmin) && !destino.contains("*")) {
                return;
            }
        }
        throw new AccessDeniedException("Sin permiso para escuchar " + destino);
    }
}
