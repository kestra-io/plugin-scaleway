package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.common.FetchType;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.serializers.FileSerde;
import io.kestra.core.utils.IdUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@KestraTest
@WireMockTest
class ListTest {
    private static final String CLUSTERS_PATH = "/k8s/v1/regions/fr-par/clusters";
    private static final String TWO_CLUSTERS = """
        {"clusters":[{"id":"c1","name":"prod","status":"ready"},{"id":"c2","name":"staging","status":"creating"}],"total_count":2}
        """;

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void fetchReturnsAllClusters(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).willReturn(okJson(TWO_CLUSTERS)));

        var output = builder(wm).build().run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(2));
        assertThat(output.getClusters(), hasSize(2));
        assertThat(output.getCluster(), is(nullValue()));
        assertThat(output.getUri(), is(nullValue()));
        verify(getRequestedFor(urlEqualTo("/k8s/v1/regions/fr-par/clusters?page=1&page_size=100")));
    }

    @Test
    void fetchOneReturnsFirstCluster(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).willReturn(okJson(TWO_CLUSTERS)));

        var output = builder(wm).fetchType(Property.ofValue(FetchType.FETCH_ONE)).build().run(runContextFactory.of(Map.of()));

        assertThat(output.getCluster().getId(), is("c1"));
        assertThat(output.getClusters(), is(nullValue()));
        assertThat(output.getSize(), is(2));
    }

    @Test
    void storeWritesClustersToInternalStorage(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).willReturn(okJson(TWO_CLUSTERS)));

        var runContext = runContextFactory.of(Map.of());
        var output = builder(wm).fetchType(Property.ofValue(FetchType.STORE)).build().run(runContext);

        try (var stream = runContext.storage().getFile(output.getUri())) {
            var stored = FileSerde.readAll(stream, Cluster.class).collectList().block();
            assertThat(stored, hasSize(2));
            assertThat(stored.getFirst().getId(), is("c1"));
        }
    }

    @Test
    void noneReturnsOnlyTheCount(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).willReturn(okJson(TWO_CLUSTERS)));

        var output = builder(wm).fetchType(Property.ofValue(FetchType.NONE)).build().run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(2));
        assertThat(output.getClusters(), is(nullValue()));
        assertThat(output.getCluster(), is(nullValue()));
        assertThat(output.getUri(), is(nullValue()));
    }

    @Test
    void handlesEmptyResponseBody(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).willReturn(ok()));

        var output = builder(wm).build().run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(0));
        assertThat(output.getClusters(), is(empty()));
    }

    @Test
    void readsEveryPageAndFiltersByProject(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).withQueryParam("page", equalTo("1")).willReturn(okJson("""
            {"clusters":[{"id":"c1"}],"total_count":2}
            """)));
        stubFor(get(urlPathEqualTo(CLUSTERS_PATH)).withQueryParam("page", equalTo("2")).willReturn(okJson("""
            {"clusters":[{"id":"c2"}],"total_count":2}
            """)));

        var output = builder(wm).projectId(Property.ofValue("p1")).build().run(runContextFactory.of(Map.of()));

        assertThat(output.getSize(), is(2));
        assertThat(output.getClusters().stream().map(Cluster::getId).toList(), contains("c1", "c2"));
        verify(getRequestedFor(urlEqualTo("/k8s/v1/regions/fr-par/clusters?page=1&page_size=100&project_id=p1")));
        verify(getRequestedFor(urlEqualTo("/k8s/v1/regions/fr-par/clusters?page=2&page_size=100&project_id=p1")));
    }

    private static List.ListBuilder<?, ?> builder(WireMockRuntimeInfo wm) {
        return List.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()));
    }
}
