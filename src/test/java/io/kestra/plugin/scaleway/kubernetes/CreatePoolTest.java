package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import io.kestra.plugin.scaleway.ScalewayApiException;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class CreatePoolTest {
    private static final String POOLS_URL = "/k8s/v1/regions/fr-par/clusters/c1/pools";

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void createsAutoscalingPool(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo(POOLS_URL)).willReturn(okJson("""
            {"id":"p1","cluster_id":"c1","name":"workers","node_type":"DEV1-M","size":3,"min_size":2,"max_size":6,"autoscaling":true,"autohealing":true,"status":"creating"}
            """)));

        var task = builder(wm)
            .autoscaling(Property.ofValue(true))
            .minSize(Property.ofValue(2))
            .maxSize(Property.ofValue(6))
            .build();

        var pool = task.run(runContextFactory.of(Map.of()));

        assertThat(pool.getId(), is("p1"));
        assertThat(pool.getAutoscaling(), is(true));
        assertThat(pool.getMinSize(), is(2));
        assertThat(pool.getMaxSize(), is(6));
        verify(postRequestedFor(urlEqualTo(POOLS_URL)).withRequestBody(equalToJson("""
            {"name":"workers","node_type":"DEV1-M","size":3,"autoscaling":true,"autohealing":true,"min_size":2,"max_size":6}
            """)));
    }

    @Test
    void defaultsAutoscalingFalseAndAutohealingTrueWhenOmitted(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo(POOLS_URL)).willReturn(okJson("""
            {"id":"p1","name":"workers"}
            """)));

        builder(wm).build().run(runContextFactory.of(Map.of()));

        verify(postRequestedFor(urlEqualTo(POOLS_URL)).withRequestBody(equalToJson("""
            {"name":"workers","node_type":"DEV1-M","size":3,"autoscaling":false,"autohealing":true}
            """)));
    }

    @Test
    void throwsOnApiError(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(POOLS_URL)).willReturn(jsonResponse("""
            {"type":"invalid_arguments","message":"unknown node type"}
            """, 400)));

        var task = builder(wm).nodeType(Property.ofValue("NOT-A-TYPE")).build();

        var ex = assertThrows(ScalewayApiException.class, () -> task.run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("unknown node type"));
    }

    private static CreatePool.CreatePoolBuilder<?, ?> builder(WireMockRuntimeInfo wm) {
        return CreatePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .clusterId(Property.ofValue("c1"))
            .name(Property.ofValue("workers"))
            .nodeType(Property.ofValue("DEV1-M"))
            .size(Property.ofValue(3));
    }
}
