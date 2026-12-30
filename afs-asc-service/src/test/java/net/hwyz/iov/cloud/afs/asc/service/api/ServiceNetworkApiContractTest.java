package net.hwyz.iov.cloud.afs.asc.service.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.AuthorizationStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.fallback.AscServiceNetworkServiceFallbackFactory;
import net.hwyz.iov.cloud.afs.asc.api.service.AscServiceNetworkService;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkAppVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkMptVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * AFS-ASC-DSN-CR-001 §6.2/§8.2/§8.3：API 枚举/VO/错误码/Feign 契约与 fallback 单元测试。
 */
class ServiceNetworkApiContractTest {

    private Set<String> fieldNames(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields())
                .filter(f -> !java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                .map(Field::getName).collect(Collectors.toSet());
    }

    @Test
    @DisplayName("枚举取值完全符合 DSN（授权/有效授权/展示/接单/展示标签）")
    void enumsContract() {
        assertThat(Arrays.stream(AuthorizationStatus.values()).map(Enum::name))
                .containsExactly("UNAUTHORIZED", "AUTHORIZED", "REVOKED");
        assertThat(Arrays.stream(EffectiveAuthStatus.values()).map(Enum::name))
                .containsExactly("VALID", "EXPIRED", "REVOKED", "UNAUTHORIZED", "UNKNOWN");
        assertThat(Arrays.stream(DisplayStatus.values()).map(Enum::name))
                .containsExactly("SHOW", "HIDDEN");
        assertThat(Arrays.stream(AcceptStatus.values()).map(Enum::name))
                .containsExactly("ACCEPTING", "PAUSED", "UNAVAILABLE");
        assertThat(Arrays.stream(DisplayLabel.values()).map(Enum::name))
                .containsExactly("OPEN", "RESTING", "PAUSED", "UNKNOWN");
        // 未知/非法枚举安全解析为 null（不抛出、不推断）
        assertThat(AuthorizationStatus.from("bad")).isNull();
        assertThat(DisplayStatus.from("bad")).isNull();
        assertThat(AcceptStatus.from("bad")).isNull();
        assertThat(AuthorizationStatus.from(" AUTHORIZED ")).isEqualTo(AuthorizationStatus.AUTHORIZED);
    }

