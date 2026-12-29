package net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.AuthorizationStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCreateVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkMptVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkPauseVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkQueryVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkResumeVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkUpdateVo;
import net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller.mpt.MptServiceNetworkController;
import net.hwyz.iov.cloud.afs.asc.service.application.service.ServiceNetworkAppService;
import net.hwyz.iov.cloud.framework.audit.annotation.Log;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import net.hwyz.iov.cloud.framework.web.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AFS-ASC-DSN-CR-001 §6.1/§6.3：MPT 管理后台控制器权限注解、路由、参数/响应契约与错误响应面测试。
 */
class MptServiceNetworkControllerTest {

    private ServiceNetworkAppService appService;
    private MptServiceNetworkController controller;
    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        appService = mock(ServiceNetworkAppService.class);
        controller = new MptServiceNetworkController(appService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ServiceNetworkMptVo sampleVo() {
        return ServiceNetworkMptVo.builder()
                .dealershipCode("SHAS01")
                .authorizationStatus(AuthorizationStatus.AUTHORIZED)
                .authorizationStartDate(LocalDate.of(2026, 12, 1))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .authorizationEffectiveStatus(EffectiveAuthStatus.VALID)
                .displayStatus(DisplayStatus.SHOW)
                .capabilityCodes(List.of("cap_1"))
                .acceptStatus(AcceptStatus.ACCEPTING)
                .rowVersion(1)
                .baseUnavailable(false)
                .effectiveVisible(true)
                .canAcceptOrder(true)
                .canInitiateBooking(true)
                .displayLabel(DisplayLabel.OPEN)
                .build();
    }

    @Test
    @DisplayName("路由前缀与 6 权限点确定值、写操作 @Log 注解完整")
    void permissionAndRouteContract() throws Exception {
        RequestMapping mapping = MptServiceNetworkController.class.getAnnotation(RequestMapping.class);
        assertThat(mapping.value()).containsExactly("/api/mpt/service-network/v1");

        assertPermission("list", "afs:serviceNetwork:info:list", ServiceNetworkQueryVo.class);
        assertPermission("detail", "afs:serviceNetwork:info:query", String.class);
        assertPermission("add", "afs:serviceNetwork:info:add", ServiceNetworkCreateVo.class);
        assertPermission("update", "afs:serviceNetwork:info:edit", String.class, ServiceNetworkUpdateVo.class);
        assertPermission("pause", "afs:serviceNetwork:accept:pause", String.class, ServiceNetworkPauseVo.class);
        assertPermission("resume", "afs:serviceNetwork:accept:resume", String.class, ServiceNetworkResumeVo.class);
        assertPermission("capabilities", "afs:serviceNetwork:info:list");

        Set<String> perms = Arrays.stream(MptServiceNetworkController.class.getDeclaredMethods())
                .filter(m -> java.lang.reflect.Modifier.isPublic(m.getModifiers()) && !m.isSynthetic())
                .map(m -> m.getAnnotation(RequiresPermissions.class))
                .filter(a -> a != null)
                .map(a -> a.value()[0])
                .collect(Collectors.toSet());
        assertThat(perms).containsExactlyInAnyOrder(
                "afs:serviceNetwork:info:list", "afs:serviceNetwork:info:query",
                "afs:serviceNetwork:info:add", "afs:serviceNetwork:info:edit",
                "afs:serviceNetwork:accept:pause", "afs:serviceNetwork:accept:resume");
        assertThat(perms).hasSize(6);

        for (String writeMethod : List.of("add", "update", "pause", "resume")) {
            Method method = Arrays.stream(MptServiceNetworkController.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(writeMethod)).findFirst().orElseThrow();
            assertThat(method.getAnnotation(Log.class)).as(writeMethod + " 缺少 @Log 审计").isNotNull();
        }
        for (String readMethod : List.of("list", "detail", "capabilities")) {
            Method method = Arrays.stream(MptServiceNetworkController.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(readMethod)).findFirst().orElseThrow();
            assertThat(method.getAnnotation(Log.class)).as(readMethod + " 不应记录写审计").isNull();
        }
    }

    private void assertPermission(String methodName, String expected, Class<?>... params) throws Exception {
        Method method = MptServiceNetworkController.class.getDeclaredMethod(methodName, params);
        RequiresPermissions permission = method.getAnnotation(RequiresPermissions.class);
        assertThat(permission).as(methodName + " 缺少 @RequiresPermissions").isNotNull();
        assertThat(permission.value()).containsExactly(expected);
    }

    @Test
    @DisplayName("列表：GET /list 绑定 dealershipCode + 三售后状态筛选并返回 ApiResponse<PageResult>")
    void listContract() throws Exception {
        when(appService.list(any(ServiceNetworkQueryVo.class))).thenReturn(List.of(sampleVo()));
        String body = mockMvc.perform(get("/api/mpt/service-network/v1/list")
                        .param("dealershipCode", " SHAS01 ")
                        .param("authorizationStatus", "AUTHORIZED")
                        .param("displayStatus", "SHOW")
                        .param("acceptStatus", "ACCEPTING")
                        .param("pageNum", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode root = objectMapper.readTree(body);
        assertThat(root.get("code").asText()).isEqualTo("000000");
        assertThat(root.get("data").get("total").asInt()).isEqualTo(1);
        assertThat(root.get("data").get("items")).hasSize(1);
        assertThat(root.get("data").get("items").get(0).get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(root.get("data").get("items").get(0).get("effectiveVisible").asBoolean()).isTrue();
        assertThat(root.get("data").get("items").get(0).get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(root.get("data").get("items").get(0).get("displayLabel").asText()).isEqualTo("OPEN");

        ArgumentCaptor<ServiceNetworkQueryVo> captor = ArgumentCaptor.forClass(ServiceNetworkQueryVo.class);
        verify(appService).list(captor.capture());
        assertThat(captor.getValue().getDealershipCode()).isEqualTo(" SHAS01 ");
        assertThat(captor.getValue().getAuthorizationStatus()).isEqualTo("AUTHORIZED");
        assertThat(captor.getValue().getDisplayStatus()).isEqualTo("SHOW");
        assertThat(captor.getValue().getAcceptStatus()).isEqualTo("ACCEPTING");
    }

    @Test
    @DisplayName("详情：GET /{dealershipCode} 返回完整契约字段；不存在返回 501001（管理面 HTTP 200 + 业务码）")
    void detailContractAndNotFound() throws Exception {
        when(appService.getDetail("SHAS01")).thenReturn(sampleVo());
        String body = mockMvc.perform(get("/api/mpt/service-network/v1/SHAS01"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode data = objectMapper.readTree(body).get("data");
        assertThat(data.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(data.get("authorizationStatus").asText()).isEqualTo("AUTHORIZED");
        assertThat(data.get("authorizationEffectiveStatus").asText()).isEqualTo("VALID");
        assertThat(data.get("displayStatus").asText()).isEqualTo("SHOW");
        assertThat(data.get("acceptStatus").asText()).isEqualTo("ACCEPTING");
        assertThat(data.get("rowVersion").asInt()).isEqualTo(1);
        assertThat(data.has("baseUnavailable")).isTrue();
        assertThat(data.has("baseInfo")).isTrue();
        assertThat(data.has("unknownReason")).isTrue();

        when(appService.getDetail("NONE")).thenThrow(
                new AscException(AscErrorCode.SERVICE_NETWORK_NOT_FOUND));
        String errorBody = mockMvc.perform(get("/api/mpt/service-network/v1/NONE"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode error = objectMapper.readTree(errorBody);
        assertThat(error.get("code").asText()).isEqualTo("501001");
        assertThat(error.get("message").asText()).isNotBlank();
    }

    @Test
    @DisplayName("新增：POST / 接收售后专属字段并忽略基础资料字段，返回最新档案")
    void addContractIgnoresBaseFields() throws Exception {
        when(appService.create(any(ServiceNetworkCreateVo.class))).thenReturn(sampleVo());
        String json = "{\"dealershipCode\":\"SHAS01\",\"authorizationStatus\":\"AUTHORIZED\","
                + "\"authorizationStartDate\":\"2026-12-01\",\"authorizationEndDate\":\"2026-12-31\","
                + "\"displayStatus\":\"SHOW\",\"capabilityCodes\":[\"cap_1\"],"
                + "\"name\":\"伪造门店名称\",\"address\":\"伪造地址\",\"state\":\"1\",\"enable\":true,"
                + "\"serviceType\":\"A\",\"rowValid\":true}";
        String body = mockMvc.perform(post("/api/mpt/service-network/v1")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(body);
        assertThat(root.get("code").asText()).isEqualTo("000000");
        assertThat(root.get("data").get("dealershipCode").asText()).isEqualTo("SHAS01");

        ArgumentCaptor<ServiceNetworkCreateVo> captor = ArgumentCaptor.forClass(ServiceNetworkCreateVo.class);
        verify(appService).create(captor.capture());
        ServiceNetworkCreateVo request = captor.getValue();
        assertThat(request.getDealershipCode()).isEqualTo("SHAS01");
        assertThat(request.getAuthorizationStatus()).isEqualTo("AUTHORIZED");
        assertThat(request.getAuthorizationStartDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(request.getAuthorizationEndDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(request.getDisplayStatus()).isEqualTo("SHOW");
        assertThat(request.getCapabilityCodes()).containsExactly("cap_1");
        assertThat(ServiceNetworkCreateVo.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("name", "address", "state", "enable", "serviceType", "rowValid");
    }

    @Test
    @DisplayName("修改/暂停/恢复：PUT 与 POST 请求体绑定 rowVersion 并返回最新档案")
    void updatePauseResumeContracts() throws Exception {
        when(appService.update(eq("SHAS01"), any(ServiceNetworkUpdateVo.class))).thenReturn(sampleVo());
        String updateJson = "{\"authorizationStatus\":\"AUTHORIZED\",\"authorizationStartDate\":\"2026-12-01\","
                + "\"authorizationEndDate\":\"2026-12-31\",\"displayStatus\":\"SHOW\","
                + "\"capabilityCodes\":[\"cap_1\"],\"rowVersion\":3}";
        mockMvc.perform(put("/api/mpt/service-network/v1/SHAS01")
                        .contentType(MediaType.APPLICATION_JSON).content(updateJson))
                .andExpect(status().isOk());
        ArgumentCaptor<ServiceNetworkUpdateVo> updateCaptor =
                ArgumentCaptor.forClass(ServiceNetworkUpdateVo.class);
        verify(appService).update(eq("SHAS01"), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getRowVersion()).isEqualTo(3);
        assertThat(updateCaptor.getValue().getCapabilityCodes()).containsExactly("cap_1");

        when(appService.pause(eq("SHAS01"), any(ServiceNetworkPauseVo.class))).thenReturn(sampleVo());
        mockMvc.perform(post("/api/mpt/service-network/v1/SHAS01/accept/pause")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pauseReason\":\"设备检修\",\"rowVersion\":2}"))
                .andExpect(status().isOk());
        ArgumentCaptor<ServiceNetworkPauseVo> pauseCaptor = ArgumentCaptor.forClass(ServiceNetworkPauseVo.class);
        verify(appService).pause(eq("SHAS01"), pauseCaptor.capture());
        assertThat(pauseCaptor.getValue().getPauseReason()).isEqualTo("设备检修");
        assertThat(pauseCaptor.getValue().getRowVersion()).isEqualTo(2);

        when(appService.resume(eq("SHAS01"), any(ServiceNetworkResumeVo.class))).thenReturn(sampleVo());
        mockMvc.perform(post("/api/mpt/service-network/v1/SHAS01/accept/resume")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rowVersion\":4}"))
                .andExpect(status().isOk());
        ArgumentCaptor<ServiceNetworkResumeVo> resumeCaptor = ArgumentCaptor.forClass(ServiceNetworkResumeVo.class);
        verify(appService).resume(eq("SHAS01"), resumeCaptor.capture());
        assertThat(resumeCaptor.getValue().getRowVersion()).isEqualTo(4);
    }

    @Test
    @DisplayName("服务能力配置：GET /capabilities 返回启用项数组；空配置返回 []")
    void capabilitiesContract() throws Exception {
        when(appService.listCapabilities()).thenReturn(List.of(
                ServiceNetworkCapabilityVo.builder().code("CAP_OIL").label("机油保养").sort(1).build()));
        String body = mockMvc.perform(get("/api/mpt/service-network/v1/capabilities"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(body);
        assertThat(root.get("code").asText()).isEqualTo("000000");
        assertThat(root.get("data")).hasSize(1);
        assertThat(root.get("data").get(0).get("code").asText()).isEqualTo("CAP_OIL");
        assertThat(root.get("data").get(0).get("label").asText()).isEqualTo("机油保养");
        assertThat(root.get("data").get(0).get("sort").asInt()).isEqualTo(1);

        when(appService.listCapabilities()).thenReturn(List.of());
        String emptyBody = mockMvc.perform(get("/api/mpt/service-network/v1/capabilities"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(emptyBody).get("data").isArray()).isTrue();
        assertThat(objectMapper.readTree(emptyBody).get("data")).isEmpty();
    }
}
