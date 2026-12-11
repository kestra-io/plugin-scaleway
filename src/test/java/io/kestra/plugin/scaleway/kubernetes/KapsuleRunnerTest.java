package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.junit.annotations.LoadFlows;
import io.kestra.core.models.flows.State;
import io.kestra.core.runners.TestRunnerUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;

@KestraTest(startRunner = true)
class KapsuleRunnerTest {

    @Inject
    private TestRunnerUtils runnerUtils;

    private MockScalewayServer mock;

    @BeforeEach
    void setUp() {
        mock = new MockScalewayServer();
        mock.respondTo("POST", "/k8s/v1/regions/fr-par/clusters", """
            {"id":"c1","name":"qa-cluster","status":"pool_required"}
            """);
        mock.respondTo("POST", "/k8s/v1/regions/fr-par/clusters/c1/pools", """
            {"id":"p1","cluster_id":"c1","name":"workers","node_type":"DEV1-M","size":1}
            """);
        mock.respondTo("PATCH", "/k8s/v1/regions/fr-par/pools/p1", """
            {"id":"p1","cluster_id":"c1","size":1,"max_size":3,"status":"scaling"}
            """);
        mock.respondTo("DELETE", "/k8s/v1/regions/fr-par/pools/p1", """
            {"id":"p1","status":"deleting"}
            """);
        mock.respondTo("DELETE", "/k8s/v1/regions/fr-par/clusters/c1", """
            {"id":"c1","status":"deleting"}
            """);
    }

    @AfterEach
    void tearDown() {
        mock.close();
    }

    @Test
    @LoadFlows("flows/scaleway-kapsule-lifecycle.yaml")
    void runsClusterAndPoolLifecycle() throws Exception {
        var execution = runnerUtils.runOne(
            "main", "io.kestra.tests", "scaleway-kapsule-lifecycle", null,
            (flow, e) -> Map.of("endpoint", mock.baseUrl())
        );

        assertThat(execution.getState().getCurrent(), is(State.Type.SUCCESS));
        assertThat(
            mock.requests().stream().map(r -> "%s %s".formatted(r.method(), r.path())).toList(),
            contains(
                "POST /k8s/v1/regions/fr-par/clusters",
                "POST /k8s/v1/regions/fr-par/clusters/c1/pools",
                "PATCH /k8s/v1/regions/fr-par/pools/p1",
                "DELETE /k8s/v1/regions/fr-par/pools/p1",
                "DELETE /k8s/v1/regions/fr-par/clusters/c1?with_additional_resources=false"
            )
        );
    }
}
