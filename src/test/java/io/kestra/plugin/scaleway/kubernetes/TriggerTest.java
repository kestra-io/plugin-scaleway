package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.triggers.PollingTriggerInterface;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.TestsUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

@KestraTest
@WireMockTest
class TriggerTest {
    @Inject
    private RunContextFactory runContextFactory;

    // Random per test: the KV watermark persists on disk across runs and cannot be pre-cleaned.
    private final String clusterId = UUID.randomUUID().toString();

    @Test
    void firesWhenClusterReachesTargetStatus(WireMockRuntimeInfo wm) throws Exception {
        respondWithStatus("ready");
        var trigger = buildTrigger(wm, List.of("ready"));
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);

        var execution = ((PollingTriggerInterface) trigger).evaluate(context.getKey(), context.getValue());

        assertThat(execution.isPresent(), is(true));
        assertThat(execution.get().getTrigger().getVariables().get("status"), is("ready"));
        verify(1, getRequestedFor(urlEqualTo(clusterUrl())));
    }

    @Test
    void doesNotRefireWhileStatusStaysTheSame(WireMockRuntimeInfo wm) throws Exception {
        respondWithStatus("ready");
        var trigger = buildTrigger(wm, List.of("ready"));
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);
        var polling = (PollingTriggerInterface) trigger;

        assertThat(polling.evaluate(context.getKey(), context.getValue()).isPresent(), is(true));
        assertThat(polling.evaluate(context.getKey(), context.getValue()).isPresent(), is(false));
    }

    @Test
    void doesNotFireWhenStatusDoesNotMatchTarget(WireMockRuntimeInfo wm) throws Exception {
        respondWithStatus("creating");
        var trigger = buildTrigger(wm, List.of("ready"));
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);

        var execution = ((PollingTriggerInterface) trigger).evaluate(context.getKey(), context.getValue());

        assertThat(execution.isPresent(), is(false));
    }

    @Test
    void firesAgainOnANewTransitionToADifferentTargetStatus(WireMockRuntimeInfo wm) throws Exception {
        var trigger = buildTrigger(wm, List.of("ready", "error"));
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);
        var polling = (PollingTriggerInterface) trigger;

        respondWithStatus("ready");
        assertThat(polling.evaluate(context.getKey(), context.getValue()).isPresent(), is(true));

        respondWithStatus("error");
        var second = polling.evaluate(context.getKey(), context.getValue());
        assertThat(second.isPresent(), is(true));
        assertThat(second.get().getTrigger().getVariables().get("status"), is("error"));
    }

    private String clusterUrl() {
        return "/k8s/v1/regions/fr-par/clusters/%s".formatted(clusterId);
    }

    private void respondWithStatus(String status) {
        stubFor(get(urlEqualTo(clusterUrl())).willReturn(okJson("""
            {"id":"%s","name":"prod","status":"%s"}
            """.formatted(clusterId, status))));
    }

    private Trigger buildTrigger(WireMockRuntimeInfo wm, List<String> targetStatuses) {
        return Trigger.builder()
            .id("kapsule-status")
            .type(Trigger.class.getName())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .region(Property.ofValue("fr-par"))
            .clusterId(Property.ofValue(clusterId))
            .targetStatuses(Property.ofValue(targetStatuses))
            .interval(Duration.ofSeconds(30))
            .build();
    }
}
