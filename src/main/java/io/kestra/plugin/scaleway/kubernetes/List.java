package io.kestra.plugin.scaleway.kubernetes;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.models.tasks.common.FetchType;
import io.kestra.core.runners.RunContext;
import io.kestra.core.serializers.FileSerde;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.io.FileOutputStream;
import java.net.URI;

// Class is named `List` per the issue's naming convention (Create/Get/List/Delete), so java.util.List
// cannot be imported here without a name clash and is referenced fully qualified throughout this file.
@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "List Scaleway Kubernetes Kapsule clusters",
    description = "Lists Kapsule clusters in the configured region and project."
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
        var rFetchType = runContext.render(fetchType).as(FetchType.class).orElse(FetchType.FETCH);

        logger.info("Listing Kapsule clusters in region {}", rRegion);

        var url = "%s/clusters".formatted(regionalUrl(runContext, rRegion));
        var response = call(runContext, "GET", url);
        var page = response == null || response.isBlank() ? new ClusterListResponse() : MAPPER.readValue(response, ClusterListResponse.class);
        var clusters = page.getClusters();

        logger.info("Found {} Kapsule cluster(s)", clusters.size());

        var builder = Output.builder().size(clusters.size());

        switch (rFetchType) {
            case FETCH -> builder.clusters(clusters);
            case FETCH_ONE -> builder.cluster(clusters.isEmpty() ? null : clusters.getFirst());
            case STORE -> builder.uri(store(runContext, clusters));
            case NONE -> {
                // only the size is returned
            }
        }

        return builder.build();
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

    @JsonIgnoreProperties(ignoreUnknown = true)
    @lombok.Data
    static class ClusterListResponse {
        private java.util.List<Cluster> clusters = java.util.List.of();

        @JsonProperty("total_count")
        private Integer totalCount;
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
