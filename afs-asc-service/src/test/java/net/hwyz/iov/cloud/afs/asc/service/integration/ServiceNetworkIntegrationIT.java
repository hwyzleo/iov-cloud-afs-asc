package net.hwyz.iov.cloud.afs.asc.service.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.hwyz.iov.cloud.afs.asc.service.AscApplication;
import net.hwyz.iov.cloud.afs.asc.service.application.config.ServiceNetworkCapabilityProperties;
import net.hwyz.iov.cloud.edd.mpt.api.RemoteLogService;
import net.hwyz.iov.cloud.edd.org.api.service.OrgDealershipService;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import net.hwyz.iov.cloud.framework.security.auth.AuthLogic;
import net.hwyz.iov.cloud.framework.security.auth.AuthUtil;
import net.hwyz.iov.cloud.framework.web.context.SecurityContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * AFS-ASC-DSN-CR-001 §12：真实 MySQL + Flyway + Mapper + MockMvc 集成测试。
 * <p>
 * 运行（本机 MySQL，root 有建库权限）：
 * <pre>
 * ASC_IT_MYSQL_PASSWORD=&lt;password&gt; mvn -o test -Dit.mysql.password=&lt;password&gt;
 * </pre>
 * 未提供 {@code it.mysql.password} 时本类整体跳过（不静默伪造通过）。
 * ORG 通过 MockBean 模拟 Feign 契约（不表述为真实跨服务 E2E）；服务能力通过 Nacos 配置属性对象切换。
 */
@EnabledIfSystemProperty(named = "it.mysql.password", matches = ".+")
@AutoConfigureMockMvc
@SpringBootTest(classes = AscApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.cloud.nacos.config.enabled=false",
                "spring.cloud.nacos.discovery.enabled=false",
                "spring.datasource.url=jdbc:mysql://${it.mysql.host:127.0.0.1}:${it.mysql.port:3306}/${it.mysql.db:db_asc_it}"
                        + "?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8"
                        + "&allowMultiQueries=true&allowPublicKeyRetrieval=true&useSSL=false"
                        + "&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&preserveInstants=true"
                        + "&serverTimezone=UTC",
                "spring.datasource.username=${it.mysql.user:root}",
                "spring.datasource.password=${it.mysql.password:}",
                "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                "spring.flyway.enabled=true",
                "spring.flyway.locations=classpath:db/migration",
                "spring.flyway.baseline-on-migrate=true",
                "spring.flyway.baseline-version=0",
                "spring.flyway.table=flyway_schema_history",
                "spring.flyway.validate-on-migrate=true",
                "iov.web.jackson.zone-id=Asia/Shanghai",
                "iov.mysql.mapper-validation.mode=fail",
                "iov.mysql.time.enabled=false"
        })
@DisplayName("AFS-ASC 服务网络集成测试（真实 MySQL/Flyway/Mapper/MockMvc + ORG Mock）")
class ServiceNetworkIntegrationIT {

    private static final String MPT_BASE = "/api/mpt/service-network/v1";
    private static final String MOBILE_BASE = "/api/mobile/service-network/v1";
    private static final String SERVICE_BASE = "/service/service-network";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ServiceNetworkCapabilityProperties capabilityProperties;

    @MockBean
    private OrgDealershipService orgDealershipService;
    @MockBean
    private RemoteLogService remoteLogService;

    @BeforeEach
    void setUp() {
        AuthUtil.authLogic = Mockito.mock(AuthLogic.class);
        SecurityContextHolder.remove();
        jdbcTemplate.update("DELETE FROM tb_service_network_capability");
        jdbcTemplate.update("DELETE FROM tb_service_network");
        Mockito.reset(orgDealershipService);
        // 默认使用显式空能力清单（仅结构校验），能力配置测试内按需覆盖
        capabilityProperties.setCapabilities(new ArrayList<>());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.remove();
    }

    // ==================== Helpers ====================

    private DealershipExService record(String code, String state, Boolean enable, String serviceType,
                                       String businessHours) {
        return DealershipExService.builder()
                .code(code)
                .name("门店" + code)
                .shortName("简称" + code)
                .state(state)
                .enable(enable)
                .serviceType(serviceType)
                .businessHours(businessHours)
                .address("上海市浦东新区某路1号")
                .lon("121.473962")
                .lat("31.234567")
                .provinceCode("310000")
                .cityCode("310100")
                .countyCode("310105")
                .build();
    }

    private DealershipExService eligible(String code) {
        return record(code, "1", true, "S,D,A", "00:00-23:59");
    }

    private DealershipExService eligibleAt(String code, String lon, String lat) {
        return DealershipExService.builder()
                .code(code)
                .name("门店" + code)
                .shortName("简称" + code)
                .state("1")
                .enable(true)
                .serviceType("S,D,A")
                .businessHours("00:00-23:59")
                .address("上海市浦东新区某路1号")
                .lon(lon)
                .lat(lat)
                .provinceCode("310000")
                .cityCode("310100")
                .countyCode("310105")
                .build();
    }

    /**
     * 模拟 ORG batch 成功契约：仅返回传入码中存在于 records 的记录（缺失=不存在/无效）。
     */
    private void stubOrg(DealershipExService... records) {
        Map<String, DealershipExService> byCode = new LinkedHashMap<>();
        for (DealershipExService r : records) {
            byCode.put(r.getCode(), r);
        }
        when(orgDealershipService.getDealershipsByCodes(anyList())).thenAnswer(invocation -> {
            List<String> codes = invocation.getArgument(0);
            List<DealershipExService> result = new ArrayList<>();
            for (String code : codes) {
                DealershipExService record = byCode.get(code);
                if (record != null) {
                    result.add(record);
                }
            }
            return result;
        });
    }

