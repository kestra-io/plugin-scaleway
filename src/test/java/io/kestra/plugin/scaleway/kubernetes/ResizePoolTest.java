package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import io.kestra.core.utils.TestsUtils;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class ResizePoolTest {
    private static final String POOL_URL = "/k8s/v1/regions/fr-par/pools/p1";

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void resizesPoolToFixedSize(WireMockRuntimeInfo wm) throws Exception {
        stubFor(patch(urlEqualTo(POOL_URL)).willReturn(okJson("""
            {"id":"p1","size":5,"status":"scaling"}
            """)));

        var pool = builder(wm).size(Property.ofValue(5)).build().run(runContextFactory.of(Map.of()));

        assertThat(pool.getSize(), is(5));
        verify(patchRequestedFor(urlEqualTo(POOL_URL)).withRequestBody(equalToJson("""
            {"size":5}
            """)));
    }

    @Test
    void updatesAutoscalerBoundsOnly(WireMockRuntimeInfo wm) throws Exception {
        stubFor(patch(urlEqualTo(POOL_URL)).willReturn(okJson("""
            {"id":"p1","min_size":2,"max_size":10}
            """)));

        var pool = builder(wm)
            .minSize(Property.ofValue(2))
            .maxSize(Property.ofValue(10))
            .build()
            .run(runContextFactory.of(Map.of()));

        assertThat(pool.toMap(), allOf(hasEntry("minSize", 2), hasEntry("maxSize", 10), not(hasKey("max_size"))));
        verify(patchRequestedFor(urlEqualTo(POOL_URL)).withRequestBody(equalToJson("""
            {"min_size":2,"max_size":10}
            """)));
    }

    @Test
    void throwsWhenNoResizeFieldIsProvided(WireMockRuntimeInfo wm) {
        var task = builder(wm).build();

        var ex = assertThrows(IllegalArgumentException.class, () -> task.run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("size"));
        verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void rejectsNegativeSize(WireMockRuntimeInfo wm) {
        var task = builder(wm).type(ResizePool.class.getName()).size(Property.ofValue(-1)).build();
        var runContext = TestsUtils.mockRunContext(runContextFactory, task, Map.of());

        var ex = assertThrows(ConstraintViolationException.class, () -> task.run(runContext));

        assertThat(ex.getMessage(), containsString("size"));
        assertThat(ex.getMessage(), containsString("greater than or equal to 0"));
        verify(0, anyRequestedFor(anyUrl()));
    }

    private static ResizePool.ResizePoolBuilder<?, ?> builder(WireMockRuntimeInfo wm) {
        return ResizePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .poolId(Property.ofValue("p1"));
    }
}
