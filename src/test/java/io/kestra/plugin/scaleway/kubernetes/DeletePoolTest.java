package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import io.kestra.plugin.scaleway.ScalewayApiException;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class DeletePoolTest {
    private static final String POOL_URL = "/k8s/v1/regions/fr-par/pools/p1";

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void deletesPool(WireMockRuntimeInfo wm) throws Exception {
        stubFor(delete(urlEqualTo(POOL_URL)).willReturn(okJson("""
            {"id":"p1","status":"deleting"}
            """)));

        var output = task(wm).run(runContextFactory.of(Map.of()));

        assertThat(output, is(nullValue()));
        verify(deleteRequestedFor(urlEqualTo(POOL_URL)));
    }

    @Test
    void throwsOnApiError(WireMockRuntimeInfo wm) {
        stubFor(delete(urlEqualTo(POOL_URL)).willReturn(jsonResponse("""
            {"type":"not_found","message":"pool not found"}
            """, 404)));

        var ex = assertThrows(ScalewayApiException.class, () -> task(wm).run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("pool not found"));
    }

    private static DeletePool task(WireMockRuntimeInfo wm) {
        return DeletePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .poolId(Property.ofValue("p1"))
            .build();
    }
}
