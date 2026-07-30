package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.triggers.PollingTriggerInterface;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.TestsUtils;
import io.kestra.plugin.scaleway.ScalewayHttp;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

@KestraTest
@Execution(ExecutionMode.SAME_THREAD)
class TriggerTest {

    @Inject
    private RunContextFactory runContextFactory;

    private MockScalewayServer mock;

    /*
     * The trigger's watermark key is derived from flowId/triggerId/clusterId and persisted in the
     * namespace KV store, which is backed by local file storage (see test application.yml) living
     * outside build/, so it survives `gradle clean` and separate test JVMs. flowId is deterministic
     * across runs (TestsUtils.mockTrigger derives it from the test method name), and KVStore#delete()/
     * listAll() cannot be used to pre-clean it: both route through the metadata repository, which is
     * memory-backed and therefore empty on a fresh JVM, so they silently no-op on a key they don't know
     * about even though the physical file is still on disk. A random clusterId per test guarantees the
     * watermark key can never collide with anything a previous run left behind, without needing to
     * reach into storage internals or touch the trigger's production dedup behavior.
     */
    private String clusterId;

    @BeforeEach
    void setUp() throws Exception {
        mock = new MockScalewayServer();
        ScalewayHttp.apiBaseUrl = mock.baseUrl();
        clusterId = UUID.randomUUID().toString();
    }

    @AfterEach
    void tearDown() {
        mock.close();
        ScalewayHttp.apiBaseUrl = "https://api.scaleway.com";
    }

    private Trigger buildTrigger() {
        return buildTrigger(List.of("ready"));
    }

    private Trigger buildTrigger(List<String> targetStatuses) {
        return Trigger.builder()
            .id("kapsule-status")
            .type(Trigger.class.getName())
            .secretKey(Property.ofValue("test-secret-key"))
            .region(Property.ofValue("fr-par"))
            .clusterId(Property.ofValue(clusterId))
            .targetStatuses(Property.ofValue(targetStatuses))
            .interval(Duration.ofSeconds(30))
            .build();
    }

    @Test
    void firesWhenClusterReachesTargetStatus() throws Exception {
        mock.respondWith(200, "{\"id\":\"" + clusterId + "\",\"name\":\"prod\",\"status\":\"ready\"}");

        var trigger = buildTrigger();
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);

        var execution = ((PollingTriggerInterface) trigger).evaluate(context.getKey(), context.getValue());

        assertThat(execution.isPresent(), is(true));
        assertThat(execution.get().getTrigger().getVariables().get("status"), is("ready"));
        assertThat(mock.requests(), org.hamcrest.Matchers.hasSize(1));
        assertThat(mock.requests().getFirst().path(), is("/k8s/v1/regions/fr-par/clusters/" + clusterId));
    }

    @Test
    void doesNotRefireWhileStatusStaysTheSame() throws Exception {
        mock.respondWith(200, "{\"id\":\"" + clusterId + "\",\"name\":\"prod\",\"status\":\"ready\"}");

        var trigger = buildTrigger();
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);
        var polling = (PollingTriggerInterface) trigger;

        var first = polling.evaluate(context.getKey(), context.getValue());
        assertThat(first.isPresent(), is(true));

        var second = polling.evaluate(context.getKey(), context.getValue());
        assertThat(second.isPresent(), is(false));
    }

    @Test
    void doesNotFireWhenStatusDoesNotMatchTarget() throws Exception {
        mock.respondWith(200, "{\"id\":\"" + clusterId + "\",\"name\":\"prod\",\"status\":\"creating\"}");

        var trigger = buildTrigger();
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);

        var execution = ((PollingTriggerInterface) trigger).evaluate(context.getKey(), context.getValue());

        assertThat(execution.isPresent(), is(false));
    }

    @Test
    void firesAgainOnANewTransitionToADifferentTargetStatus() throws Exception {
        var trigger = buildTrigger(List.of("ready", "error"));
        var context = TestsUtils.mockTrigger(runContextFactory, trigger);
        var polling = (PollingTriggerInterface) trigger;

        mock.respondWith(200, "{\"id\":\"" + clusterId + "\",\"status\":\"ready\"}");
        var first = polling.evaluate(context.getKey(), context.getValue());
        assertThat(first.isPresent(), is(true));

        mock.respondWith(200, "{\"id\":\"" + clusterId + "\",\"status\":\"error\"}");
        var second = polling.evaluate(context.getKey(), context.getValue());
        assertThat(second.isPresent(), is(true));
        assertThat(second.get().getTrigger().getVariables().get("status"), is("error"));
    }
}
