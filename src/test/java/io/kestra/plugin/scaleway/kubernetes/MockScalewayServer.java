package io.kestra.plugin.scaleway.kubernetes;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * Minimal JDK-only HTTP mock server for Scaleway API unit tests, so the test suite stays fully offline
 * without pulling in a new mocking dependency (com.sun.net.httpserver is already on the JDK classpath).
 */
final class MockScalewayServer implements AutoCloseable {

    record Recorded(String method, String path, String authHeader, String contentType, String body) {
    }

    private final HttpServer server;
    final CopyOnWriteArrayList<Recorded> requests = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private volatile String response = "{}";

    MockScalewayServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
    }

    void respondWith(int status, String body) {
        this.status = status;
        this.response = body;
    }

    String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    List<Recorded> requests() {
        return requests;
    }

    private void handle(HttpExchange exchange) throws IOException {
        var bodyBytes = exchange.getRequestBody().readAllBytes();

        requests.add(new Recorded(
            exchange.getRequestMethod(),
            exchange.getRequestURI().toString(),
            exchange.getRequestHeaders().getFirst("X-Auth-Token"),
            exchange.getRequestHeaders().getFirst("Content-Type"),
            new String(bodyBytes, StandardCharsets.UTF_8)
        ));

        var responseBytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, responseBytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
