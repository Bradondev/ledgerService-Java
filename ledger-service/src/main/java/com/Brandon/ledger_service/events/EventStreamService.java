package com.Brandon.ledger_service.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

// Real-time updates over Server-Sent Events. Each open browser tab holds one
// long-lived GET /api/events/stream response; when that user's data changes we
// write an event to every one of their streams. Events are never sent to
// other users' streams.
@Service
public class EventStreamService {

    private static final Logger log = LoggerFactory.getLogger(EventStreamService.class);
    private static final Duration STREAM_TIMEOUT = Duration.ofMinutes(30);

    private final Map<UUID, List<SseEmitter>> emittersByOwner = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID ownerId) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT.toMillis());
        List<SseEmitter> emitters = emittersByOwner.computeIfAbsent(ownerId, id -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        Runnable remove = () -> emitters.remove(emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());

        send(emitter, "connected", Map.of("at", Instant.now().toString()));
        return emitter;
    }

    public void publish(LedgerEvent event) {
        List<SseEmitter> emitters = emittersByOwner.getOrDefault(event.ownerId(), List.of());
        for (SseEmitter emitter : emitters) {
            if (!send(emitter, event.type(), event.data())) {
                emitters.remove(emitter);
            }
        }
    }

    public int openStreamCount() {
        return emittersByOwner.values().stream().mapToInt(List::size).sum();
    }

    // Proxies and load balancers drop idle connections; a comment line every
    // 20s keeps the stream open without the client seeing an event.
    @Scheduled(fixedRate = 20_000)
    public void heartbeat() {
        emittersByOwner.values().forEach(emitters -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().comment("keep-alive"));
                } catch (IOException | IllegalStateException e) {
                    emitters.remove(emitter);
                }
            }
        });
    }

    private boolean send(SseEmitter emitter, String type, Object data) {
        try {
            emitter.send(SseEmitter.event().name(type).data(data, MediaType.APPLICATION_JSON));
            return true;
        } catch (IOException | IllegalStateException e) {
            log.debug("Dropping closed event stream: {}", e.getMessage());
            return false;
        }
    }
}
