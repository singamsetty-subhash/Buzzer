package com.buzzerx.websocket;

import com.buzzerx.security.CustomUserDetails;
import com.buzzerx.security.CustomUserDetailsService;
import com.buzzerx.security.JwtTokenProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.security.Principal;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {
    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;

    public WebSocketAuthChannelInterceptor(JwtTokenProvider jwtTokenProvider, CustomUserDetailsService userDetailsService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
                throw new AccessDeniedException("Missing WebSocket JWT Authorization header");
            }
            String token = authHeader.substring(7);
            if (!jwtTokenProvider.validateToken(token)) {
                throw new AccessDeniedException("Invalid or expired WebSocket JWT token");
            }
            String email = jwtTokenProvider.getEmailFromToken(token);
            UserDetails userDetails = userDetailsService.loadUserByUsername(email);
            if (!userDetails.isEnabled()) {
                throw new AccessDeniedException("Account is disabled");
            }
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
            accessor.setUser(authentication);
            if (accessor.getSessionAttributes() != null && userDetails instanceof CustomUserDetails cud) {
                accessor.getSessionAttributes().put("userId", cud.getId());
                accessor.getSessionAttributes().put("role", cud.getRole());
            }
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String dest = accessor.getDestination();
            Principal principal = accessor.getUser();
            if (principal == null) {
                throw new AccessDeniedException("Unauthenticated WebSocket subscription");
            }
            if (dest != null && dest.startsWith("/topic/buzzer/events")) {
                boolean isAdmin = false;
                if (principal instanceof UsernamePasswordAuthenticationToken auth) {
                    isAdmin = auth.getAuthorities().stream()
                            .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
                }
                if (!isAdmin) {
                    throw new AccessDeniedException("Admin role required for /topic/buzzer/events");
                }
            }
        }
        return message;
    }
}
