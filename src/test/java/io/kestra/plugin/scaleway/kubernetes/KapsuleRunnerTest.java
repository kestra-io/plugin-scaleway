package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.junit.annotations.LoadFlows;
import io.kestra.core.models.flows.State;
import io.kestra.core.runners.TestRunnerUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

@KestraTest(startRunner = true)
@WireMockTest
class KapsuleRunnerTest {
    private static final String REGION_PATH = "/k8s/v1/regions/fr-par";

    @Inject
    private TestRunnerUtils runnerUtils;

    @Test
    @LoadFlows("flows/scaleway-kapsule-lifecycle.yaml")
    void runsClusterAndPoolLifecycle(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo("%s/clusters".formatted(REGION_PATH))).willReturn(okJson("""
            {"id":"c1","name":"qa-cluster","status":"pool_required"}
            """)));
        stubFor(post(urlEqualTo("%s/clusters/c1/pools".formatted(REGION_PATH))).willReturn(okJson("""
            {"id":"p1","cluster_id":"c1","name":"workers","node_type":"DEV1-M","size":1}
            """)));
        stubFor(patch(urlEqualTo("%s/pools/p1".formatted(REGION_PATH))).willReturn(okJson("""
            {"id":"p1","cluster_id":"c1","size":1,"max_size":3,"status":"scaling"}
            """)));
        stubFor(delete(urlEqualTo("%s/pools/p1".formatted(REGION_PATH))).willReturn(okJson("""
            {"id":"p1","status":"deleting"}
            """)));
        stubFor(delete(urlPathEqualTo("%s/clusters/c1".formatted(REGION_PATH))).willReturn(okJson("""
            {"id":"c1","status":"deleting"}
            """)));

        var execution = runnerUtils.runOne(
            "main", "io.kestra.tests", "scaleway-kapsule-lifecycle", null,
            (flow, e) -> Map.of("endpoint", wm.getHttpBaseUrl())
        );

        assertThat(execution.getState().getCurrent(), is(State.Type.SUCCESS));
        verify(postRequestedFor(urlEqualTo("%s/clusters".formatted(REGION_PATH))));
        verify(postRequestedFor(urlEqualTo("%s/clusters/c1/pools".formatted(REGION_PATH))));
        verify(patchRequestedFor(urlEqualTo("%s/pools/p1".formatted(REGION_PATH))).withRequestBody(equalToJson("""
            {"max_size":3}
            """)));
        verify(deleteRequestedFor(urlEqualTo("%s/pools/p1".formatted(REGION_PATH))));
        verify(deleteRequestedFor(urlEqualTo("%s/clusters/c1?with_additional_resources=false".formatted(REGION_PATH))));
    }
}
