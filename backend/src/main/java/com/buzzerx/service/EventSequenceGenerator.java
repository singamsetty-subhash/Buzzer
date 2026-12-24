package com.buzzerx.service;

import com.buzzerx.repository.BuzzerEventRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Provides strictly increasing, server-authoritative event sequence numbers.
 * Uses Redis INCR when Redis coordination is enabled across multiple nodes,
 * and falls back to an AtomicLong seeded from DB MAX(event_sequence) on startup.
 */
@Service
public class EventSequenceGenerator {
    private static final Logger log = LoggerFactory.getLogger(EventSequenceGenerator.class);
    private static final String REDIS_SEQ_KEY = "buzzerx:global:event_sequence";

    private final BuzzerEventRepository eventRepository;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final boolean redisEnabled;
    private final AtomicLong localSequence = new AtomicLong(0);

    public EventSequenceGenerator(
            BuzzerEventRepository eventRepository,
            ObjectProvider<StringRedisTemplate> redisProvider,
            @Value("${app.redis.enabled:false}") boolean redisEnabled) {
        this.eventRepository = eventRepository;
        this.redisProvider = redisProvider;
        this.redisEnabled = redisEnabled;
    }

    @PostConstruct
    public void init() {
        long maxDbSeq = 0L;
        try {
            maxDbSeq = eventRepository.findMaxEventSequence();
        } catch (Exception e) {
            log.warn("Could not read initial max event sequence from DB: {}", e.getMessage());
        }
        localSequence.set(maxDbSeq);
        if (redisEnabled) {
            try {
                StringRedisTemplate redis = redisProvider.getIfAvailable();
                if (redis != null) {
                    String current = redis.opsForValue().get(REDIS_SEQ_KEY);
                    long currentRedis = current == null ? 0L : Long.parseLong(current);
                    if (currentRedis < maxDbSeq) {
                        redis.opsForValue().set(REDIS_SEQ_KEY, String.valueOf(maxDbSeq));
                    }
                }
            } catch (Exception e) {
                log.warn("Redis sequence initialization warning: {}", e.getMessage());
            }
        }
        log.info("Initialized EventSequenceGenerator starting after sequence {}", maxDbSeq);
    }

    public long nextSequence() {
        if (redisEnabled) {
            try {
                StringRedisTemplate redis = redisProvider.getIfAvailable();
                if (redis != null) {
                    Long next = redis.opsForValue().increment(REDIS_SEQ_KEY);
                    if (next != null) {
                        localSequence.accumulateAndGet(next, Math::max);
                        return next;
                    }
                }
            } catch (Exception e) {
                log.warn("Redis INCR failed, falling back to local sequence: {}", e.getMessage());
            }
        }
        return localSequence.incrementAndGet();
    }
}