    @Test
    @DisplayName("错误码分配：基码 501000，既有 501001~501010 + 附近查询参数非法 501011")
    void errorCodeAllocation() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry("SERVICE_NETWORK_BASE", "501000"),
                Map.entry("SERVICE_NETWORK_NOT_FOUND", "501001"),
                Map.entry("SERVICE_NETWORK_DUPLICATE", "501002"),
                Map.entry("DEALERSHIP_BASE_NOT_FOUND", "501003"),
                Map.entry("DEALERSHIP_BASE_INELIGIBLE", "501004"),
                Map.entry("DEALERSHIP_BASE_UNAVAILABLE", "501005"),
                Map.entry("AUTHORIZATION_PERIOD_INVALID", "501006"),
                Map.entry("PAUSE_REASON_REQUIRED", "501007"),
                Map.entry("ACCEPT_STATUS_TRANSITION_INVALID", "501008"),
                Map.entry("ROW_VERSION_CONFLICT", "501009"),
                Map.entry("CAPABILITY_CODE_INVALID", "501010"),
                Map.entry("SERVICE_NETWORK_INVALID_QUERY_PARAM", "501011"));
        assertThat(AscErrorCode.values()).hasSize(expected.size());
        for (AscErrorCode code : AscErrorCode.values()) {
            assertThat(code.getCode()).isEqualTo(expected.get(code.name()));
            assertThat(code.getMessage()).isNotBlank();
        }
    }

    @Test
    @DisplayName("VO 字段契约：MPT/App/StatusEx/Capability 字段与 DSN §6.1/§6.2 一致")
    void voFieldContracts() {
        assertThat(fieldNames(ServiceNetworkMptVo.class)).containsExactlyInAnyOrder(
                "dealershipCode", "authorizationStatus", "authorizationStartDate", "authorizationEndDate",
                "authorizationEffectiveStatus", "displayStatus", "capabilityCodes", "acceptStatus",
                "pauseReason", "pauseStartTime", "rowVersion", "baseInfo", "baseUnavailable",
                "effectiveVisible", "canAcceptOrder", "canInitiateBooking", "displayLabel", "unknownReason");

        assertThat(fieldNames(ServiceNetworkStatusExService.class)).containsExactlyInAnyOrder(
                "dealershipCode", "effectiveVisible", "baseEligible", "authEffective", "displayStatus",
                "acceptStatus", "displayLabel", "canAcceptOrder", "canInitiateBooking", "capabilityCodes",
                "unknown", "evaluatedAt");

        assertThat(fieldNames(ServiceNetworkCapabilityVo.class))
                .containsExactlyInAnyOrder("code", "label", "sort");

        assertThat(fieldNames(ServiceNetworkAppVo.class))
                .contains("dealershipCode", "name", "address", "lon", "lat", "provinceCode", "cityCode",
                        "countyCode", "businessHours", "serviceType", "capabilityCodes", "displayLabel",
                        "acceptStatus", "canAcceptOrder", "canInitiateBooking", "effectiveVisible",
                        "distanceMeters")
                .doesNotContain("pauseReason", "pauseStartTime", "rowValid");
        try {
            assertThat(ServiceNetworkAppVo.class.getDeclaredField("distanceMeters").getType())
                    .isEqualTo(Long.class);
        } catch (NoSuchFieldException e) {
            throw new AssertionError("ServiceNetworkAppVo.distanceMeters 字段缺失", e);
        }
    }

    @Test
    @DisplayName("ServiceNetworkAppVo distanceMeters：无定位 null 字段存在不隐藏；带定位为整数米 Long")
    void appVoDistanceMetersJsonContract() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        ServiceNetworkAppVo noLocation = ServiceNetworkAppVo.builder()
                .dealershipCode("SHAS01")
                .displayLabel(DisplayLabel.OPEN)
                .effectiveVisible(true)
                .build();
        String noLocationJson = objectMapper.writeValueAsString(noLocation);
        assertThat(noLocationJson).contains("\"distanceMeters\":null");

        ServiceNetworkAppVo nearby = ServiceNetworkAppVo.builder()
                .dealershipCode("SHAS01")
                .distanceMeters(953L)
                .build();
        assertThat(objectMapper.writeValueAsString(nearby)).contains("\"distanceMeters\":953");
    }

    @Test
    @DisplayName("Feign 契约：@FeignClient afs-asc path=/service/service-network；GET /{code}/status 与 POST /status/batch")
    void feignContract() throws Exception {
        FeignClient feignClient = AscServiceNetworkService.class.getAnnotation(FeignClient.class);
        assertThat(feignClient).isNotNull();
        assertThat(feignClient.contextId()).isEqualTo("ascServiceNetworkService");
        assertThat(feignClient.value()).isEqualTo("afs-asc");
        assertThat(feignClient.path()).isEqualTo("/service/service-network");
        assertThat(feignClient.fallbackFactory()).isEqualTo(AscServiceNetworkServiceFallbackFactory.class);

        Method single = AscServiceNetworkService.class.getDeclaredMethod("getNetworkStatus", String.class);
        GetMapping getMapping = single.getAnnotation(GetMapping.class);
        assertThat(getMapping.value()).containsExactly("/{dealershipCode}/status");
        assertThat(single.getParameters()[0].isAnnotationPresent(PathVariable.class)).isTrue();
        assertThat(single.getReturnType()).isEqualTo(ServiceNetworkStatusExService.class);

        Method batch = AscServiceNetworkService.class.getDeclaredMethod("batchGetNetworkStatus", List.class);
        PostMapping postMapping = batch.getAnnotation(PostMapping.class);
        assertThat(postMapping.value()).containsExactly("/status/batch");
        assertThat(batch.getParameters()[0].isAnnotationPresent(RequestBody.class)).isTrue();
        assertThat(batch.getGenericReturnType()).isInstanceOf(ParameterizedType.class);
        ParameterizedType type = (ParameterizedType) batch.getGenericReturnType();
        assertThat(type.getRawType()).isEqualTo(List.class);
        assertThat(type.getActualTypeArguments()[0]).isEqualTo(ServiceNetworkStatusExService.class);
    }

    @Test
    @DisplayName("Feign fallback：单查与批量均返回 null（上游故障未知，不返回空列表），不抛异常")
    void fallbackReturnsNull() {
        AscServiceNetworkService fallback = new AscServiceNetworkServiceFallbackFactory()
                .create(new IllegalStateException("afs-asc 不可用"));
        assertThatCode(() -> assertThat(fallback.getNetworkStatus("SHAS01")).isNull())
                .doesNotThrowAnyException();
        assertThatCode(() -> assertThat(fallback.batchGetNetworkStatus(List.of("A", "B", "A"))).isNull())
                .doesNotThrowAnyException();
        assertThatCode(() -> assertThat(fallback.batchGetNetworkStatus(null)).isNull())
                .doesNotThrowAnyException();
    }
}
