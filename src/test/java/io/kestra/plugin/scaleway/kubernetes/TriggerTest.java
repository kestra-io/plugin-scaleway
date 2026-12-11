package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.executions.Execution;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.triggers.PollingTriggerInterface;
import io.kestra.core.models.triggers.TriggerContext;
import io.kestra.core.models.conditions.ConditionContext;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import io.kestra.core.utils.TestsUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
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
    void firesWhenClusterChangesIntoTargetStatus(WireMockRuntimeInfo wm) throws Exception {
        var poller = poller(wm, List.of(ClusterStatus.READY));

        respondWithStatus("creating");
        assertThat(poller.poll().isPresent(), is(false));

        respondWithStatus("ready");
        var execution = poller.poll();

        assertThat(execution.isPresent(), is(true));
        assertThat(clusterVariable(execution.get()).get("status"), is("ready"));
        assertThat(clusterVariable(execution.get()).get("id"), is(clusterId));
    }

    @Test
    void doesNotFireOnFirstPollWhenClusterIsAlreadyInTargetStatus(WireMockRuntimeInfo wm) throws Exception {
        var poller = poller(wm, List.of(ClusterStatus.READY));

        respondWithStatus("ready");

        assertThat(poller.poll().isPresent(), is(false));
        assertThat(poller.poll().isPresent(), is(false));
    }

    @Test
    void doesNotFireWhenStatusChangesOutsideTargets(WireMockRuntimeInfo wm) throws Exception {
        var poller = poller(wm, List.of(ClusterStatus.READY));

        respondWithStatus("creating");
        poller.poll();
        respondWithStatus("pool_required");

        assertThat(poller.poll().isPresent(), is(false));
    }

    @Test
    void firesDeletedWhenClusterIsGone(WireMockRuntimeInfo wm) throws Exception {
        var poller = poller(wm, List.of(ClusterStatus.DELETED));

        respondWithStatus("deleting");
        poller.poll();
        stubFor(get(urlEqualTo(clusterUrl())).willReturn(jsonResponse("""
            {"type":"not_found","message":"cluster not found"}
            """, 404)));
        var execution = poller.poll();

        assertThat(execution.isPresent(), is(true));
        assertThat(clusterVariable(execution.get()).get("status"), is("deleted"));
    }

    private String clusterUrl() {
        return "/k8s/v1/regions/fr-par/clusters/%s".formatted(clusterId);
    }

    private void respondWithStatus(String status) {
        stubFor(get(urlEqualTo(clusterUrl())).willReturn(okJson("""
            {"id":"%s","name":"prod","status":"%s"}
            """.formatted(clusterId, status))));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> clusterVariable(Execution execution) {
        return (Map<String, Object>) execution.getTrigger().getVariables().get("cluster");
    }

    private Poller poller(WireMockRuntimeInfo wm, List<ClusterStatus> targetStatuses) {
        var trigger = Trigger.builder()
            .id(IdUtils.create())
            .type(Trigger.class.getName())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .clusterId(Property.ofValue(clusterId))
            .targetStatuses(Property.ofValue(targetStatuses))
            .interval(Duration.ofSeconds(30))
            .build();
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);
        return new Poller(trigger, context.getKey(), context.getValue());
    }

    private record Poller(PollingTriggerInterface trigger, ConditionContext conditionContext, TriggerContext triggerContext) {
        Optional<Execution> poll() throws Exception {
            return trigger.evaluate(conditionContext, triggerContext);
        }
    }
}
