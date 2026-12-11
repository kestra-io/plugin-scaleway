package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.request;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

final class MockScalewayServer implements AutoCloseable {

    record Recorded(String method, String path, String authHeader, String contentType, String body) {
    }

    private final WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());

    MockScalewayServer() {
        server.start();
    }

    void respondWith(int status, String body) {
        server.stubFor(any(anyUrl()).willReturn(json(status, body)));
    }

    void respondTo(String method, String path, String body) {
        server.stubFor(request(method, urlPathEqualTo(path)).willReturn(json(200, body)));
    }

    void respondToPage(String path, int page, String body) {
        server.stubFor(request("GET", urlPathEqualTo(path))
            .withQueryParam("page", equalTo(String.valueOf(page)))
            .willReturn(json(200, body)));
    }

    String baseUrl() {
        return server.baseUrl();
    }

    java.util.List<Recorded> requests() {
        return server.getAllServeEvents().reversed().stream()
            .map(event -> event.getRequest())
            .map(r -> new Recorded(r.getMethod().getName(), r.getUrl(), r.getHeader("X-Auth-Token"), r.getHeader("Content-Type"), r.getBodyAsString()))
            .toList();
    }

    private static ResponseDefinitionBuilder json(int status, String body) {
        return aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body);
    }

    @Override
    public void close() {
        server.stop();
    }
}
