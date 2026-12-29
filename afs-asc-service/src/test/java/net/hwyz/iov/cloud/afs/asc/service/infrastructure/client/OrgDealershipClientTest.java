package net.hwyz.iov.cloud.afs.asc.service.infrastructure.client;

import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.OrgLookupResult;
import net.hwyz.iov.cloud.edd.org.api.service.OrgDealershipService;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AFS-ASC-DSN-CR-001 §6.4/§12：ORG 批量契约适配器测试（成功/缺失/fallback null/异常/字段缺失/200 分片）。
 */
class OrgDealershipClientTest {

    private OrgDealershipService feign;
    private OrgDealershipClient client;

    @BeforeEach
    void setUp() {
        feign = mock(OrgDealershipService.class);
        client = new OrgDealershipClient(feign);
    }

    private DealershipExService record(String code) {
        return DealershipExService.builder().code(code).name("门店" + code)
                .state("1").enable(true).serviceType("S,D,A").build();
    }

    @Test
    @DisplayName("成功列表：存在返回记录，缺失代码=不存在/无效（available=true）")
    void lookupSuccessAndMissing() {
        when(feign.getDealershipsByCodes(anyList())).thenReturn(List.of(record("A")));
        OrgLookupResult result = client.lookupByCodes(List.of("A", "B"));
        assertThat(result.isAvailable()).isTrue();
        assertThat(result.find("A")).isNotNull();
        assertThat(result.find("A").getName()).isEqualTo("门店A");
        assertThat(result.find("B")).isNull();
    }

    @Test
    @DisplayName("fallback null：available=false（上游故障/未知），不得解释为无门店")
    void lookupFallbackNull() {
        when(feign.getDealershipsByCodes(anyList())).thenReturn(null);
        OrgLookupResult result = client.lookupByCodes(List.of("A"));
        assertThat(result.isAvailable()).isFalse();
        assertThat(result.find("A")).isNull();
    }

    @Test
    @DisplayName("上游异常：捕获并返回 available=false，不外抛破坏 fail-safe")
    void lookupException() {
        when(feign.getDealershipsByCodes(anyList())).thenThrow(new RuntimeException("timeout"));
        OrgLookupResult result = client.lookupByCodes(List.of("A"));
        assertThat(result.isAvailable()).isFalse();
    }

    @Test
    @DisplayName("空/全空白入参：不调用 Feign，返回 available=true 空结果")
    void emptyInputNoCall() {
        assertThat(client.lookupByCodes(null).isAvailable()).isTrue();
        assertThat(client.lookupByCodes(List.of()).isAvailable()).isTrue();
        assertThat(client.lookupByCodes(List.of("  ", "")).isAvailable()).isTrue();
        verifyNoInteractions(feign);
    }

    @Test
    @DisplayName("单次上限 200 分片：201 个代码拆分为 200 + 1 两次调用并合并结果，去重入参")
    void chunkOver200() {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            codes.add("D" + i);
        }
        codes.add("D0");
        when(feign.getDealershipsByCodes(anyList())).thenAnswer(invocation -> {
            List<String> chunk = invocation.getArgument(0);
            List<DealershipExService> response = new ArrayList<>();
            for (String code : chunk) {
                response.add(record(code));
            }
            return response;
        });

        OrgLookupResult result = client.lookupByCodes(codes);
        assertThat(result.isAvailable()).isTrue();
        assertThat(result.getRecords()).hasSize(201);
        assertThat(result.find("D0")).isNotNull();
        assertThat(result.find("D200")).isNotNull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> captor = ArgumentCaptor.forClass(List.class);
        verify(feign, times(2)).getDealershipsByCodes(captor.capture());
        assertThat(captor.getAllValues().get(0)).hasSize(200);
        assertThat(captor.getAllValues().get(1)).hasSize(1);
        assertThat(captor.getAllValues().get(1)).containsExactly("D200");
    }

    @Test
    @DisplayName("任一分片失败（null/异常）即整体 unknown，避免把另一分片的缺失误判为不存在")
    void chunkFailureMarksWholeUnavailable() {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            codes.add("D" + i);
        }
        when(feign.getDealershipsByCodes(anyList()))
                .thenReturn(List.of(record("D0")))
                .thenReturn(null);
        OrgLookupResult result = client.lookupByCodes(codes);
        assertThat(result.isAvailable()).isFalse();
        assertThat(result.getRecords()).isEmpty();
    }

    @Test
    @DisplayName("单查支持场景：异常安全返回 null")
    void getByCodeSupport() {
        when(feign.getByCode("A")).thenReturn(record("A"));
        assertThat(client.getByCode(" A ").getName()).isEqualTo("门店A");
        when(feign.getByCode("NONE")).thenReturn(null);
        assertThat(client.getByCode("NONE")).isNull();
        when(feign.getByCode("ERR")).thenThrow(new RuntimeException("down"));
        assertThat(client.getByCode("ERR")).isNull();
        assertThat(client.getByCode(" ")).isNull();
        verify(feign, never()).getByCode(" ");
    }
}
