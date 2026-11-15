package com.bil482.loadbalancer.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ServerRegistryTest {
    @Test
    void preservesRegistrationOrderAndResolvesTheOriginalObjects() {
        StubBackend third = backend("S3");
        StubBackend first = backend("S1");
        StubBackend second = backend("S2");
        List<StubBackend> backends = List.of(third, first, second);

        ServerRegistry registry = new ServerRegistry(backends);

        assertEquals(backends, registry.all());
        assertSame(third, registry.resolve("S3"));
        assertSame(first, registry.resolve("S1"));
        assertSame(second, registry.resolve("S2"));
    }

    @Test
    void takesASnapshotOfTheInputList() {
        StubBackend first = backend("S1");
        StubBackend second = backend("S2");
        StubBackend replacement = backend("S3");
        List<StubBackend> input = new ArrayList<>(List.of(first, second));
        ServerRegistry registry = new ServerRegistry(input);

        input.clear();
        input.add(replacement);

        assertEquals(List.of(first, second), registry.all());
        assertSame(first, registry.resolve("S1"));
        assertSame(second, registry.resolve("S2"));
        assertThrows(IllegalArgumentException.class, () -> registry.resolve("S3"));
    }

    @Test
    void reusesOneImmutableBackendListForRouting() {
        ServerRegistry registry = new ServerRegistry(List.of(backend("S1"), backend("S2")));
        List<Backend> all = registry.all();

        assertSame(all, registry.all(), "Routing should reuse the registered backend list");
        assertThrows(UnsupportedOperationException.class, () -> all.add(backend("S3")));
        assertThrows(UnsupportedOperationException.class, () -> all.set(0, backend("S3")));
        assertThrows(UnsupportedOperationException.class, all::clear);
        assertEquals(List.of("S1", "S2"), registry.all().stream().map(Backend::id).toList());
    }

    @Test
    void allowsAnEmptyRegistryWithNoResolvableBackend() {
        ServerRegistry registry = new ServerRegistry(List.of());

        assertTrue(registry.all().isEmpty());
        assertSame(registry.all(), registry.all());
        assertThrows(UnsupportedOperationException.class,
                () -> registry.all().add(backend("S1")));
        assertThrows(IllegalArgumentException.class, () -> registry.resolve("S1"));
    }

    @Test
    void rejectsNullInputList() {
        assertThrows(NullPointerException.class, () -> new ServerRegistry(null));
    }

    @Test
    void rejectsNullBackend() {
        assertThrows(NullPointerException.class,
                () -> new ServerRegistry(Arrays.asList(backend("S1"), null)));
    }

    @Test
    void rejectsBackendWithNullIdentity() {
        assertThrows(NullPointerException.class,
                () -> new ServerRegistry(List.of(backend(null))));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void rejectsBackendWithBlankIdentity(String id) {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerRegistry(List.of(backend(id))));
    }

    @Test
    void rejectsDifferentBackendsWithTheSameIdentity() {
        StubBackend first = new StubBackend("S1", 1, 100, 0);
        StubBackend duplicate = new StubBackend("S1", 4, 200, 3);

        assertThrows(IllegalArgumentException.class,
                () -> new ServerRegistry(List.of(first, duplicate)));
    }

    @Test
    void rejectsTheSameBackendRegisteredTwice() {
        StubBackend backend = backend("S1");

        assertThrows(IllegalArgumentException.class,
                () -> new ServerRegistry(List.of(backend, backend)));
    }

    @Test
    void rejectsNullLookupIdentity() {
        ServerRegistry registry = new ServerRegistry(List.of(backend("S1")));

        assertThrows(NullPointerException.class, () -> registry.resolve(null));
    }

    @Test
    void unknownIdentityListsValidIdentifiersInRegistrationOrder() {
        ServerRegistry registry = new ServerRegistry(List.of(
                backend("backend-ZETA"), backend("backend-ALPHA"), backend("backend-MIDDLE")));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> registry.resolve("missing-backend"));
        String message = exception.getMessage();

        assertNotNull(message);
        assertTrue(message.contains("missing-backend"), message);
        assertTrue(message.contains("backend-ZETA"), message);
        assertTrue(message.contains("backend-ALPHA"), message);
        assertTrue(message.contains("backend-MIDDLE"), message);
        assertTrue(message.indexOf("backend-ZETA") < message.indexOf("backend-ALPHA"), message);
        assertTrue(message.indexOf("backend-ALPHA") < message.indexOf("backend-MIDDLE"), message);
    }

    private static StubBackend backend(String id) {
        return new StubBackend(id, 1, 100, 0);
    }

    private record StubBackend(String id, int weight, int capacity, int activeConnections)
            implements Backend {
        @Override
        public HealthStatus status() {
            return HealthStatus.HEALTHY;
        }

        @Override
        public boolean acceptsTraffic() {
            return true;
        }

        @Override
        public double admissionFactor() {
            return 1;
        }

        @Override
        public void handle(Request request, ResponseCallback callback) {
            throw new AssertionError("Registry tests must not dispatch requests");
        }
    }
}
