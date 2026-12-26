package com.gestionreparto.comun.tiemporeal;

import com.gestionreparto.usuario.UsuarioService.AccesoModificado;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

/** Corta el WebSocket de un usuario cuando se lo desactiva o le cambian el rol o la contraseña. */
@Component
class ConexionesAbiertas implements WebSocketHandlerDecoratorFactory {

    private static final Logger log = LoggerFactory.getLogger(ConexionesAbiertas.class);

    private final Map<String, WebSocketSession> sesiones = new ConcurrentHashMap<>();
    private final Map<String, Long> usuarios = new ConcurrentHashMap<>();

    void asociar(String sesionId, Long usuarioId) {
        usuarios.put(sesionId, usuarioId);
    }

    @TransactionalEventListener
    void alModificarAcceso(AccesoModificado evento) {
        usuarios.forEach((sesionId, usuarioId) -> {
            var sesion = sesiones.get(sesionId);
            if (usuarioId.equals(evento.usuarioId()) && sesion != null) {
                try {
                    sesion.close(CloseStatus.POLICY_VIOLATION);
                } catch (IOException e) {
                    log.warn("No se pudo cerrar la conexión {}", sesionId, e);
                }
            }
        });
    }

    @Override
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession sesion) throws Exception {
                sesiones.put(sesion.getId(), sesion);
                super.afterConnectionEstablished(sesion);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession sesion, CloseStatus estado) throws Exception {
                sesiones.remove(sesion.getId());
                usuarios.remove(sesion.getId());
                super.afterConnectionClosed(sesion, estado);
            }
        };
    }
}