    private void stubOrgUnavailable() {
        when(orgDealershipService.getDealershipsByCodes(anyList())).thenReturn(null);
    }

    private void stubCapabilityConfig(Map<String, String> codeToLabel) {
        List<Map<String, Object>> items = new ArrayList<>();
        int sort = 1;
        for (Map.Entry<String, String> entry : codeToLabel.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", entry.getKey());
            item.put("label", entry.getValue());
            item.put("sort", sort++);
            item.put("enabled", true);
            items.add(item);
        }
        capabilityProperties.setCapabilities(items);
    }

    private MvcResult perform(HttpMethod method, String path, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path)
                .header("X-User-Id", "1001")
                .header("X-Username", "admin");
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(builder).andReturn();
    }

    private JsonNode adminCall(HttpMethod method, String path, Object body) throws Exception {
        MvcResult result = perform(method, path, body);
        String content = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(result.getResponse().getStatus()).as("MPT HTTP 200，响应=%s", content).isEqualTo(200);
        return objectMapper.readTree(content);
    }

    private Map<String, Object> createBody(String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("dealershipCode", code);
        body.put("authorizationStatus", "AUTHORIZED");
        body.put("authorizationStartDate", "2020-01-01");
        body.put("authorizationEndDate", "2099-12-31");
        body.put("displayStatus", "SHOW");
        body.put("capabilityCodes", List.of("CAP_OIL", "CAP_TIRE"));
        return body;
    }

    private JsonNode createExpectSuccess(String code) throws Exception {
        stubCapabilityConfig(Map.of());
        JsonNode root = adminCall(HttpMethod.POST, MPT_BASE, createBody(code));
        assertThat(root.get("code").asText()).as("create response=%s", root).isEqualTo("000000");
        return root.get("data");
    }

    private void resumeExpectSuccess(String code, int rowVersion) throws Exception {
        JsonNode root = adminCall(HttpMethod.POST, MPT_BASE + "/" + code + "/accept/resume",
                Map.of("rowVersion", rowVersion));
        assertThat(root.get("code").asText()).as("resume response=%s", root).isEqualTo("000000");
    }

    // ==================== 1. Flyway DDL ====================

    @Test
    @DisplayName("Flyway V1.0.0 建表：tb_service_network / tb_service_network_capability 字段、唯一约束与索引")
    void flywayMigrationCreatesTablesAndIndexes() {
        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                        + "AND table_name IN ('tb_service_network', 'tb_service_network_capability')",
                Integer.class);
        assertThat(tableCount).isEqualTo(2);

        List<String> networkColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'tb_service_network'", String.class);
        assertThat(networkColumns).contains("id", "dealership_code", "authorization_status",
                "authorization_start_date", "authorization_end_date", "authorization_granted_at",
                "authorization_revoked_at", "display_status", "accept_status", "pause_reason",
                "pause_start_time", "description", "create_by", "create_time", "modify_by",
                "modify_time", "row_version", "row_valid");

        List<String> capabilityColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'tb_service_network_capability'", String.class);
        assertThat(capabilityColumns).contains("id", "network_id", "capability_code",
                "create_time", "modify_time", "row_version", "row_valid");

        List<Map<String, Object>> networkIndexes = jdbcTemplate.queryForList(
                "SHOW INDEX FROM tb_service_network");
        Set<String> networkIndexNames = new HashSet<>();
        for (Map<String, Object> index : networkIndexes) {
            networkIndexNames.add(String.valueOf(index.get("Key_name") != null
                    ? index.get("Key_name") : index.get("KEY_NAME")));
        }
        assertThat(networkIndexNames).contains("uk_service_network_dealership_code",
                "idx_service_network_display");

        List<Map<String, Object>> capabilityIndexes = jdbcTemplate.queryForList(
                "SHOW INDEX FROM tb_service_network_capability");
        Set<String> capabilityIndexNames = new HashSet<>();
        for (Map<String, Object> index : capabilityIndexes) {
            capabilityIndexNames.add(String.valueOf(index.get("Key_name") != null
                    ? index.get("Key_name") : index.get("KEY_NAME")));
        }
        assertThat(capabilityIndexNames).contains("uk_service_network_capability");

        // 唯一索引实际生效：重复 dealership_code 写入被数据库拒绝
        jdbcTemplate.update("INSERT INTO tb_service_network (dealership_code, row_version, row_valid) "
                + "VALUES ('UNIQ01', 1, 1)");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO tb_service_network (dealership_code, row_version, row_valid) "
                        + "VALUES ('UNIQ01', 1, 1)")).isInstanceOf(Exception.class);
        jdbcTemplate.update("DELETE FROM tb_service_network WHERE dealership_code = 'UNIQ01'");
    }

    // ==================== 2. MPT 全链路 + 生命周期 ====================

    @Test
    @DisplayName("MPT 全链路：建档→列表/详情→恢复→暂停→恢复→修改(HIDDEN 仍可接单)→乐观锁冲突，DB 状态与能力同步")
    void mptLifecycleEndToEnd() throws Exception {
        stubOrg(eligible("SHAS01"));

        // 建档
        JsonNode created = adminCall(HttpMethod.POST, MPT_BASE, createBody("SHAS01")).get("data");
        assertThat(created.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(created.get("authorizationStatus").asText()).isEqualTo("AUTHORIZED");
        assertThat(created.get("authorizationEffectiveStatus").asText()).isEqualTo("VALID");
        assertThat(created.get("displayStatus").asText()).isEqualTo("SHOW");
        assertThat(created.get("acceptStatus").asText()).isEqualTo("UNAVAILABLE");
        assertThat(created.get("rowVersion").asInt()).isEqualTo(1);
        assertThat(created.get("effectiveVisible").asBoolean()).isTrue();
        assertThat(created.get("canAcceptOrder").asBoolean()).isFalse();
        assertThat(created.get("canInitiateBooking").asBoolean()).isFalse();
        assertThat(created.get("displayLabel").asText()).isEqualTo("PAUSED");
        assertThat(created.get("baseUnavailable").asBoolean()).isFalse();
        assertThat(created.get("baseInfo").get("code").asText()).isEqualTo("SHAS01");
        assertThat(created.get("baseInfo").get("name").asText()).isEqualTo("门店SHAS01");
        assertThat(created.get("baseInfo").has("rowValid")).isFalse();

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT * FROM tb_service_network WHERE dealership_code = 'SHAS01'");
        assertThat(((Number) row.get("row_version")).intValue()).isEqualTo(1);
        assertThat(String.valueOf(row.get("row_valid"))).isIn("true", "1");
        assertThat(row.get("display_status")).isEqualTo("SHOW");
        assertThat(row.get("accept_status")).isEqualTo("UNAVAILABLE");
        Integer capCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tb_service_network_capability c JOIN tb_service_network n "
                        + "ON c.network_id = n.id WHERE n.dealership_code = 'SHAS01'", Integer.class);
        assertThat(capCount).isEqualTo(2);

        // 重复建档
        JsonNode duplicate = adminCall(HttpMethod.POST, MPT_BASE, createBody("SHAS01"));
        assertThat(duplicate.get("code").asText()).isEqualTo("501002");

        // 列表（筛选 + 分页 + ORG 基础摘要 + 派生字段）
        JsonNode list = adminCall(HttpMethod.GET,
                MPT_BASE + "/list?dealershipCode=SHAS01&authorizationStatus=AUTHORIZED&displayStatus=SHOW"
                        + "&acceptStatus=UNAVAILABLE&pageNum=1&pageSize=10", null);
        assertThat(list.get("code").asText()).isEqualTo("000000");
        assertThat(list.get("data").get("total").asInt()).isEqualTo(1);
        JsonNode listItem = list.get("data").get("items").get(0);
        assertThat(listItem.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(listItem.get("baseInfo").get("shortName").asText()).isEqualTo("简称SHAS01");
        assertThat(listItem.get("capabilityCodes")).hasSize(2);

        // 详情
        JsonNode detail = adminCall(HttpMethod.GET, MPT_BASE + "/SHAS01", null).get("data");
        assertThat(detail.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(detail.get("displayLabel").asText()).isEqualTo("PAUSED");
        assertThat(detail.get("capabilityCodes").toString()).contains("CAP_OIL", "CAP_TIRE");

        // 恢复接单：UNAVAILABLE -> ACCEPTING，rowVersion 1 -> 2
        JsonNode resumed = adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/resume",
                Map.of("rowVersion", 1));
        assertThat(resumed.get("code").asText()).isEqualTo("000000");
        JsonNode resumedData = resumed.get("data");
        assertThat(resumedData.get("acceptStatus").asText()).isEqualTo("ACCEPTING");
        assertThat(resumedData.get("rowVersion").asInt()).isEqualTo(2);
        assertThat(resumedData.get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(resumedData.get("canInitiateBooking").asBoolean()).isTrue();
        assertThat(resumedData.get("displayLabel").asText()).isEqualTo("OPEN");

        // 暂停接单：仅 ACCEPTING -> PAUSED，pauseReason 必填/时间服务端默认，rowVersion 2 -> 3
        JsonNode paused = adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/pause",
                Map.of("pauseReason", " 设备检修 ", "rowVersion", 2));
        assertThat(paused.get("code").asText()).isEqualTo("000000");
        JsonNode pausedData = paused.get("data");
        assertThat(pausedData.get("acceptStatus").asText()).isEqualTo("PAUSED");
        assertThat(pausedData.get("pauseReason").asText()).isEqualTo("设备检修");
        assertThat(pausedData.get("pauseStartTime").isNull()).isFalse();
        assertThat(pausedData.get("rowVersion").asInt()).isEqualTo(3);
        assertThat(pausedData.get("effectiveVisible").asBoolean()).isTrue();
        assertThat(pausedData.get("canAcceptOrder").asBoolean()).isFalse();
        assertThat(pausedData.get("displayLabel").asText()).isEqualTo("PAUSED");
        Map<String, Object> pausedRow = jdbcTemplate.queryForMap(
                "SELECT accept_status, pause_reason, pause_start_time, row_version FROM tb_service_network "
                        + "WHERE dealership_code = 'SHAS01'");
        assertThat(pausedRow.get("accept_status")).isEqualTo("PAUSED");
        assertThat(pausedRow.get("pause_reason")).isEqualTo("设备检修");
        assertThat(pausedRow.get("pause_start_time")).isNotNull();
        assertThat(((Number) pausedRow.get("row_version")).intValue()).isEqualTo(3);

        // 非法流转：PAUSED 状态下再次暂停 -> 501008
        JsonNode invalidPause = adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/pause",
                Map.of("pauseReason", "重复暂停", "rowVersion", 3));
        assertThat(invalidPause.get("code").asText()).isEqualTo("501008");

        // 恢复接单清空暂停字段，rowVersion 3 -> 4
        JsonNode resumedAgain = adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/resume",
                Map.of("rowVersion", 3));
        assertThat(resumedAgain.get("code").asText()).isEqualTo("000000");
        assertThat(resumedAgain.get("data").get("acceptStatus").asText()).isEqualTo("ACCEPTING");
        assertThat(resumedAgain.get("data").get("rowVersion").asInt()).isEqualTo(4);
        Map<String, Object> clearedRow = jdbcTemplate.queryForMap(
                "SELECT pause_reason, pause_start_time FROM tb_service_network WHERE dealership_code = 'SHAS01'");
        assertThat(clearedRow.get("pause_reason")).isNull();
        assertThat(clearedRow.get("pause_start_time")).isNull();

        // 修改：AUTHORIZED -> REVOKED，display HIDDEN，能力集合替换为 ["CAP_OIL"]，rowVersion 4 -> 5
        Map<String, Object> updateBody = new LinkedHashMap<>();
        updateBody.put("authorizationStatus", "REVOKED");
        updateBody.put("authorizationStartDate", "2020-01-01");
        updateBody.put("authorizationEndDate", "2099-12-31");
        updateBody.put("displayStatus", "HIDDEN");
        updateBody.put("capabilityCodes", List.of("CAP_OIL"));
        updateBody.put("rowVersion", 4);
        JsonNode updated = adminCall(HttpMethod.PUT, MPT_BASE + "/SHAS01", updateBody);
        assertThat(updated.get("code").asText()).isEqualTo("000000");
        assertThat(updated.get("data").get("rowVersion").asInt()).isEqualTo(5);
        assertThat(updated.get("data").get("authorizationStatus").asText()).isEqualTo("REVOKED");
        assertThat(updated.get("data").get("authorizationEffectiveStatus").asText()).isEqualTo("REVOKED");
        assertThat(updated.get("data").get("displayStatus").asText()).isEqualTo("HIDDEN");
        assertThat(updated.get("data").get("effectiveVisible").asBoolean()).isFalse();
        assertThat(updated.get("data").get("canAcceptOrder").asBoolean()).isFalse();
        assertThat(updated.get("data").get("displayLabel").isNull()).isTrue();
        assertThat(updated.get("data").get("capabilityCodes")).hasSize(1);
        Integer capCountAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tb_service_network_capability c JOIN tb_service_network n "
                        + "ON c.network_id = n.id WHERE n.dealership_code = 'SHAS01'", Integer.class);
        assertThat(capCountAfter).isEqualTo(1);

        // 乐观锁冲突：使用旧 rowVersion 4 -> 501009
        JsonNode conflict = adminCall(HttpMethod.PUT, MPT_BASE + "/SHAS01", updateBody);
        assertThat(conflict.get("code").asText()).isEqualTo("501009");

        // 授权有效但 HIDDEN + ACCEPTING：不可见仍可接单（Q4）
        Map<String, Object> restoreAuth = new LinkedHashMap<>();
        restoreAuth.put("authorizationStatus", "AUTHORIZED");
        restoreAuth.put("authorizationStartDate", "2020-01-01");
        restoreAuth.put("authorizationEndDate", "2099-12-31");
        restoreAuth.put("displayStatus", "HIDDEN");
        restoreAuth.put("capabilityCodes", List.of("CAP_OIL"));
        restoreAuth.put("rowVersion", 5);
        JsonNode hiddenAccepting = adminCall(HttpMethod.PUT, MPT_BASE + "/SHAS01", restoreAuth);
        assertThat(hiddenAccepting.get("code").asText()).isEqualTo("000000");
        assertThat(hiddenAccepting.get("data").get("rowVersion").asInt()).isEqualTo(6);
        assertThat(hiddenAccepting.get("data").get("effectiveVisible").asBoolean()).isFalse();
        assertThat(hiddenAccepting.get("data").get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(hiddenAccepting.get("data").get("canInitiateBooking").asBoolean()).isTrue();
        assertThat(hiddenAccepting.get("data").get("displayLabel").isNull()).isTrue();
    }

    // ==================== 3. 校验与错误场景 ====================

    @Test
    @DisplayName("建档/修改/暂停/恢复校验：ORG 故障 vs 不存在 vs 不合规/字段缺失、有效期、能力配置、rowVersion 必填")
    void validationErrorScenarios() throws Exception {
        // ORG 上游故障（fallback null）-> 501005，不误报门店不存在
        stubOrgUnavailable();
        JsonNode orgDown = adminCall(HttpMethod.POST, MPT_BASE, createBody("SHAS99"));
        assertThat(orgDown.get("code").asText()).isEqualTo("501005");
        assertThat(orgDown.get("message").asText()).contains("暂不可用");

        // ORG 成功列表缺失 -> 501003
        stubOrg();
        JsonNode missing = adminCall(HttpMethod.POST, MPT_BASE, createBody("SHAS99"));
        assertThat(missing.get("code").asText()).isEqualTo("501003");

        // 基础不合规（停用/永久停业/临时停业/serviceType 无 A）-> 501004
        stubOrg(record("SHAS03", "1", false, "S,A", "00:00-23:59"),
                record("SHAS04", "5", false, "S,A", "00:00-23:59"),
                record("SHAS05", "0", true, "S,A", "00:00-23:59"),
                record("SHAS06", "1", true, "S,D", "00:00-23:59"));
        for (String code : List.of("SHAS03", "SHAS04", "SHAS05", "SHAS06")) {
            JsonNode ineligible = adminCall(HttpMethod.POST, MPT_BASE, createBody(code));
            assertThat(ineligible.get("code").asText()).as("code=%s", code).isEqualTo("501004");
        }

        // ORG 字段缺失（enable=null）-> 501005 未知，不误判不合规/不存在
        stubOrg(record("SHAS07", "1", null, "A", "00:00-23:59"));
        JsonNode malformed = adminCall(HttpMethod.POST, MPT_BASE, createBody("SHAS07"));
        assertThat(malformed.get("code").asText()).isEqualTo("501005");

        // 授权有效期非法（AUTHORIZED 缺日期/结束早于开始）-> 501006
        stubOrg(eligible("SHAS01"));
        Map<String, Object> missingDates = createBody("SHAS01");
        missingDates.remove("authorizationStartDate");
        missingDates.remove("authorizationEndDate");
        assertThat(adminCall(HttpMethod.POST, MPT_BASE, missingDates).get("code").asText()).isEqualTo("501006");
        Map<String, Object> badPeriod = createBody("SHAS01");
        badPeriod.put("authorizationStartDate", "2026-12-31");
        badPeriod.put("authorizationEndDate", "2026-12-01");
        assertThat(adminCall(HttpMethod.POST, MPT_BASE, badPeriod).get("code").asText()).isEqualTo("501006");

        // 能力配置已启用项：未命中启用项 -> 501010；结构非法 -> 501010
        stubCapabilityConfig(Map.of("CAP_OIL", "机油保养"));
        Map<String, Object> notInDict = createBody("SHAS01");
        notInDict.put("capabilityCodes", List.of("CAP_TIRE"));
        assertThat(adminCall(HttpMethod.POST, MPT_BASE, notInDict).get("code").asText()).isEqualTo("501010");
        Map<String, Object> badStructure = createBody("SHAS01");
        badStructure.put("capabilityCodes", List.of("bad code"));
        assertThat(adminCall(HttpMethod.POST, MPT_BASE, badStructure).get("code").asText()).isEqualTo("501010");

        // 建档成功（能力配置已启用项，使用已启用编码 CAP_OIL）
        Map<String, Object> validCreate = createBody("SHAS01");
        validCreate.put("capabilityCodes", List.of("CAP_OIL"));
        JsonNode created = adminCall(HttpMethod.POST, MPT_BASE, validCreate);
        assertThat(created.get("code").asText()).isEqualTo("000000");

        // 非法流转：新建默认 UNAVAILABLE，直接暂停 -> 501008
        JsonNode pauseUnexpected = adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/pause",
                Map.of("pauseReason", "原因", "rowVersion", 1));
        assertThat(pauseUnexpected.get("code").asText()).isEqualTo("501008");

        // rowVersion 缺失 -> 100001（修改/暂停/恢复）
        Map<String, Object> updateNoVersion = new LinkedHashMap<>();
        updateNoVersion.put("authorizationStatus", "AUTHORIZED");
        updateNoVersion.put("authorizationStartDate", "2020-01-01");
        updateNoVersion.put("authorizationEndDate", "2099-12-31");
        updateNoVersion.put("displayStatus", "SHOW");
        updateNoVersion.put("capabilityCodes", List.of("CAP_OIL"));
        assertThat(adminCall(HttpMethod.PUT, MPT_BASE + "/SHAS01", updateNoVersion).get("code").asText())
                .isEqualTo("100001");
        assertThat(adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/pause",
                Map.of("pauseReason", "原因")).get("code").asText()).isEqualTo("100001");
        assertThat(adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/resume",
                Map.of()).get("code").asText()).isEqualTo("100001");

        // 恢复后可暂停：pauseReason 缺失/超长 -> 501007
        assertThat(adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/resume",
                Map.of("rowVersion", 1)).get("code").asText()).isEqualTo("000000");
        assertThat(adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/pause",
                Map.of("rowVersion", 2)).get("code").asText()).isEqualTo("501007");
        assertThat(adminCall(HttpMethod.POST, MPT_BASE + "/SHAS01/accept/pause",
                Map.of("pauseReason", "x".repeat(256), "rowVersion", 2)).get("code").asText()).isEqualTo("501007");
    }

    // ==================== 4. 服务能力配置接口 ====================

    @Test
    @DisplayName("能力配置接口：返回启用项按 sort 排序；显式空列表返回 [] 且仅结构校验；禁用历史项不可写入")
    void capabilityConfigEndpoint() throws Exception {
        stubOrg(eligible("SHAS01"), eligible("SHAS02"));
        Map<String, String> orderedConfig = new LinkedHashMap<>();
        orderedConfig.put("CAP_OIL", "机油保养");
        orderedConfig.put("CAP_TIRE", "轮胎服务");
        stubCapabilityConfig(orderedConfig);
        JsonNode caps = adminCall(HttpMethod.GET, MPT_BASE + "/capabilities", null);
        assertThat(caps.get("code").asText()).isEqualTo("000000");
        assertThat(caps.get("data")).hasSize(2);
        assertThat(caps.get("data").get(0).get("code").asText()).isEqualTo("CAP_OIL");
        assertThat(caps.get("data").get(0).get("label").asText()).isEqualTo("机油保养");
        assertThat(caps.get("data").get(0).get("sort").asInt()).isEqualTo(1);

        // 禁用历史项：capabilities 不返回且不可写入，但历史档案展示 label 仍可解析
        List<Map<String, Object>> withDisabled = new ArrayList<>();
        Map<String, Object> enabledItem = new LinkedHashMap<>();
        enabledItem.put("code", "CAP_OIL");
        enabledItem.put("label", "机油保养");
        enabledItem.put("sort", 1);
        enabledItem.put("enabled", true);
        withDisabled.add(enabledItem);
        Map<String, Object> disabledItem = new LinkedHashMap<>();
        disabledItem.put("code", "CAP_OLD");
        disabledItem.put("label", "历史下架能力");
        disabledItem.put("sort", 2);
        disabledItem.put("enabled", false);
        withDisabled.add(disabledItem);
        capabilityProperties.setCapabilities(withDisabled);
        JsonNode disabledCaps = adminCall(HttpMethod.GET, MPT_BASE + "/capabilities", null);
        assertThat(disabledCaps.get("data")).hasSize(1);
        assertThat(disabledCaps.get("data").get(0).get("code").asText()).isEqualTo("CAP_OIL");
        Map<String, Object> disabledBody = createBody("SHAS02");
        disabledBody.put("capabilityCodes", List.of("CAP_OLD"));
        assertThat(adminCall(HttpMethod.POST, MPT_BASE, disabledBody).get("code").asText()).isEqualTo("501010");

        // 显式空列表 -> capabilities 返回 []，不影响新建（仅结构校验）
        capabilityProperties.setCapabilities(new ArrayList<>());
        JsonNode emptyCaps = adminCall(HttpMethod.GET, MPT_BASE + "/capabilities", null);
        assertThat(emptyCaps.get("code").asText()).isEqualTo("000000");
        assertThat(emptyCaps.get("data").isArray()).isTrue();
        assertThat(emptyCaps.get("data")).isEmpty();
        Map<String, Object> body = createBody("SHAS02");
        body.put("capabilityCodes", List.of("ANY_VALID_CODE"));
        JsonNode created = adminCall(HttpMethod.POST, MPT_BASE, body);
        assertThat(created.get("code").asText()).isEqualTo("000000");
        assertThat(created.get("data").get("capabilityCodes").toString()).contains("ANY_VALID_CODE");

        // 配置未提供（null）-> 使用默认 10 项并按 sort 升序
        capabilityProperties.setCapabilities(null);
        JsonNode defaultCaps = adminCall(HttpMethod.GET, MPT_BASE + "/capabilities", null);
        assertThat(defaultCaps.get("data")).hasSize(10);
        assertThat(defaultCaps.get("data").get(0).get("code").asText()).isEqualTo("MAINTENANCE");
        assertThat(defaultCaps.get("data").get(9).get("code").asText()).isEqualTo("WARRANTY_CLAIM");
    }

    // ==================== 5. Mobile 契约 ====================

    @Test
    @DisplayName("Mobile：仅返回可见网点、不可见/不存在统一 NOT_FOUND(501001)、ORG 故障显式 501005 不伪装空列表")
    void mobileVisibilityAndOrgFailure() throws Exception {
        stubOrg(eligible("SHAS01"), eligible("SHAS02"), eligible("SHAS03"));
        createExpectSuccess("SHAS01");
        createExpectSuccess("SHAS02");
        createExpectSuccess("SHAS03");
        resumeExpectSuccess("SHAS01", 1);

        // SHAS02 已创建，用修改置为 HIDDEN（rowVersion 1 -> 2）
        Map<String, Object> hide = new LinkedHashMap<>();
        hide.put("authorizationStatus", "AUTHORIZED");
        hide.put("authorizationStartDate", "2020-01-01");
        hide.put("authorizationEndDate", "2099-12-31");
        hide.put("displayStatus", "HIDDEN");
        hide.put("capabilityCodes", List.of());
        hide.put("rowVersion", 1);
        assertThat(adminCall(HttpMethod.PUT, MPT_BASE + "/SHAS02", hide).get("code").asText()).isEqualTo("000000");

        // 重新模拟 ORG 成功但 SHAS03 记录缺失（不存在/无效）
        stubOrg(eligible("SHAS01"), eligible("SHAS02"));

        JsonNode list = adminCall(HttpMethod.GET, MOBILE_BASE + "/list", null);
        assertThat(list.get("code").asText()).isEqualTo("000000");
        assertThat(list.get("data")).hasSize(1);
        JsonNode item = list.get("data").get(0);
        assertThat(item.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(item.get("name").asText()).isEqualTo("门店SHAS01");
        assertThat(item.get("address").asText()).isEqualTo("上海市浦东新区某路1号");
        assertThat(item.get("displayLabel").asText()).isEqualTo("OPEN");
        assertThat(item.get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(item.get("canInitiateBooking").asBoolean()).isTrue();
        assertThat(item.has("distanceMeters")).isTrue();
        assertThat(item.get("distanceMeters").isNull()).isTrue();
        assertThat(item.has("pauseReason")).isFalse();

        // 详情：可见成功；隐藏/不存在/ORG 缺失统一 501001
        JsonNode detail = adminCall(HttpMethod.GET, MOBILE_BASE + "/SHAS01", null);
        assertThat(detail.get("code").asText()).isEqualTo("000000");
        assertThat(detail.get("data").get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(adminCall(HttpMethod.GET, MOBILE_BASE + "/SHAS02", null).get("code").asText())
                .isEqualTo("501001");
        assertThat(adminCall(HttpMethod.GET, MOBILE_BASE + "/NONE", null).get("code").asText())
                .isEqualTo("501001");
        assertThat(adminCall(HttpMethod.GET, MOBILE_BASE + "/SHAS03", null).get("code").asText())
                .isEqualTo("501001");

        // ORG 整体故障：列表明确 501005，不用空列表伪装；详情统一 501001
        stubOrgUnavailable();
        JsonNode listDown = adminCall(HttpMethod.GET, MOBILE_BASE + "/list", null);
        assertThat(listDown.get("code").asText()).isEqualTo("501005");
        assertThat(listDown.has("data")).isFalse();
        assertThat(adminCall(HttpMethod.GET, MOBILE_BASE + "/SHAS01", null).get("code").asText())
                .isEqualTo("501001");
    }

    @Test
    @DisplayName("Mobile 附近查询：WGS84 取整米/半径排序/等号边界/坐标缺失排除/501011 HTTP200/ORG 故障 501005/半径内空列表")
    void mobileNearbyQueryEndToEnd() throws Exception {
        stubOrg(
                eligibleAt("SHAS01", "121.473962", "31.234567"),
                eligibleAt("SHAS02", "121.483962", "31.234567"),
                eligibleAt("SHAS03", "121.478962", "31.234567"),
                eligibleAt("SHAS04", "121.573962", "31.234567"),
                eligibleAt("SHAS05", null, "31.234567"));
        for (String code : List.of("SHAS01", "SHAS02", "SHAS03", "SHAS04", "SHAS05")) {
            createExpectSuccess(code);
            resumeExpectSuccess(code, 1);
        }

        JsonNode nearby = adminCall(HttpMethod.GET,
                MOBILE_BASE + "/list?lng=121.473962&lat=31.234567&radiusMeters=5000", null);
        assertThat(nearby.get("code").asText()).isEqualTo("000000");
        assertThat(nearby.get("data")).hasSize(3);
        assertThat(nearby.get("data").get(0).get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(nearby.get("data").get(0).get("distanceMeters").asLong()).isZero();
        assertThat(nearby.get("data").get(1).get("dealershipCode").asText()).isEqualTo("SHAS03");
        assertThat(nearby.get("data").get(1).get("distanceMeters").asLong()).isEqualTo(476L);
        assertThat(nearby.get("data").get(2).get("dealershipCode").asText()).isEqualTo("SHAS02");
        assertThat(nearby.get("data").get(2).get("distanceMeters").asLong()).isEqualTo(953L);
        // 坐标缺失的 SHAS05 与超半径的 SHAS04 被排除，整单仍成功
        for (JsonNode item : nearby.get("data")) {
            assertThat(item.get("dealershipCode").asText()).isNotIn("SHAS04", "SHAS05");
            assertThat(item.get("distanceMeters").isNumber()).isTrue();
        }

        // 半径等号边界：476 包含 SHAS03；distance ASC 排序
        JsonNode boundary = adminCall(HttpMethod.GET,
                MOBILE_BASE + "/list?lng=121.473962&lat=31.234567&radiusMeters=476", null);
        assertThat(boundary.get("code").asText()).isEqualTo("000000");
        assertThat(boundary.get("data")).hasSize(2);
        assertThat(boundary.get("data").get(0).get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(boundary.get("data").get(1).get("dealershipCode").asText()).isEqualTo("SHAS03");
        assertThat(boundary.get("data").get(1).get("distanceMeters").asLong()).isEqualTo(476L);

        // 缺省 radiusMeters=5000 时同样生效
        JsonNode defaultRadius = adminCall(HttpMethod.GET,
                MOBILE_BASE + "/list?lng=121.473962&lat=31.234567", null);
        assertThat(defaultRadius.get("code").asText()).isEqualTo("000000");
        assertThat(defaultRadius.get("data")).hasSize(3);

        // 半径内无符合门店 -> 真实空列表 []
        JsonNode empty = adminCall(HttpMethod.GET,
                MOBILE_BASE + "/list?lng=0&lat=0&radiusMeters=100", null);
        assertThat(empty.get("code").asText()).isEqualTo("000000");
        assertThat(empty.get("data").isArray()).isTrue();
        assertThat(empty.get("data")).isEmpty();

        // 参数非法 -> HTTP 200 + code=501011 + 无 data
        for (String query : List.of(
                "?lng=121.473962",
                "?lat=31.234567",
                "?lng=121.473962&lat=31.234567&radiusMeters=99",
                "?lng=121.473962&lat=31.234567&radiusMeters=50001",
                "?lng=121.473962&lat=31.234567&radiusMeters=5000.0",
                "?lng=NaN&lat=31.234567",
                "?lng=181&lat=31.234567",
                "?lng=121.473962&lat=91",
                "?lng=121.473962&lat=31.234567&radiusMeters=",
                "?radiusMeters=5000")) {
            JsonNode invalid = adminCall(HttpMethod.GET, MOBILE_BASE + "/list" + query, null);
            assertThat(invalid.get("code").asText()).as("query=%s", query).isEqualTo("501011");
            assertThat(invalid.get("message").asText()).isNotBlank();
            assertThat(invalid.has("data")).isFalse();
        }

        // 全空参数等价无定位：返回全部可见网点且 distanceMeters=null
        JsonNode blank = adminCall(HttpMethod.GET,
                MOBILE_BASE + "/list?lng=&lat=&radiusMeters=", null);
        assertThat(blank.get("code").asText()).isEqualTo("000000");
        assertThat(blank.get("data")).hasSize(5);
        for (JsonNode item : blank.get("data")) {
            assertThat(item.has("distanceMeters")).isTrue();
            assertThat(item.get("distanceMeters").isNull()).isTrue();
        }

        // ORG 上游故障：带定位也不得伪装空列表，仍 501005
        stubOrgUnavailable();
        JsonNode orgDown = adminCall(HttpMethod.GET,
                MOBILE_BASE + "/list?lng=121.473962&lat=31.234567&radiusMeters=5000", null);
        assertThat(orgDown.get("code").asText()).isEqualTo("501005");
        assertThat(orgDown.has("data")).isFalse();
    }

    // ==================== 6. 内部 Feign 状态契约 ====================

    @Test
    @DisplayName("Feign 状态接口：单查裸契约/批量含 unknown 缺省项/不存在机器面非 2xx 501001")
    void serviceFeignContractEndToEnd() throws Exception {
        stubOrg(eligible("SHAS01"));
        createExpectSuccess("SHAS01");
        resumeExpectSuccess("SHAS01", 1);

        MvcResult single = perform(HttpMethod.GET, SERVICE_BASE + "/SHAS01/status", null);
        String singleBody = single.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(single.getResponse().getStatus()).as("body=%s", singleBody).isEqualTo(200);
        JsonNode status = objectMapper.readTree(singleBody);
        assertThat(status.get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(status.get("effectiveVisible").asBoolean()).isTrue();
        assertThat(status.get("baseEligible").asBoolean()).isTrue();
        assertThat(status.get("authEffective").asBoolean()).isTrue();
        assertThat(status.get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(status.get("canInitiateBooking").asBoolean()).isTrue();
        assertThat(status.get("displayLabel").asText()).isEqualTo("OPEN");
        assertThat(status.get("unknown").asBoolean()).isFalse();
        assertThat(status.get("capabilityCodes")).hasSize(2);
        assertThat(status.has("evaluatedAt")).isTrue();

        MvcResult batch = perform(HttpMethod.POST, SERVICE_BASE + "/status/batch",
                List.of("SHAS01", "MISSING", "SHAS01"));
        assertThat(batch.getResponse().getStatus()).isEqualTo(200);
        JsonNode batchStatus = objectMapper.readTree(
                batch.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(batchStatus).hasSize(2);
        assertThat(batchStatus.get(0).get("dealershipCode").asText()).isEqualTo("SHAS01");
        assertThat(batchStatus.get(0).get("canAcceptOrder").asBoolean()).isTrue();
        assertThat(batchStatus.get(1).get("dealershipCode").asText()).isEqualTo("MISSING");
        assertThat(batchStatus.get(1).get("unknown").asBoolean()).isTrue();
        assertThat(batchStatus.get(1).get("canAcceptOrder").asBoolean()).isFalse();
        assertThat(batchStatus.get(1).get("canInitiateBooking").asBoolean()).isFalse();

        MvcResult notFound = perform(HttpMethod.GET, SERVICE_BASE + "/NONE/status", null);
        String notFoundBody = notFound.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(notFound.getResponse().getStatus()).as("机器面错误应非 2xx，body=%s", notFoundBody)
                .isEqualTo(422);
        assertThat(objectMapper.readTree(notFoundBody).get("code").asText()).isEqualTo("501001");
    }

    // ==================== 7. ORG Feign Mock 契约语义 ====================

    @Test
    @DisplayName("ORG Mock：成功/缺失/部分缺失/fallback null/字段缺失 语义在 MPT 列表与建档中正确区分")
    void orgMockContractSemantics() throws Exception {
        stubOrg(eligible("SHAS01"), eligible("SHAS02"), record("SHAS03", null, true, "A", "00:00-23:59"));
        createExpectSuccess("SHAS01");
        createExpectSuccess("SHAS02");

        // 部分缺失：SHAS01 存在，SHAS02 在 ORG 成功列表中缺失 -> 列表保留档案但 baseInfo=null/baseUnavailable=false/不可见
        stubOrg(eligible("SHAS01"));
        JsonNode list = adminCall(HttpMethod.GET, MPT_BASE + "/list?pageNum=1&pageSize=10", null);
        assertThat(list.get("data").get("total").asInt()).isEqualTo(2);
        JsonNode items = list.get("data").get("items");
        JsonNode shas02 = null;
        for (JsonNode item : items) {
            if ("SHAS02".equals(item.get("dealershipCode").asText())) {
                shas02 = item;
            }
        }
        assertThat(shas02).isNotNull();
        assertThat(shas02.get("baseInfo").isNull()).isTrue();
        assertThat(shas02.get("baseUnavailable").asBoolean()).isFalse();
        assertThat(shas02.get("effectiveVisible").asBoolean()).isFalse();
        assertThat(shas02.get("canAcceptOrder").asBoolean()).isFalse();
        assertThat(shas02.get("unknownReason").asText()).contains("不存在或记录无效");

        // ORG 整体故障（fallback null）：MPT 列表不伪造基础资料，baseUnavailable=true
        stubOrgUnavailable();
        JsonNode listDown = adminCall(HttpMethod.GET, MPT_BASE + "/list?pageNum=1&pageSize=10", null);
        assertThat(listDown.get("code").asText()).isEqualTo("000000");
        for (JsonNode item : listDown.get("data").get("items")) {
            assertThat(item.get("baseInfo").isNull()).isTrue();
            assertThat(item.get("baseUnavailable").asBoolean()).isTrue();
            assertThat(item.get("effectiveVisible").asBoolean()).isFalse();
            assertThat(item.get("canAcceptOrder").asBoolean()).isFalse();
        }

        // 详情同样标注不可用，不抛不存在错误
        JsonNode detailDown = adminCall(HttpMethod.GET, MPT_BASE + "/SHAS01", null);
        assertThat(detailDown.get("code").asText()).isEqualTo("000000");
        assertThat(detailDown.get("data").get("baseInfo").isNull()).isTrue();
        assertThat(detailDown.get("data").get("baseUnavailable").asBoolean()).isTrue();
        assertThat(detailDown.get("data").get("canAcceptOrder").asBoolean()).isFalse();
    }
}
