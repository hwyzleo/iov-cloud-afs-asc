package net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkAppVo;
import net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller.mobile.MobileServiceNetworkController;
import net.hwyz.iov.cloud.afs.asc.service.application.service.ServiceNetworkAppService;
import net.hwyz.iov.cloud.framework.web.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AFS-ASC-DSN-CR-001 §6.2：Mobile 契约基线测试（仅可见网点、不返回暂停原因、不可见统一 NOT_FOUND）。
 */
class MobileServiceNetworkControllerTest {

    private ServiceNetworkAppService appService;
    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        appService = mock(ServiceNetworkAppService.class);
        MobileServiceNetworkController controller = new MobileServiceNetworkController(appService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ServiceNetworkAppVo appVo(String code) {
        return ServiceNetworkAppVo.builder()
                .dealershipCode(code)
                .name("上海售后中心")
                .shortName("沪售后")
                .address("上海市浦东新区某路1号")
                .lon("121.473962")
                .lat("31.234567")
                .provinceCode("310000")
                .cityCode("310100")
                .countyCode("310105")
                .businessHours("09:00-18:00")
                .serviceType("S,D,A")
                .capabilityCodes(List.of("cap_1"))
                .displayStatus(DisplayStatus.SHOW)
                .acceptStatus(AcceptStatus.ACCEPTING)
                .displayLabel(DisplayLabel.OPEN)
                .canAcceptOrder(true)
                .canInitiateBooking(true)
                .effectiveVisible(true)
                .build();
    }

    @Test
    @DisplayName("路由前缀 /api/mobile/service-network/v1，无权限注解（仅登录态由网关控制）")
    void routeAndPath() {
        RequestMapping mapping = MobileServiceNetworkController.class.getAnnotation(RequestMapping.class);
        assertThat(mapping.value()).containsExactly("/api/mobile/service-network/v1");
    }

    @Test
    @DisplayName("GET /list 返回 ApiResponse<List<ServiceNetworkAppVo>>，含状态/派生字段且不含暂停原因")
    void listContract() throws Exception {
        when(appService.listVisibleForMobile()).thenReturn(List.of(appVo("SHAS01")));
        String body = mockMvc.perform(get("/api/mobile/service-network/v1/list"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(body);
        assertThat(root.get("code").asText()).isEqualTo("000000");
        JsonNode item = root.get("data").get(0);
        assertThat(item.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(item.get("name").asText()).isEqualTo("上海售后中心");
        assertThat(item.get("address").asText()).isEqualTo("上海市浦东新区某路1号");
        assertThat(item.get("displayLabel").asText()).isEqualTo("OPEN");
        assertThat(item.get("acceptStatus").asText()).isEqualTo("ACCEPTING");
        assertThat(item.get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(item.get("canInitiateBooking").asBoolean()).isTrue();
        assertThat(item.has("pauseReason")).isFalse();
        assertThat(item.has("pauseStartTime")).isFalse();
    }

    @Test
    @DisplayName("GET /list ORG 整体故障返回明确业务错误 501005，不返回空数组伪装无网点")
    void listOrgUnavailable() throws Exception {
        when(appService.listVisibleForMobile()).thenThrow(
                new AscException(AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE));
        String body = mockMvc.perform(get("/api/mobile/service-network/v1/list"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(body);
        assertThat(root.get("code").asText()).isEqualTo("501005");
        assertThat(root.has("data")).isFalse();
    }

    @Test
    @DisplayName("GET /{dealershipCode} 可见返回详情；不可见/不存在/未知统一 NOT_FOUND(501001)")
    void detailContractAndNotFound() throws Exception {
        when(appService.getVisibleDetailForMobile("SHAS01")).thenReturn(appVo("SHAS01"));
        String body = mockMvc.perform(get("/api/mobile/service-network/v1/SHAS01"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(body);
        assertThat(root.get("code").asText()).isEqualTo("000000");
        assertThat(root.get("data").get("dealershipCode").asText()).isEqualTo("SHAS01");

        when(appService.getVisibleDetailForMobile("HIDDEN"))
                .thenThrow(new AscException(AscErrorCode.SERVICE_NETWORK_NOT_FOUND, "售后网点不存在或不可见"));
        String hiddenBody = mockMvc.perform(get("/api/mobile/service-network/v1/HIDDEN"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode hidden = objectMapper.readTree(hiddenBody);
        assertThat(hidden.get("code").asText()).isEqualTo("501001");
        assertThat(hidden.get("message").asText()).isEqualTo("售后网点不存在或不可见");
    }
}
