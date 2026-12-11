package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.common.FetchType;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import io.kestra.core.serializers.FileSerde;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@KestraTest
@Execution(ExecutionMode.SAME_THREAD)
class ListTest {

    @Inject
    private RunContextFactory runContextFactory;

    private MockScalewayServer mock;

    private static final String RESPONSE = """
        {"clusters":[{"id":"c1","name":"prod","status":"ready"},{"id":"c2","name":"staging","status":"creating"}],"total_count":2}
        """;

    @BeforeEach
    void setUp() throws Exception {
        mock = new MockScalewayServer();
    }

    @AfterEach
    void tearDown() {
        mock.close();
    }

    @Test
    void fetchReturnsAllClusters() throws Exception {
        mock.respondWith(200, RESPONSE);

        var task = List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("fr-par"))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(2));
        assertThat(output.getClusters(), hasSize(2));
        assertThat(output.getClusters().getFirst().getId(), is("c1"));
        assertThat(output.getCluster(), is(nullValue()));
        assertThat(output.getUri(), is(nullValue()));

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("GET"));
        assertThat(request.path(), is("/k8s/v1/regions/fr-par/clusters?page=1&page_size=100"));
    }

    @Test
    void fetchOneReturnsFirstCluster() throws Exception {
        mock.respondWith(200, RESPONSE);

        var task = List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .fetchType(Property.ofValue(FetchType.FETCH_ONE))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output.getCluster().getId(), is("c1"));
        assertThat(output.getClusters(), is(nullValue()));
        assertThat(output.getSize(), is(2));
    }

    @Test
    void storeWritesClustersToInternalStorage() throws Exception {
        mock.respondWith(200, RESPONSE);

        var task = List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .fetchType(Property.ofValue(FetchType.STORE))
            .build();

        var runContext = runContextFactory.of(Map.of());
        var output = task.run(runContext);

        assertThat(output.getUri(), is(notNullValue()));

        try (var stream = runContext.storage().getFile(output.getUri())) {
            var stored = FileSerde.readAll(stream, Cluster.class).collectList().block();
            assertThat(stored, hasSize(2));
            assertThat(stored.getFirst().getId(), is("c1"));
        }
    }

    @Test
    void noneReturnsOnlyTheCount() throws Exception {
        mock.respondWith(200, RESPONSE);

        var task = List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .fetchType(Property.ofValue(FetchType.NONE))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(2));
        assertThat(output.getClusters(), is(nullValue()));
        assertThat(output.getCluster(), is(nullValue()));
        assertThat(output.getUri(), is(nullValue()));
    }

    @Test
    void handlesEmptyResponseBody() throws Exception {
        mock.respondWith(200, "");

        var task = List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(0));
        assertThat(output.getClusters(), is(empty()));
    }

    @Test
    void readsEveryPageAndFiltersByProject() throws Exception {
        mock.respondToPage("/k8s/v1/regions/fr-par/clusters", 1, """
            {"clusters":[{"id":"c1"}],"total_count":2}
            """);
        mock.respondToPage("/k8s/v1/regions/fr-par/clusters", 2, """
            {"clusters":[{"id":"c2"}],"total_count":2}
            """);

        var task = List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .projectId(Property.ofValue("p1"))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(2));
        assertThat(output.getClusters().stream().map(Cluster::getId).toList(), contains("c1", "c2"));
        assertThat(mock.requests().stream().map(MockScalewayServer.Recorded::path).toList(), contains(
            "/k8s/v1/regions/fr-par/clusters?page=1&page_size=100&project_id=p1",
            "/k8s/v1/regions/fr-par/clusters?page=2&page_size=100&project_id=p1"
        ));
    }
}
