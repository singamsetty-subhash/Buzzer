package com.buzzerx.websocket;

import com.buzzerx.service.BuzzerEngineService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class WebSocketSessionEventListener {
    private final BuzzerEngineService buzzerEngineService;

    public WebSocketSessionEventListener(BuzzerEngineService buzzerEngineService) {
        this.buzzerEngineService = buzzerEngineService;
    }

    @EventListener
    public void handleDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();
        if (sessionId != null) {
            buzzerEngineService.markSessionDisconnectedByWsId(sessionId);
        }
    }
}
