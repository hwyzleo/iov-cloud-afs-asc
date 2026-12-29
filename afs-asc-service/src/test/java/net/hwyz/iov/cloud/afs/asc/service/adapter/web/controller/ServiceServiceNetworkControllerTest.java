package net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller.service.ServiceServiceNetworkController;
import net.hwyz.iov.cloud.afs.asc.service.application.service.ServiceNetworkAppService;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import net.hwyz.iov.cloud.framework.web.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Modifier;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AFS-ASC-DSN-CR-001 §6.2：内部 Feign 状态契约控制器测试（裸 DTO 机器面、无权限注解、错误非 2xx）。
 */
class ServiceServiceNetworkControllerTest {

    private ServiceNetworkAppService appService;
    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        appService = mock(ServiceNetworkAppService.class);
        ServiceServiceNetworkController controller = new ServiceServiceNetworkController(appService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ServiceNetworkStatusExService statusEx(String code) {
        return ServiceNetworkStatusExService.builder()
                .dealershipCode(code)
                .effectiveVisible(true)
                .baseEligible(true)
                .authEffective(true)
                .displayStatus(DisplayStatus.SHOW)
                .acceptStatus(AcceptStatus.ACCEPTING)
                .displayLabel(DisplayLabel.OPEN)
                .canAcceptOrder(true)
                .canInitiateBooking(true)
                .capabilityCodes(List.of("cap_1"))
                .unknown(false)
                .evaluatedAt(Instant.parse("2026-12-29T02:00:00Z"))
                .build();
    }

    @Test
    @DisplayName("路由前缀与服务间约定：无权限注解、无 @RequiresLogin")
    void routeAndNoPermissionAnnotation() {
        RequestMapping mapping = ServiceServiceNetworkController.class.getAnnotation(RequestMapping.class);
        assertThat(mapping.value()).containsExactly("/service/service-network");
        for (var method : ServiceServiceNetworkController.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic()) {
                assertThat(method.isAnnotationPresent(RequiresPermissions.class)).isFalse();
            }
        }
    }

    @Test
    @DisplayName("单查 GET /{dealershipCode}/status 返回裸状态契约；不存在时机器面非 2xx + 501001")
    void singleStatus() throws Exception {
        when(appService.getNetworkStatus("SHAS01")).thenReturn(statusEx("SHAS01"));
        String body = mockMvc.perform(get("/service/service-network/SHAS01/status"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode node = objectMapper.readTree(body);
        assertThat(node.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(node.get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(node.get("canInitiateBooking").asBoolean()).isTrue();
        assertThat(node.get("unknown").asBoolean()).isFalse();
        assertThat(node.get("capabilityCodes")).hasSize(1);
        assertThat(node.has("evaluatedAt")).isTrue();

        when(appService.getNetworkStatus("NONE"))
                .thenThrow(new AscException(AscErrorCode.SERVICE_NETWORK_NOT_FOUND));
        var result = mockMvc.perform(get("/service/service-network/NONE/status"))
                .andExpect(status().is(422)).andReturn();
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(error.get("code").asText()).isEqualTo("501001");
    }

    @Test
    @DisplayName("批量 POST /status/batch 接收代码列表返回 bare 数组（未知项 unknown=true）")
    void batchStatus() throws Exception {
        when(appService.batchGetNetworkStatus(List.of("SHAS01", "MISSING")))
                .thenReturn(List.of(statusEx("SHAS01"),
                        ServiceNetworkStatusExService.builder().dealershipCode("MISSING")
                                .effectiveVisible(false).baseEligible(false).authEffective(false)
                                .canAcceptOrder(false).canInitiateBooking(false)
                                .capabilityCodes(List.of()).unknown(true)
                                .evaluatedAt(Instant.parse("2026-12-29T02:00:00Z")).build()));
        String body = mockMvc.perform(post("/service/service-network/status/batch")
                        .contentType(MediaType.APPLICATION_JSON).content("[\"SHAS01\",\"MISSING\"]"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode node = objectMapper.readTree(body);
        assertThat(node.isArray()).isTrue();
        assertThat(node).hasSize(2);
        assertThat(node.get(0).get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(node.get(1).get("unknown").asBoolean()).isTrue();

        when(appService.batchGetNetworkStatus(null)).thenReturn(List.of());
        String empty = mockMvc.perform(post("/service/service-network/status/batch"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(empty).isArray()).isTrue();
        assertThat(objectMapper.readTree(empty)).isEmpty();
    }
}
