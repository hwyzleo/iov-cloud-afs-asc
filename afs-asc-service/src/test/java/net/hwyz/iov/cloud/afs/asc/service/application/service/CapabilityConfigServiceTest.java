package net.hwyz.iov.cloud.afs.asc.service.application.service;

import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.service.application.config.ServiceNetworkCapabilityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AFS-ASC-REQ/DSN-CR-001：服务能力 Nacos 配置解析、默认清单、空配置兜底、写入校验与展示标签解析单元测试。
 */
class CapabilityConfigServiceTest {

    private ServiceNetworkCapabilityProperties properties;
    private CapabilityConfigService capabilityService;

    @BeforeEach
    void setUp() {
        properties = new ServiceNetworkCapabilityProperties();
        capabilityService = new CapabilityConfigService(properties);
    }

    private Map<String, Object> item(String code, Object label, Object sort, Object enabled) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (code != null) {
            map.put("code", code);
        }
        if (label != null) {
            map.put("label", label);
        }
        if (sort != null) {
            map.put("sort", sort);
        }
        if (enabled != null) {
            map.put("enabled", enabled);
        }
        return map;
    }

    @Test
    @DisplayName("配置未提供（属性 null）-> 使用代码内置默认 10 项能力，按 sort 升序")
    void defaultCapabilitiesWhenPropertyMissing() {
        assertThat(properties.getCapabilities()).isNull();

        List<ServiceNetworkCapabilityVo> options = capabilityService.listEnabledCapabilities();
        assertThat(options).hasSize(10);
        assertThat(options).extracting(ServiceNetworkCapabilityVo::getCode).containsExactly(
                "MAINTENANCE", "MECHANICAL_REPAIR", "SHEET_METAL", "PAINT", "ACCIDENT_REPAIR",
                "EV_HIGH_VOLTAGE", "ROADSIDE_ASSIST", "TIRE_SERVICE", "CAR_WASH", "WARRANTY_CLAIM");
        assertThat(options).extracting(ServiceNetworkCapabilityVo::getLabel).containsExactly(
                "保养", "机电维修", "钣金", "喷漆", "事故车维修",
                "三电/高压电维修", "道路救援", "轮胎服务", "洗车美容", "质保索赔");
        assertThat(options).extracting(ServiceNetworkCapabilityVo::getSort)
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);

        // 默认清单同样参与写入校验
        assertThat(capabilityService.validateAndNormalizeCodes(List.of(" MAINTENANCE ", "CAR_WASH")))
                .containsExactly("MAINTENANCE", "CAR_WASH");
        assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of("CAP_OIL")))
                .isInstanceOf(AscException.class)
                .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                        .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID));

        // 属性对象缺失也按默认清单防呆
        assertThat(new CapabilityConfigService(null).listEnabledCapabilities()).hasSize(10);
    }

    @Test
    @DisplayName("Nacos 显式空列表 [] -> 不使用默认值，capabilities 返回 [] 且写入仅做结构校验")
    void explicitEmptyListIsEmptyNotDefault() {
        properties.setCapabilities(new ArrayList<>());

        assertThat(capabilityService.listEnabledCapabilities()).isEmpty();
        assertThat(capabilityService.validateAndNormalizeCodes(List.of(" cap_1 ", "cap-2", "cap_1", "A1_b-2")))
                .containsExactly("cap_1", "cap-2", "A1_b-2");
        assertThat(capabilityService.validateAndNormalizeCodes(null)).isEmpty();
        assertThat(capabilityService.validateAndNormalizeCodes(List.of())).isEmpty();

        for (String invalid : List.of("", "   ", "bad code", "cap@1", "a".repeat(33), "中文能力")) {
            assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of(invalid)))
                    .isInstanceOf(AscException.class)
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                            .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID))
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("501010"));
        }
        assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(Arrays.asList("cap_1", null)))
                .isInstanceOf(AscException.class);
        String len32 = "a".repeat(32);
        assertThat(capabilityService.validateAndNormalizeCodes(List.of(len32))).containsExactly(len32);

        Map<String, String> labels = capabilityService.resolveCapabilityLabels(List.of("cap_1"));
        assertThat(labels).containsEntry("cap_1", "cap_1");
    }

    @Test
    @DisplayName("Nacos 自定义清单：启用项排序、禁用项过滤、label 缺省回退 code、sort 缺省排末尾")
    void customConfigSortingAndFiltering() {
        List<Map<String, Object>> raw = new ArrayList<>();
        raw.add(item("C_B", "能力B", 2, true));
        raw.add(item("C_A", "能力A", "1", null));
        raw.add(item("C_OFF", "停用能力", 0, false));
        raw.add(item("C_NOLABEL", "   ", null, null));
        raw.add(item("C_BADSORT", "排序非法", "abc", "1"));
        raw.add(item("C_BOOLOFF", "字符串禁用", 3, "false"));
        raw.add(item("C_NUMOFF", "数字禁用", 4, 0));
        properties.setCapabilities(raw);

        List<ServiceNetworkCapabilityVo> options = capabilityService.listEnabledCapabilities();
        assertThat(options).extracting(ServiceNetworkCapabilityVo::getCode)
                .containsExactly("C_A", "C_B", "C_BADSORT", "C_NOLABEL");
        assertThat(options.get(0).getSort()).isEqualTo(1);
        assertThat(options.get(1).getLabel()).isEqualTo("能力B");
        assertThat(options.get(2).getSort()).isEqualTo(Integer.MAX_VALUE);
        assertThat(options.get(3).getLabel()).isEqualTo("C_NOLABEL");
        assertThat(options.get(3).getSort()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    @DisplayName("非法项/重复 code 容错：忽略非对象与非法 code、重复保留首个、不抛异常")
    void invalidItemsAndDuplicateCodesTolerated() {
        List<Map<String, Object>> raw = new ArrayList<>();
        raw.add(null);
        raw.add(item(null, "无编码", 1, true));
        raw.add(item("   ", "空白编码", 1, true));
        raw.add(item("bad code", "非法编码", 1, true));
        raw.add(item("a".repeat(33), "超长编码", 1, true));
        raw.add(item(" C_TRIM ", "去空格编码", 2, true));
        raw.add(item("C_DUP", "首个标签", 5, true));
        raw.add(item("C_DUP", "重复标签", 6, true));
        raw.add(item("C_DUP", "再次重复", 7, false));
        raw.add(item("C_HISTORY", "历史下架能力", 8, false));
        properties.setCapabilities(raw);

        List<ServiceNetworkCapabilityVo> options = capabilityService.listEnabledCapabilities();
        assertThat(options).extracting(ServiceNetworkCapabilityVo::getCode)
                .containsExactly("C_TRIM", "C_DUP");
        assertThat(options.get(1).getLabel()).isEqualTo("首个标签");
        assertThat(options.get(1).getSort()).isEqualTo(5);

        // 历史禁用项不可写入，但展示 label 仍可解析
        assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of("C_HISTORY")))
                .isInstanceOf(AscException.class)
                .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                        .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID));
        Map<String, String> labels = capabilityService.resolveCapabilityLabels(
                List.of("C_HISTORY", "C_DUP", "C_MISSING"));
        assertThat(labels)
                .containsEntry("C_HISTORY", "历史下架能力")
                .containsEntry("C_DUP", "首个标签")
                .containsEntry("C_MISSING", "C_MISSING");
    }

    @Test
    @DisplayName("启用项非空：写入仅接受 enabled=true 项，禁用/未知/重复后续项均 CAPABILITY_CODE_INVALID")
    void configuredValidationRejectsDisabledAndUnknown() {
        properties.setCapabilities(List.of(
                item("CAP_OIL", "机油保养", 1, 1),
                item("CAP_TIRE", "轮胎服务", 2, true),
                item("CAP_OFF", "停用服务", 3, 0)));

        assertThat(capabilityService.validateAndNormalizeCodes(List.of(" CAP_OIL ", "CAP_TIRE")))
                .containsExactly("CAP_OIL", "CAP_TIRE");
        for (String notAllowed : List.of("CAP_UNKNOWN", "CAP_OFF", "MAINTENANCE")) {
            assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of(notAllowed)))
                    .isInstanceOf(AscException.class)
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                            .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID))
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("501010"));
        }
        // 结构校验优先于配置项校验
        assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of("bad code")))
                .isInstanceOf(AscException.class)
                .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                        .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID));
    }

    @Test
    @DisplayName("仅禁用项配置：无启用项时写入退化为仅结构校验，历史禁用项 label 仍可解析")
    void onlyDisabledItemsAllowsStructuralOnly() {
        properties.setCapabilities(List.of(item("CAP_OFF", "停用能力", 3, false)));

        assertThat(capabilityService.listEnabledCapabilities()).isEmpty();
        assertThat(capabilityService.validateAndNormalizeCodes(List.of("cap_any")))
                .containsExactly("cap_any");
        assertThat(capabilityService.resolveCapabilityLabels(List.of("CAP_OFF")))
                .containsEntry("CAP_OFF", "停用能力");
    }

    @Test
    @DisplayName("配置读取异常防御：属性 getter 抛异常时不抛出未捕获异常，返回空并仅结构校验")
    void propertyReadFailureIsDefensive() {
        ServiceNetworkCapabilityProperties broken = new ServiceNetworkCapabilityProperties() {
            @Override
            public List<Map<String, Object>> getCapabilities() {
                throw new IllegalStateException("malformed config");
            }
        };
        CapabilityConfigService service = new CapabilityConfigService(broken);
        assertThat(service.listEnabledCapabilities()).isEmpty();
        assertThat(service.validateAndNormalizeCodes(List.of("cap_any"))).containsExactly("cap_any");
        assertThat(service.resolveCapabilityLabels(List.of("cap_any"))).containsEntry("cap_any", "cap_any");
    }
}
