package net.hwyz.iov.cloud.afs.asc.service.application.service;

import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.edd.dict.api.service.DictionaryService;
import net.hwyz.iov.cloud.edd.dict.api.vo.response.DictionaryResponse;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AFS-ASC-DSN-CR-001 §4.2/§6.1/§12：服务能力字典查询、结构校验、字典命中校验与降级单元测试。
 */
class CapabilityDictionaryServiceTest {

    private DictionaryService dictionaryService;
    private CapabilityDictionaryService capabilityService;

    @BeforeEach
    void setUp() {
        dictionaryService = mock(DictionaryService.class);
        capabilityService = new CapabilityDictionaryService(dictionaryService, "afs_service_capability");
    }

    private Map<String, Object> item(String code, String label, Object sort, Object enable) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", code);
        map.put("label", label);
        map.put("sort", sort);
        if (enable != null) {
            map.put("enable", enable);
        }
        return map;
    }

    private void stubItems(List<Map<String, Object>> items) {
        when(dictionaryService.getDictionary("afs_service_capability"))
                .thenReturn(DictionaryResponse.builder()
                        .code("afs_service_capability").name("售后服务能力").items(items).build());
    }

    @Test
    @DisplayName("启用字典项映射与排序：code/label/sort，过滤禁用项，label 缺省回退 code")
    void listEnabledCapabilities() {
        List<Map<String, Object>> items = new ArrayList<>();
        items.add(item("CAP_B", "能力B", 2, 1));
        items.add(item("CAP_A", "能力A", 1, true));
        items.add(item("CAP_OFF", "停用能力", 0, 0));
        items.add(item("CAP_NO_LABEL", null, 3, null));
        items.add(item("cap_dup", "重复一", 5, true));
        items.add(item("cap_dup", "重复二", 6, true));
        stubItems(items);

        List<ServiceNetworkCapabilityVo> options = capabilityService.listEnabledCapabilities();
        assertThat(options).extracting(ServiceNetworkCapabilityVo::getCode)
                .containsExactly("CAP_A", "CAP_B", "CAP_NO_LABEL", "cap_dup");
        assertThat(options.get(0).getLabel()).isEqualTo("能力A");
        assertThat(options.get(0).getSort()).isEqualTo(1);
        assertThat(options.get(2).getLabel()).isEqualTo("CAP_NO_LABEL");
        assertThat(options.get(3).getLabel()).isEqualTo("重复一");
    }

    @Test
    @DisplayName("字典未配置（null/items 空/异常）-> capabilities 返回空数组，不抛异常")
    void dictionaryUnavailableReturnsEmpty() {
        when(dictionaryService.getDictionary(anyString())).thenReturn(null);
        assertThat(capabilityService.listEnabledCapabilities()).isEmpty();

        stubItems(List.of());
        assertThat(capabilityService.listEnabledCapabilities()).isEmpty();

        when(dictionaryService.getDictionary(anyString())).thenThrow(new RuntimeException("EDD-DICT down"));
        assertThat(capabilityService.listEnabledCapabilities()).isEmpty();
    }

    @Test
    @DisplayName("结构校验：trim/去重/保序；空白、超长33位、非法字符均报 CAPABILITY_CODE_INVALID(501010)")
    void structuralValidation() {
        when(dictionaryService.getDictionary(anyString())).thenReturn(null);
        assertThat(capabilityService.validateAndNormalizeCodes(
                Arrays.asList(" cap_1 ", "cap-2", "cap_1", "A1_b-2")))
                .containsExactly("cap_1", "cap-2", "A1_b-2");
        assertThat(capabilityService.validateAndNormalizeCodes(null)).isEmpty();
        assertThat(capabilityService.validateAndNormalizeCodes(List.of())).isEmpty();

        List<String> invalidCodes = List.of("", "   ", "bad code", "cap@1", "a".repeat(33),
                "中文能力");
        for (String invalid : invalidCodes) {
            assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of(invalid)))
                    .isInstanceOf(AscException.class)
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                            .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID))
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("501010"));
        }
        assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(Arrays.asList("cap_1", null)))
                .isInstanceOf(AscException.class);
        // 32 位边界合法
        String len32 = "a".repeat(32);
        assertThat(capabilityService.validateAndNormalizeCodes(List.of(len32))).containsExactly(len32);
    }

    @Test
    @DisplayName("字典已配置（启用项非空）：编码必须命中启用字典项，否则 CAPABILITY_CODE_INVALID")
    void dictionaryConfiguredValidation() {
        stubItems(List.of(item("CAP_OIL", "机油保养", 1, 1),
                item("CAP_TIRE", "轮胎服务", 2, 1),
                item("CAP_OFF", "停用服务", 3, 0)));
        assertThat(capabilityService.validateAndNormalizeCodes(List.of(" CAP_OIL ", "CAP_TIRE")))
                .containsExactly("CAP_OIL", "CAP_TIRE");
        for (String notAllowed : List.of("CAP_UNKNOWN", "CAP_OFF")) {
            assertThatThrownBy(() -> capabilityService.validateAndNormalizeCodes(List.of(notAllowed)))
                    .isInstanceOf(AscException.class)
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode())
                            .isEqualTo(AscErrorCode.CAPABILITY_CODE_INVALID));
        }
    }

    @Test
    @DisplayName("字典未配置/为空/仅停用项/查询失败：仅结构校验并允许保存（不阻塞代码骨架）")
    void dictionaryUnconfiguredAllowsStructuralOnly() {
        when(dictionaryService.getDictionary(anyString())).thenReturn(null);
        assertThat(capabilityService.validateAndNormalizeCodes(List.of("cap_any"))).containsExactly("cap_any");

        stubItems(List.of());
        assertThat(capabilityService.validateAndNormalizeCodes(List.of("cap_any"))).containsExactly("cap_any");

        stubItems(List.of(item("CAP_OFF", "停用", 1, 0)));
        assertThat(capabilityService.validateAndNormalizeCodes(List.of("cap_any"))).containsExactly("cap_any");

        when(dictionaryService.getDictionary(anyString())).thenThrow(new RuntimeException("timeout"));
        assertThat(capabilityService.validateAndNormalizeCodes(List.of("cap_any"))).containsExactly("cap_any");
    }

    @Test
    @DisplayName("查询展示字典缺项以 code 原值回退并记录告警；字典未配置时全部回退 code")
    void resolveCapabilityLabelsFallback() {
        stubItems(List.of(item("CAP_OIL", "机油保养", 1, 1)));
        Map<String, String> labels = capabilityService.resolveCapabilityLabels(
                Arrays.asList("CAP_OIL", "CAP_MISSING"));
        assertThat(labels).containsEntry("CAP_OIL", "机油保养")
                .containsEntry("CAP_MISSING", "CAP_MISSING");
        assertThat(labels).hasSize(2);

        when(dictionaryService.getDictionary(anyString())).thenReturn(null);
        Map<String, String> fallback = capabilityService.resolveCapabilityLabels(List.of("CAP_X", "CAP_Y"));
        assertThat(fallback).containsEntry("CAP_X", "CAP_X").containsEntry("CAP_Y", "CAP_Y");
    }
}
