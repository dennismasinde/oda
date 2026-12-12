package io.madden.notify;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Delivers a new notification to every browser tab currently open for that recipient. Purely in memory:
 * the persisted row is the source of truth, so a tab that was closed simply sees it next time it loads.
 * (Single-server only. Behind several instances, swap this for Redis pub/sub or similar.)
 */
@Component
public class NotificationBroadcaster {

    private final Map<String, List<Consumer<NotificationItem>>> listeners = new ConcurrentHashMap<>();

    /** Starts listening for these recipient keys. Run the returned Runnable to stop (on detach). */
    public Runnable register(Collection<String> keys, Consumer<NotificationItem> listener) {
        List<String> mine = List.copyOf(keys);
        for (String k : mine) listeners.computeIfAbsent(k, x -> new CopyOnWriteArrayList<>()).add(listener);
        return () -> {
            for (String k : mine) {
                List<Consumer<NotificationItem>> list = listeners.get(k);
                if (list != null) list.remove(listener);
            }
        };
    }

    void broadcast(String key, NotificationItem item) {
        List<Consumer<NotificationItem>> list = listeners.get(key);
        if (list == null) return;
        for (Consumer<NotificationItem> l : list) {
            try {
                l.accept(item);
            } catch (RuntimeException ignored) {
                // a tab that closed between the lookup and the push: nothing to do
            }
        }
    }
}
