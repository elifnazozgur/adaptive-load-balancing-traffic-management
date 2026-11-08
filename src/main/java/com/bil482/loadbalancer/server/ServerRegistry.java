package com.bil482.loadbalancer.server;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Fixed backend pool with identifier lookup (SDD §6.2 C3).
 * Its immutable, insertion-ordered list can be reused for routing decisions without
 * allocating a new candidate list for every request (SDD §12.2).
 */
public final class ServerRegistry {
    private final List<Backend> backends;
    private final Map<String, Backend> byId;

    public ServerRegistry(List<? extends Backend> backends) {
        this.backends = List.copyOf(Objects.requireNonNull(backends, "backends"));
        Map<String, Backend> indexed = new LinkedHashMap<>();
        for (Backend backend : this.backends) {
            String id = Objects.requireNonNull(backend.id(), "backend.id");
            if (id.isBlank()) {
                throw new IllegalArgumentException("backend id must not be blank");
            }
            if (indexed.putIfAbsent(id, backend) != null) {
                throw new IllegalArgumentException("duplicate backend id: " + id);
            }
        }
        byId = Map.copyOf(indexed);
    }

    /** Returns the backend or rejects an unknown id with the allowed identifiers. */
    public Backend resolve(String id) {
        Objects.requireNonNull(id, "id");
        Backend backend = byId.get(id);
        if (backend == null) {
            throw new IllegalArgumentException("Unknown backend '" + id + "'. Valid identifiers: "
                    + backends.stream().map(Backend::id).toList());
        }
        return backend;
    }

    /** Returns the same immutable backend list in configuration order on every call. */
    public List<Backend> all() {
        return backends;
    }
}
