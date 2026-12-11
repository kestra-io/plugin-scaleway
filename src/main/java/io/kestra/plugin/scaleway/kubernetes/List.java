package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.models.tasks.common.FetchType;
import io.kestra.core.runners.RunContext;
import io.kestra.core.serializers.FileSerde;
import io.kestra.plugin.scaleway.ScalewayClient;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.io.FileOutputStream;
import java.net.URI;
import java.util.ArrayList;

// Named List to match Create/Get/Delete, so java.util.List is written fully qualified here.
@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "List Scaleway Kubernetes Kapsule clusters",
    description = "Lists every Kapsule cluster in the configured region, optionally filtered by project."
)
@Plugin(
    examples = {
        @Example(
            title = "List all Kapsule clusters and log how many exist",
            full = true,
            code = """
                id: scaleway_list_kapsule
                namespace: company.team

                tasks:
                  - id: list_clusters
                    type: io.kestra.plugin.scaleway.kubernetes.List
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                  - id: log_total
                    type: io.kestra.plugin.core.log.Log
                    message: "Found {{ outputs.list_clusters.size }} cluster(s)"
                """
        )
    }
)
public class List extends AbstractKapsule implements RunnableTask<List.Output> {
    private static final int PAGE_SIZE = 100;

    @Schema(title = "Project ID", description = "Only list clusters owned by this Scaleway project. Lists every cluster the secretKey can see when unset.")
    @PluginProperty(group = "main")
    private Property<String> projectId;

    @Schema(
        title = "How to fetch the results",
        description = "FETCH returns all clusters, FETCH_ONE returns the first cluster, STORE saves them to internal storage as an ion file, NONE returns only the count. Defaults to FETCH."
    )
    @Builder.Default
    @PluginProperty(group = "processing")
    private Property<FetchType> fetchType = Property.ofValue(FetchType.FETCH);

    @Override
    public Output run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rProjectId = runContext.render(projectId).as(String.class).orElse(null);
        var rFetchType = runContext.render(fetchType).as(FetchType.class).orElse(FetchType.FETCH);

        logger.info("Listing Kapsule clusters in region {}", rRegion);

        java.util.List<Cluster> clusters;
        try (var client = client(runContext, rRegion)) {
            clusters = fetchAll(client, rProjectId);
        }

        logger.info("Found {} Kapsule cluster(s)", clusters.size());

        var builder = Output.builder().size(clusters.size());
        switch (rFetchType) {
            case FETCH -> builder.clusters(clusters);
            case FETCH_ONE -> builder.cluster(clusters.isEmpty() ? null : clusters.getFirst());
            case STORE -> builder.uri(store(runContext, clusters));
            case NONE -> {
            }
        }
        return builder.build();
    }

    private static java.util.List<Cluster> fetchAll(ScalewayClient client, String rProjectId) throws Exception {
        var clusters = new ArrayList<Cluster>();
        var projectFilter = rProjectId == null ? "" : "&project_id=%s".formatted(ScalewayClient.identifier(rProjectId, "projectId"));

        for (var page = 1; ; page++) {
            var path = "/clusters?page=%d&page_size=%d%s".formatted(page, PAGE_SIZE, projectFilter);
            var result = client.request("GET", path, null, ClusterListResponse.class);
            clusters.addAll(result.clusters());

            var total = result.totalCount() == null ? clusters.size() : result.totalCount();
            if (result.clusters().isEmpty() || clusters.size() >= total) {
                return clusters;
            }
        }
    }

    private static URI store(RunContext runContext, java.util.List<Cluster> clusters) throws Exception {
        var tempFile = runContext.workingDir().createTempFile(".ion").toFile();

        try (var out = new FileOutputStream(tempFile)) {
            for (var cluster : clusters) {
                FileSerde.write(out, cluster);
            }
        }

        return runContext.storage().putFile(tempFile);
    }

    private record ClusterListResponse(java.util.List<Cluster> clusters, Integer totalCount) {
        ClusterListResponse {
            clusters = clusters == null ? java.util.List.of() : clusters;
        }
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {
        @Schema(title = "Clusters", description = "Populated when fetchType is FETCH.")
        private final java.util.List<Cluster> clusters;

        @Schema(title = "First cluster", description = "Populated when fetchType is FETCH_ONE.")
        private final Cluster cluster;

        @Schema(title = "Stored data URI", description = "Populated when fetchType is STORE, points to an ion file in Kestra internal storage.")
        private final URI uri;

        @Schema(title = "Number of clusters", description = "Total number of clusters returned by the API for this region and project.")
        private final Integer size;
    }
}
