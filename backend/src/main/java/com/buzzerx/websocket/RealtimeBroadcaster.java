package com.buzzerx.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Broadcasts STOMP messages locally and optionally across multiple backend instances via Redis Pub/Sub.
 */
@Service
public class RealtimeBroadcaster {
    private static final Logger log = LoggerFactory.getLogger(RealtimeBroadcaster.class);

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final String channelPrefix;
    private final String instanceId;

    public RealtimeBroadcaster(
            SimpMessagingTemplate messagingTemplate,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectMapper objectMapper,
            @Value("${app.redis.enabled:false}") boolean redisEnabled,
            @Value("${app.redis.channel-prefix:buzzerx:ws}") String channelPrefix,
            @Value("${app.instance-id:buzzerx-node-1}") String instanceId) {
        this.messagingTemplate = messagingTemplate;
        this.redisTemplateProvider = redisTemplateProvider;
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.channelPrefix = channelPrefix;
        this.instanceId = instanceId;
    }

    public void broadcast(String destination, Object payload) {
        messagingTemplate.convertAndSend(destination, payload);
        relayIfEnabled(new RelayEnvelope(instanceId, destination, null, payload));
    }

    public void sendToUser(String userEmail, String destination, Object payload) {
        messagingTemplate.convertAndSendToUser(userEmail, destination, payload);
        relayIfEnabled(new RelayEnvelope(instanceId, destination, userEmail, payload));
    }

    public void deliverFromRedis(String json) {
        try {
            RelayEnvelope envelope = objectMapper.readValue(json, RelayEnvelope.class);
            if (instanceId.equals(envelope.originInstanceId())) {
                return; // Already delivered locally
            }
            if (envelope.targetUser() != null) {
                messagingTemplate.convertAndSendToUser(envelope.targetUser(), envelope.destination(), envelope.payload());
            } else {
                messagingTemplate.convertAndSend(envelope.destination(), envelope.payload());
            }
        } catch (Exception e) {
            log.warn("Failed to relay Redis WebSocket message: {}", e.getMessage());
        }
    }

    private void relayIfEnabled(RelayEnvelope envelope) {
        if (!redisEnabled) return;
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) return;
        try {
            String json = objectMapper.writeValueAsString(envelope);
            redis.convertAndSend(channelPrefix + ":broadcast", json);
        } catch (Exception e) {
            log.warn("Redis Pub/Sub publish failed (local delivery succeeded): {}", e.getMessage());
        }
    }

    public record RelayEnvelope(
            String originInstanceId,
            String destination,
            String targetUser,
            Object payload
    ) {}

    @Configuration
    @ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
    public static class RedisListenerConfig {
        @Bean
        public RedisMessageListenerContainer redisMessageListenerContainer(
                RedisConnectionFactory connectionFactory,
                RealtimeBroadcaster broadcaster,
                @Value("${app.redis.channel-prefix:buzzerx:ws}") String prefix) {
            RedisMessageListenerContainer container = new RedisMessageListenerContainer();
            container.setConnectionFactory(connectionFactory);
            MessageListener listener = (Message message, byte[] pattern) -> {
                String body = new String(message.getBody(), StandardCharsets.UTF_8);
                broadcaster.deliverFromRedis(body);
            };
            container.addMessageListener(listener, new ChannelTopic(prefix + ":broadcast"));
            return container;
        }
    }
}
