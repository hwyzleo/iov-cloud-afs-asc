package net.hwyz.iov.cloud.afs.asc.service.application.service;

import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.AuthorizationStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkAppVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCreateVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkMptVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkPauseVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkQueryVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkResumeVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkUpdateVo;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.OrgLookupResult;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.client.OrgDealershipClient;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.mapper.ServiceNetworkCapabilityMapper;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.mapper.ServiceNetworkMapper;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkCapabilityPo;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkPo;
import net.hwyz.iov.cloud.afs.asc.service.application.config.ServiceNetworkCapabilityProperties;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AFS-ASC-DSN-CR-001 §6.1/§12：ServiceNetworkAppService 业务规则、乐观锁、状态机与移动端/内部契约单元测试。
 */
class ServiceNetworkAppServiceTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final String CODE = "SHAS01";

    private ServiceNetworkMapper networkMapper;
    private ServiceNetworkCapabilityMapper capabilityMapper;
    private OrgDealershipClient orgDealershipClient;
    private ServiceNetworkCapabilityProperties capabilityProperties;
    private ServiceNetworkAppService service;

    @BeforeEach
    void setUp() {
        networkMapper = mock(ServiceNetworkMapper.class);
        capabilityMapper = mock(ServiceNetworkCapabilityMapper.class);
        orgDealershipClient = mock(OrgDealershipClient.class);
        // 默认使用显式空能力清单（仅结构校验），能力校验/接口测试内按需覆盖配置
        capabilityProperties = new ServiceNetworkCapabilityProperties();
        capabilityProperties.setCapabilities(new ArrayList<>());
        Clock fixed = Clock.fixed(LocalDateTime.of(2026, 12, 29, 10, 0)
                .atZone(SHANGHAI).toInstant(), ZoneOffset.UTC);
        ServiceNetworkStatusEvaluator evaluator = new ServiceNetworkStatusEvaluator(fixed);
        CapabilityConfigService capabilityService = new CapabilityConfigService(capabilityProperties);
        service = new ServiceNetworkAppService(networkMapper, capabilityMapper, orgDealershipClient,
                evaluator, capabilityService);
    }

    private DealershipExService record(String code, String state, boolean enable, String serviceType,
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

    private DealershipExService validRecord(String code) {
        return record(code, "1", true, "S,D,A", "09:00-18:00");
    }

    private DealershipExService recordAt(String code, String lon, String lat) {
        return recordAt(code, "1", true, "S,D,A", "09:00-18:00", lon, lat);
    }

    private DealershipExService recordAt(String code, String state, boolean enable, String serviceType,
                                         String businessHours, String lon, String lat) {
        return DealershipExService.builder()
                .code(code)
                .name("门店" + code)
                .shortName("简称" + code)
                .state(state)
                .enable(enable)
                .serviceType(serviceType)
                .businessHours(businessHours)
                .address("上海市浦东新区某路1号")
                .lon(lon)
                .lat(lat)
                .provinceCode("310000")
                .cityCode("310100")
                .countyCode("310105")
                .build();
    }

    private OrgLookupResult orgSuccess(DealershipExService... records) {
        Map<String, DealershipExService> map = new LinkedHashMap<>();
        for (DealershipExService r : records) {
            map.put(r.getCode(), r);
        }
        return OrgLookupResult.available(map);
    }

    private ServiceNetworkPo.ServiceNetworkPoBuilder<?, ?> poBuilder(String code) {
        return ServiceNetworkPo.builder()
                .id(1L)
                .dealershipCode(code)
                .authorizationStatus("AUTHORIZED")
                .authorizationStartDate(LocalDate.of(2026, 12, 1))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .displayStatus("SHOW")
                .acceptStatus("ACCEPTING")
                .rowVersion(1)
                .rowValid(true);
    }

    private ServiceNetworkCapabilityPo capPo(Long networkId, String code) {
        return ServiceNetworkCapabilityPo.builder().id(1L).networkId(networkId).capabilityCode(code)
                .rowValid(true).rowVersion(1).build();
    }

    private void stubInsertNetwork(Long id) {
        when(networkMapper.insert(any(ServiceNetworkPo.class))).thenAnswer(invocation -> {
            ServiceNetworkPo po = invocation.getArgument(0);
            po.setId(id);
            return 1;
        });
        when(capabilityMapper.insert(any(ServiceNetworkCapabilityPo.class))).thenReturn(1);
    }

    private ServiceNetworkCreateVo createRequest(List<String> capabilities) {
        return ServiceNetworkCreateVo.builder()
                .dealershipCode(" SHAS01 ")
                .capabilityCodes(capabilities)
                .build();
    }

    private void assertAscError(Throwable throwable, AscErrorCode expected) {
        assertThat(throwable).isInstanceOf(AscException.class);
        AscException ex = (AscException) throwable;
        assertThat(ex.getErrorCode()).isEqualTo(expected);
        assertThat(ex.getErrorCode().getCode()).isEqualTo(expected.getCode());
    }

    // ==================== 建档 ====================

    @Test
    @DisplayName("建档成功：默认 UNAUTHORIZED/HIDDEN/UNAVAILABLE，能力 trim 去重，主表+能力同事务保存")
    void createSuccessDefaults() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        stubInsertNetwork(11L);
        when(capabilityMapper.deleteByNetworkId(11L)).thenReturn(0);

        ServiceNetworkMptVo vo = service.create(createRequest(List.of(" cap_1 ", "cap_1", "cap_2")));

        assertThat(vo.getDealershipCode()).isEqualTo("SHAS01");
        assertThat(vo.getAuthorizationStatus()).isEqualTo(AuthorizationStatus.UNAUTHORIZED);
        assertThat(vo.getDisplayStatus()).isEqualTo(DisplayStatus.HIDDEN);
        assertThat(vo.getAcceptStatus()).isEqualTo(AcceptStatus.UNAVAILABLE);
        assertThat(vo.getRowVersion()).isEqualTo(1);
        assertThat(vo.getCapabilityCodes()).containsExactly("cap_1", "cap_2");
        assertThat(vo.getBaseInfo()).isNotNull();
        assertThat(vo.getBaseInfo().getCode()).isEqualTo("SHAS01");
        assertThat(vo.getBaseUnavailable()).isFalse();
        assertThat(vo.getEffectiveVisible()).isFalse();
        assertThat(vo.getCanAcceptOrder()).isFalse();
        assertThat(vo.getCanInitiateBooking()).isFalse();
        assertThat(vo.getDisplayLabel()).isNull();
        assertThat(vo.getUnknownReason()).isNull();

        ArgumentCaptor<ServiceNetworkPo> captor = ArgumentCaptor.forClass(ServiceNetworkPo.class);
        verify(networkMapper).insert(captor.capture());
        assertThat(captor.getValue().getDealershipCode()).isEqualTo("SHAS01");
        assertThat(captor.getValue().getAcceptStatus()).isEqualTo("UNAVAILABLE");
        assertThat(captor.getValue().getRowVersion()).isEqualTo(1);
        assertThat(captor.getValue().getRowValid()).isTrue();
        verify(capabilityMapper).deleteByNetworkId(11L);
        verify(capabilityMapper, times(2)).insert(any(ServiceNetworkCapabilityPo.class));
    }

    @Test
    @DisplayName("建档：重复门店代码 -> SERVICE_NETWORK_DUPLICATE(501002)，不查询 ORG")
    void createDuplicate() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(1L);
        assertThatThrownBy(() -> service.create(createRequest(List.of())))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_DUPLICATE));
        verifyNoInteractions(orgDealershipClient);
        verify(networkMapper, never()).insert(any(ServiceNetworkPo.class));
    }

    @Test
    @DisplayName("建档：ORG 上游故障（fallback null/异常）-> DEALERSHIP_BASE_UNAVAILABLE(501005)，不误报不存在")
    void createOrgUnavailable() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(OrgLookupResult.unavailable());
        assertThatThrownBy(() -> service.create(createRequest(List.of())))
                .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE));
        verify(networkMapper, never()).insert(any(ServiceNetworkPo.class));
    }

    @Test
    @DisplayName("建档：ORG 成功列表缺失/记录无效 -> DEALERSHIP_BASE_NOT_FOUND(501003)")
    void createOrgNotFound() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(OrgLookupResult.available(Map.of()));
        assertThatThrownBy(() -> service.create(createRequest(List.of())))
                .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_NOT_FOUND));
    }

    @Test
    @DisplayName("建档：ORG 字段缺失/非法枚举 -> DEALERSHIP_BASE_UNAVAILABLE(501005) 未知，不当作不合规/不存在")
    void createOrgFieldMalformed() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
        DealershipExService broken = DealershipExService.builder()
                .code("SHAS01").state(null).enable(true).serviceType("A").build();
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(broken));
        assertThatThrownBy(() -> service.create(createRequest(List.of())))
                .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE));
    }

    @Test
    @DisplayName("建档：基础前置不满足（停用/永久停业/临时停业/非营业/serviceType 不含 A）-> DEALERSHIP_BASE_INELIGIBLE(501004)")
    void createOrgIneligible() {
        DealershipExService[] ineligible = new DealershipExService[]{
                record("SHAS01", "1", false, "S,D,A", "09:00-18:00"),
                record("SHAS01", "5", false, "S,D,A", "09:00-18:00"),
                record("SHAS01", "0", true, "S,D,A", "09:00-18:00"),
                record("SHAS01", "2", true, "S,D,A", "09:00-18:00"),
                record("SHAS01", "3", true, "S,D,A", "09:00-18:00"),
                record("SHAS01", "4", true, "S,D,A", "09:00-18:00"),
                record("SHAS01", "1", true, "S,D", "09:00-18:00")};
        for (DealershipExService record : ineligible) {
            when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
            when(orgDealershipClient.lookupByCodes(List.of("SHAS01"))).thenReturn(orgSuccess(record));
            assertThatThrownBy(() -> service.create(createRequest(List.of())))
                    .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_INELIGIBLE));
        }
        verify(networkMapper, never()).insert(any(ServiceNetworkPo.class));
    }

    @Test
    @DisplayName("建档/修改授权有效期校验：AUTHORIZED 起止必填、end>=start、非 AUTHORIZED 不得只填一端")
    void authorizationPeriodValidation() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));

        ServiceNetworkCreateVo missingDates = createRequest(List.of());
        missingDates.setAuthorizationStatus("AUTHORIZED");
        assertThatThrownBy(() -> service.create(missingDates))
                .satisfies(e -> assertAscError(e, AscErrorCode.AUTHORIZATION_PERIOD_INVALID));

        ServiceNetworkCreateVo endBeforeStart = createRequest(List.of());
        endBeforeStart.setAuthorizationStatus("AUTHORIZED");
        endBeforeStart.setAuthorizationStartDate(LocalDate.of(2026, 12, 10));
        endBeforeStart.setAuthorizationEndDate(LocalDate.of(2026, 12, 9));
        assertThatThrownBy(() -> service.create(endBeforeStart))
                .satisfies(e -> assertAscError(e, AscErrorCode.AUTHORIZATION_PERIOD_INVALID));

        ServiceNetworkCreateVo partialDate = createRequest(List.of());
        partialDate.setAuthorizationStatus("UNAUTHORIZED");
        partialDate.setAuthorizationStartDate(LocalDate.of(2026, 12, 10));
        assertThatThrownBy(() -> service.create(partialDate))
                .satisfies(e -> assertAscError(e, AscErrorCode.AUTHORIZATION_PERIOD_INVALID));

        // 起止同日合法（含结束当日），SHOW + UNAVAILABLE -> 可见但暂不接单
        stubInsertNetwork(12L);
        when(capabilityMapper.deleteByNetworkId(12L)).thenReturn(0);
        ServiceNetworkCreateVo valid = createRequest(List.of());
        valid.setAuthorizationStatus("AUTHORIZED");
        valid.setAuthorizationStartDate(LocalDate.of(2026, 12, 29));
        valid.setAuthorizationEndDate(LocalDate.of(2026, 12, 29));
        valid.setDisplayStatus("SHOW");
        ServiceNetworkMptVo vo = service.create(valid);
        assertThat(vo.getAuthorizationStatus()).isEqualTo(AuthorizationStatus.AUTHORIZED);
        assertThat(vo.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.VALID);
        assertThat(vo.getEffectiveVisible()).isTrue();
        assertThat(vo.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);
    }

    @Test
    @DisplayName("建档：能力编码结构非法/配置启用项未命中 -> CAPABILITY_CODE_INVALID(501010)；空配置仅结构校验放行")
    void createCapabilityValidation() {
        when(networkMapper.countByDealershipCodeIncludingInvalid("SHAS01")).thenReturn(0L);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));

        assertThatThrownBy(() -> service.create(createRequest(List.of("bad code"))))
                .satisfies(e -> assertAscError(e, AscErrorCode.CAPABILITY_CODE_INVALID));

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", "CAP_OK");
        item.put("label", "可用能力");
        item.put("sort", 1);
        item.put("enabled", true);
        capabilityProperties.setCapabilities(List.of(item));
        assertThatThrownBy(() -> service.create(createRequest(List.of("CAP_NOT_IN_CONFIG"))))
                .satisfies(e -> assertAscError(e, AscErrorCode.CAPABILITY_CODE_INVALID));

        stubInsertNetwork(13L);
        when(capabilityMapper.deleteByNetworkId(13L)).thenReturn(0);
        ServiceNetworkMptVo vo = service.create(createRequest(List.of("CAP_OK")));
        assertThat(vo.getCapabilityCodes()).containsExactly("CAP_OK");

        // 未提供配置（null）时使用代码默认 10 项：默认编码通过、未知编码拒绝
        capabilityProperties.setCapabilities(null);
        assertThat(service.listCapabilities()).hasSize(10);
        assertThatThrownBy(() -> service.create(createRequest(List.of("CAP_NOT_IN_CONFIG"))))
                .satisfies(e -> assertAscError(e, AscErrorCode.CAPABILITY_CODE_INVALID));
        stubInsertNetwork(14L);
        when(capabilityMapper.deleteByNetworkId(14L)).thenReturn(0);
        ServiceNetworkMptVo defaultVo = service.create(createRequest(List.of("MAINTENANCE")));
        assertThat(defaultVo.getCapabilityCodes()).containsExactly("MAINTENANCE");
    }

    @Test
    @DisplayName("建档：不接受基础资料字段（请求 VO 仅售后专属字段，未知基础字段被忽略）")
    void createIgnoresBaseFields() throws Exception {
        for (String field : List.of("name", "address", "state", "enable", "serviceType", "rowValid")) {
            assertThat(ServiceNetworkCreateVo.class.getDeclaredFields())
                    .extracting(java.lang.reflect.Field::getName).doesNotContain(field);
        }
        assertThat(ServiceNetworkUpdateVo.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("dealershipCode", "name", "address", "state", "enable", "serviceType");
    }

    // ==================== 修改 ====================

    @Test
    @DisplayName("修改成功：row_version+1 并返回最新档案；能力整集合替换；授权有效期与状态生效")
    void updateSuccess() {
        ServiceNetworkPo existing = ServiceNetworkPo.builder().id(1L).dealershipCode("SHAS01")
                .authorizationStatus("UNAUTHORIZED").displayStatus("HIDDEN").acceptStatus("UNAVAILABLE")
                .rowVersion(1).rowValid(true).build();
        ServiceNetworkPo latest = ServiceNetworkPo.builder().id(1L).dealershipCode("SHAS01")
                .authorizationStatus("AUTHORIZED")
                .authorizationStartDate(LocalDate.of(2026, 12, 29))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .displayStatus("SHOW").acceptStatus("UNAVAILABLE").rowVersion(2).rowValid(true).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing, latest);
        when(networkMapper.updateArchiveWithVersion(any(ServiceNetworkPo.class), eq(1))).thenReturn(1);
        when(capabilityMapper.deleteByNetworkId(1L)).thenReturn(1);
        when(capabilityMapper.insert(any(ServiceNetworkCapabilityPo.class))).thenReturn(1);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));

        ServiceNetworkUpdateVo request = ServiceNetworkUpdateVo.builder()
                .authorizationStatus("AUTHORIZED")
                .authorizationStartDate(LocalDate.of(2026, 12, 29))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .displayStatus("SHOW")
                .capabilityCodes(List.of("cap_1", "cap_2"))
                .rowVersion(1)
                .build();
        ServiceNetworkMptVo vo = service.update(" SHAS01 ", request);

        assertThat(vo.getRowVersion()).isEqualTo(2);
        assertThat(vo.getAuthorizationStatus()).isEqualTo(AuthorizationStatus.AUTHORIZED);
        assertThat(vo.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.VALID);
        assertThat(vo.getDisplayStatus()).isEqualTo(DisplayStatus.SHOW);
        assertThat(vo.getCapabilityCodes()).containsExactly("cap_1", "cap_2");
        assertThat(vo.getEffectiveVisible()).isTrue();
        assertThat(vo.getCanAcceptOrder()).isFalse();
        assertThat(vo.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);

        ArgumentCaptor<ServiceNetworkPo> updateCaptor = ArgumentCaptor.forClass(ServiceNetworkPo.class);
        verify(networkMapper).updateArchiveWithVersion(updateCaptor.capture(), eq(1));
        ServiceNetworkPo updated = updateCaptor.getValue();
        assertThat(updated.getId()).isEqualTo(1L);
        assertThat(updated.getAuthorizationStatus()).isEqualTo("AUTHORIZED");
        assertThat(updated.getAuthorizationStartDate()).isEqualTo(LocalDate.of(2026, 12, 29));
        assertThat(updated.getAuthorizationEndDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(updated.getDisplayStatus()).isEqualTo("SHOW");
        assertThat(updated.getAuthorizationGrantedAt()).isNotNull();
        verify(capabilityMapper).deleteByNetworkId(1L);
        verify(capabilityMapper, times(2)).insert(any(ServiceNetworkCapabilityPo.class));
    }

    @Test
    @DisplayName("修改：rowVersion 缺失/非法 -> 100001 参数校验拒绝，不做无锁更新")
    void updateRejectsMissingRowVersion() {
        for (Integer invalid : new Integer[]{null, 0, -1}) {
            ServiceNetworkUpdateVo request = ServiceNetworkUpdateVo.builder()
                    .authorizationStatus("UNAUTHORIZED").displayStatus("HIDDEN").rowVersion(invalid).build();
            assertThatThrownBy(() -> service.update("SHAS01", request))
                    .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("100001"));
        }
        verify(networkMapper, never()).updateArchiveWithVersion(any(), any());
        verify(networkMapper, never()).selectActiveByDealershipCode(anyString());
    }

    @Test
    @DisplayName("修改：版本不一致/更新影响 0 行 -> ROW_VERSION_CONFLICT(501009)")
    void updateRowVersionConflict() {
        ServiceNetworkPo existing = poBuilder("SHAS01").rowVersion(2).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
        ServiceNetworkUpdateVo stale = ServiceNetworkUpdateVo.builder()
                .authorizationStatus("AUTHORIZED")
                .authorizationStartDate(LocalDate.of(2026, 12, 1))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .displayStatus("SHOW").rowVersion(1).build();
        assertThatThrownBy(() -> service.update("SHAS01", stale))
                .satisfies(e -> assertAscError(e, AscErrorCode.ROW_VERSION_CONFLICT));
        verify(networkMapper, never()).updateArchiveWithVersion(any(), any());

        ServiceNetworkPo matching = poBuilder("SHAS01").rowVersion(1).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(matching);
        when(networkMapper.updateArchiveWithVersion(any(ServiceNetworkPo.class), eq(1))).thenReturn(0);
        ServiceNetworkUpdateVo request = ServiceNetworkUpdateVo.builder()
                .authorizationStatus("AUTHORIZED")
                .authorizationStartDate(LocalDate.of(2026, 12, 1))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .displayStatus("SHOW").rowVersion(1).build();
        assertThatThrownBy(() -> service.update("SHAS01", request))
                .satisfies(e -> assertAscError(e, AscErrorCode.ROW_VERSION_CONFLICT));
    }

    @Test
    @DisplayName("修改：授权有效期非法 -> AUTHORIZATION_PERIOD_INVALID(501006)")
    void updateAuthorizationPeriodInvalid() {
        ServiceNetworkPo existing = poBuilder("SHAS01").authorizationStatus("UNAUTHORIZED").build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
        ServiceNetworkUpdateVo request = ServiceNetworkUpdateVo.builder()
                .authorizationStatus("AUTHORIZED").displayStatus("SHOW").rowVersion(1).build();
        assertThatThrownBy(() -> service.update("SHAS01", request))
                .satisfies(e -> assertAscError(e, AscErrorCode.AUTHORIZATION_PERIOD_INVALID));
        verify(networkMapper, never()).updateArchiveWithVersion(any(), any());
    }

    // ==================== 暂停 / 恢复 ====================

    @Test
    @DisplayName("暂停成功：仅 ACCEPTING -> PAUSED，pauseReason 必填、服务端默认暂停时间，row_version+1 返回最新")
    void pauseSuccess() {
        ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus("ACCEPTING").rowVersion(1).build();
        LocalDateTime pauseStart = LocalDateTime.of(2026, 12, 29, 10, 0);
        ServiceNetworkPo latest = poBuilder("SHAS01").acceptStatus("PAUSED").pauseReason("设备检修")
                .pauseStartTime(pauseStart).rowVersion(2).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing, latest);
        when(networkMapper.pauseAcceptWithVersion(eq(1L), eq("设备检修"), any(LocalDateTime.class),
                eq("system"), any(java.util.Date.class), eq(1))).thenReturn(1);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkId(1L)).thenReturn(List.of(capPo(1L, "cap_1")));

        ServiceNetworkMptVo vo = service.pause("SHAS01",
                ServiceNetworkPauseVo.builder().pauseReason("  设备检修 ").rowVersion(1).build());

        assertThat(vo.getAcceptStatus()).isEqualTo(AcceptStatus.PAUSED);
        assertThat(vo.getPauseReason()).isEqualTo("设备检修");
        assertThat(vo.getPauseStartTime()).isEqualTo(pauseStart);
        assertThat(vo.getRowVersion()).isEqualTo(2);
        assertThat(vo.getEffectiveVisible()).isTrue();
        assertThat(vo.getCanAcceptOrder()).isFalse();
        assertThat(vo.getCanInitiateBooking()).isFalse();
        assertThat(vo.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);

        ArgumentCaptor<LocalDateTime> startCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(networkMapper).pauseAcceptWithVersion(eq(1L), eq("设备检修"), startCaptor.capture(),
                eq("system"), any(java.util.Date.class), eq(1));
        assertThat(startCaptor.getValue()).isNotNull();
    }

    @Test
    @DisplayName("暂停：pauseReason 缺失/空白/超过255 -> PAUSE_REASON_REQUIRED(501007)")
    void pauseReasonValidation() {
        ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus("ACCEPTING").rowVersion(1).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
        List<String> invalidReasons = new ArrayList<>();
        invalidReasons.add(null);
        invalidReasons.add("   ");
        invalidReasons.add("x".repeat(256));
        for (String reason : invalidReasons) {
            assertThatThrownBy(() -> service.pause("SHAS01",
                    ServiceNetworkPauseVo.builder().pauseReason(reason).rowVersion(1).build()))
                    .satisfies(e -> assertAscError(e, AscErrorCode.PAUSE_REASON_REQUIRED));
        }
        verify(networkMapper, never()).pauseAcceptWithVersion(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("暂停：rowVersion 缺失 -> 100001；版本不一致 -> ROW_VERSION_CONFLICT(501009)")
    void pauseRowVersionChecks() {
        assertThatThrownBy(() -> service.pause("SHAS01",
                ServiceNetworkPauseVo.builder().pauseReason("原因").rowVersion(null).build()))
                .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("100001"));

        ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus("ACCEPTING").rowVersion(2).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
        assertThatThrownBy(() -> service.pause("SHAS01",
                ServiceNetworkPauseVo.builder().pauseReason("原因").rowVersion(1).build()))
                .satisfies(e -> assertAscError(e, AscErrorCode.ROW_VERSION_CONFLICT));
        verify(networkMapper, never()).pauseAcceptWithVersion(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("暂停：仅 ACCEPTING 可暂停，PAUSED/UNAVAILABLE/未知 -> ACCEPT_STATUS_TRANSITION_INVALID(501008)")
    void pauseInvalidTransition() {
        for (String status : new String[]{"PAUSED", "UNAVAILABLE", "UNKNOWN"}) {
            ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus(status).rowVersion(1).build();
            when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
            assertThatThrownBy(() -> service.pause("SHAS01",
                    ServiceNetworkPauseVo.builder().pauseReason("原因").rowVersion(1).build()))
                    .satisfies(e -> assertAscError(e, AscErrorCode.ACCEPT_STATUS_TRANSITION_INVALID));
        }
        verify(networkMapper, never()).pauseAcceptWithVersion(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("暂停：显式 pauseStartTime 透传")
    void pauseUsesProvidedStartTime() {
        ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus("ACCEPTING").rowVersion(1).build();
        LocalDateTime provided = LocalDateTime.of(2026, 12, 20, 8, 30);
        ServiceNetworkPo latest = poBuilder("SHAS01").acceptStatus("PAUSED").pauseReason("停电")
                .pauseStartTime(provided).rowVersion(2).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing, latest);
        when(networkMapper.pauseAcceptWithVersion(eq(1L), eq("停电"), eq(provided), eq("system"),
                any(java.util.Date.class), eq(1))).thenReturn(1);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkId(1L)).thenReturn(List.of());
        ServiceNetworkMptVo vo = service.pause("SHAS01",
                ServiceNetworkPauseVo.builder().pauseReason("停电").rowVersion(1).pauseStartTime(provided).build());
        assertThat(vo.getPauseStartTime()).isEqualTo(provided);
        verify(networkMapper).pauseAcceptWithVersion(eq(1L), eq("停电"), eq(provided), eq("system"),
                any(java.util.Date.class), eq(1));
    }

    @Test
    @DisplayName("恢复成功：PAUSED -> ACCEPTING，清空暂停原因/时间，row_version+1 返回最新")
    void resumeSuccess() {
        ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus("PAUSED").pauseReason("设备检修")
                .pauseStartTime(LocalDateTime.of(2026, 12, 20, 8, 0)).rowVersion(1).build();
        ServiceNetworkPo latest = poBuilder("SHAS01").acceptStatus("ACCEPTING").pauseReason(null)
                .pauseStartTime(null).rowVersion(2).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing, latest);
        when(networkMapper.resumeAcceptWithVersion(eq(1L), eq("system"), any(java.util.Date.class), eq(1)))
                .thenReturn(1);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkId(1L)).thenReturn(List.of());

        ServiceNetworkMptVo vo = service.resume("SHAS01",
                ServiceNetworkResumeVo.builder().rowVersion(1).build());

        assertThat(vo.getAcceptStatus()).isEqualTo(AcceptStatus.ACCEPTING);
        assertThat(vo.getPauseReason()).isNull();
        assertThat(vo.getPauseStartTime()).isNull();
        assertThat(vo.getRowVersion()).isEqualTo(2);
        assertThat(vo.getCanAcceptOrder()).isTrue();
        assertThat(vo.getCanInitiateBooking()).isTrue();
        assertThat(vo.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);
        verify(networkMapper).resumeAcceptWithVersion(eq(1L), eq("system"), any(java.util.Date.class), eq(1));
    }

    @Test
    @DisplayName("恢复：仅 PAUSED/UNAVAILABLE 可恢复，ACCEPTING/未知 -> ACCEPT_STATUS_TRANSITION_INVALID(501008)")
    void resumeInvalidTransition() {
        for (String status : new String[]{"ACCEPTING", "UNKNOWN"}) {
            ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus(status).rowVersion(1).build();
            when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
            assertThatThrownBy(() -> service.resume("SHAS01",
                    ServiceNetworkResumeVo.builder().rowVersion(1).build()))
                    .satisfies(e -> assertAscError(e, AscErrorCode.ACCEPT_STATUS_TRANSITION_INVALID));
        }
        verify(networkMapper, never()).resumeAcceptWithVersion(any(), any(), any(), any());
    }

    @Test
    @DisplayName("恢复：rowVersion 缺失 -> 100001；版本冲突/影响 0 行 -> 501009")
    void resumeRowVersionChecks() {
        assertThatThrownBy(() -> service.resume("SHAS01", ServiceNetworkResumeVo.builder().build()))
                .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("100001"));
        ServiceNetworkPo existing = poBuilder("SHAS01").acceptStatus("PAUSED").rowVersion(2).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(existing);
        assertThatThrownBy(() -> service.resume("SHAS01",
                ServiceNetworkResumeVo.builder().rowVersion(1).build()))
                .satisfies(e -> assertAscError(e, AscErrorCode.ROW_VERSION_CONFLICT));

        ServiceNetworkPo matching = poBuilder("SHAS01").acceptStatus("UNAVAILABLE").rowVersion(1).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(matching);
        when(networkMapper.resumeAcceptWithVersion(eq(1L), eq("system"), any(java.util.Date.class), eq(1)))
                .thenReturn(0);
        assertThatThrownBy(() -> service.resume("SHAS01",
                ServiceNetworkResumeVo.builder().rowVersion(1).build()))
                .satisfies(e -> assertAscError(e, AscErrorCode.ROW_VERSION_CONFLICT));
    }

    // ==================== 列表 / 详情 / 移动端 / 内部契约 ====================

    @Test
    @DisplayName("MPT 列表：非法筛选枚举拒绝（100001）；合法筛选条件透传并标注 ORG 不可用")
    void listInvalidFilterAndOrgUnavailable() {
        ServiceNetworkQueryVo invalid = ServiceNetworkQueryVo.builder().authorizationStatus("BAD").build();
        assertThatThrownBy(() -> service.list(invalid))
                .satisfies(e -> assertThat(((AscException) e).getErrorCode().getCode()).isEqualTo("100001"));
        verify(networkMapper, never()).selectList(any());

        ServiceNetworkPo po = poBuilder("SHAS01").build();
        when(networkMapper.selectList(any())).thenReturn(List.of(po));
        when(capabilityMapper.selectActiveByNetworkIds(anyCollection())).thenReturn(List.of());
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01"))).thenReturn(OrgLookupResult.unavailable());
        List<ServiceNetworkMptVo> vos = service.list(ServiceNetworkQueryVo.builder()
                .dealershipCode(" SHAS01 ").authorizationStatus("AUTHORIZED").displayStatus("SHOW")
                .acceptStatus("ACCEPTING").build());
        assertThat(vos).hasSize(1);
        ServiceNetworkMptVo vo = vos.get(0);
        assertThat(vo.getBaseInfo()).isNull();
        assertThat(vo.getBaseUnavailable()).isTrue();
        assertThat(vo.getEffectiveVisible()).isFalse();
        assertThat(vo.getCanAcceptOrder()).isFalse();
        assertThat(vo.getUnknownReason()).contains("ORG 上游不可用");
    }

    @Test
    @DisplayName("MPT 详情：档案不存在 -> SERVICE_NETWORK_NOT_FOUND(501001)")
    void detailNotFound() {
        when(networkMapper.selectActiveByDealershipCode("NONE")).thenReturn(null);
        assertThatThrownBy(() -> service.getDetail("NONE"))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_NOT_FOUND));
    }

    @Test
    @DisplayName("Mobile 列表：仅返回 effectiveVisible=true 网点，不返回暂停原因，排除缺失/隐藏/授权失效；ORG 故障显式报不可用")
    void mobileListVisibleOnly() {
        ServiceNetworkPo p1 = poBuilder("SHAS01").id(1L).build();
        ServiceNetworkPo p2 = poBuilder("SHAS02").id(2L).acceptStatus("PAUSED").pauseReason("设备检修").build();
        ServiceNetworkPo p3 = poBuilder("SHAS03").id(3L).build();
        ServiceNetworkPo p4 = poBuilder("SHAS04").id(4L).displayStatus("HIDDEN").build();
        ServiceNetworkPo p5 = poBuilder("SHAS05").id(5L).build();
        when(networkMapper.selectList(any())).thenReturn(List.of(p1, p2, p3, p4, p5));
        when(orgDealershipClient.lookupByCodes(anyCollection())).thenReturn(orgSuccess(
                validRecord("SHAS01"),
                validRecord("SHAS02"),
                validRecord("SHAS04"),
                record("SHAS05", "1", true, "S,D,A", null)));
        when(capabilityMapper.selectActiveByNetworkIds(anyCollection()))
                .thenReturn(List.of(capPo(1L, "cap_1"), capPo(2L, "cap_2")));

        List<ServiceNetworkAppVo> result = service.listVisibleForMobile();

        assertThat(result).extracting(ServiceNetworkAppVo::getDealershipCode)
                .containsExactly("SHAS01", "SHAS02", "SHAS05");
        ServiceNetworkAppVo first = result.get(0);
        assertThat(first.getName()).isEqualTo("门店SHAS01");
        assertThat(first.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);
        assertThat(first.getCanAcceptOrder()).isTrue();
        assertThat(first.getCapabilityCodes()).containsExactly("cap_1");
        assertThat(first.getEffectiveVisible()).isTrue();
        ServiceNetworkAppVo second = result.get(1);
        assertThat(second.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);
        assertThat(second.getCanAcceptOrder()).isFalse();
        assertThat(second.getCanInitiateBooking()).isFalse();
        ServiceNetworkAppVo third = result.get(2);
        assertThat(third.getDisplayLabel()).isEqualTo(DisplayLabel.UNKNOWN);
        assertThat(result).allSatisfy(vo -> assertThat(vo.getDistanceMeters()).isNull());
        // 移动端 VO 不包含暂停原因等后台内部字段
        assertThat(ServiceNetworkAppVo.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName).doesNotContain("pauseReason", "pauseStartTime");
    }

    @Test
    @DisplayName("Mobile 无定位兼容：不触发半径过滤/重排，按既有查询顺序返回全部可见且 distanceMeters=null")
    void mobileNoLocationKeepsLegacyOrderAndNullDistance() {
        ServiceNetworkPo firstByLegacyQuery = poBuilder("SHAS03").id(3L).build();
        ServiceNetworkPo secondByLegacyQuery = poBuilder("SHAS01").id(1L).build();
        when(networkMapper.selectList(any())).thenReturn(List.of(firstByLegacyQuery, secondByLegacyQuery));
        when(orgDealershipClient.lookupByCodes(anyCollection()))
                .thenReturn(orgSuccess(validRecord("SHAS03"), validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkIds(anyCollection())).thenReturn(List.of());

        List<ServiceNetworkAppVo> noArg = service.listVisibleForMobile();
        List<ServiceNetworkAppVo> blankArgs = service.listVisibleForMobile("", "  ", null);

        for (List<ServiceNetworkAppVo> result : List.of(noArg, blankArgs)) {
            assertThat(result).extracting(ServiceNetworkAppVo::getDealershipCode)
                    .containsExactly("SHAS03", "SHAS01");
            assertThat(result).allSatisfy(vo -> {
                assertThat(vo.getEffectiveVisible()).isTrue();
                assertThat(vo.getDistanceMeters()).isNull();
            });
        }
    }

    @Test
    @DisplayName("Mobile 附近查询参数矩阵非法 -> 501011，不访问数据库与 ORG")
    void mobileNearbyInvalidParamsRejectedBeforeQuery() {
        String[][] invalidCases = new String[][]{
                {"121.473962", null, null},
                {null, "31.234567", null},
                {"121.473962", "", null},
                {"", "31.234567", null},
                {"abc", "31.234567", null},
                {"121.473962", "not-a-number", null},
                {"NaN", "31.234567", null},
                {"Infinity", "31.234567", null},
                {"1e2", "31.234567", null},
                {"180.0001", "31.234567", null},
                {"-180.0001", "31.234567", null},
                {"121.473962", "90.0001", null},
                {"121.473962", "-90.0001", null},
                {"121.473962", "31.234567", "99"},
                {"121.473962", "31.234567", "50001"},
                {"121.473962", "31.234567", "5000.0"},
                {"121.473962", "31.234567", "-5000"},
                {"121.473962", "31.234567", "abc"},
                {"121.473962", "31.234567", ""},
                {"121.473962", "31.234567", "  "},
                {null, null, "5000"},
                {"", "", "5000"},
                {"121.473962", null, "5000"},
                {"121.473962", "31.234567", "99999999999999999999"}
        };
        for (String[] args : invalidCases) {
            assertThatThrownBy(() -> service.listVisibleForMobile(args[0], args[1], args[2]))
                    .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_INVALID_QUERY_PARAM));
        }
        verifyNoInteractions(networkMapper, orgDealershipClient);
    }

    @Test
    @DisplayName("Mobile 带定位：过滤半径/坐标缺失非法排除、WGS84 取整米、distance ASC + dealershipCode ASC、PAUSED/UNAVAILABLE 保留派生字段")
    void mobileNearbyFilterSortDistanceAndKeepPausedUnavailable() {
        ServiceNetworkPo p0 = poBuilder("EQ00").id(1L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo p1 = poBuilder("EQ05").id(2L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo p2 = poBuilder("EQ06").id(3L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo p3 = poBuilder("EQ07P").id(4L).acceptStatus("PAUSED").build();
        ServiceNetworkPo p4 = poBuilder("EQ08U").id(5L).acceptStatus("UNAVAILABLE").build();
        ServiceNetworkPo p5 = poBuilder("EQ10").id(6L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo far = poBuilder("FAR1").id(7L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo noLon = poBuilder("NOLON").id(8L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo badLon = poBuilder("BADLON").id(9L).acceptStatus("ACCEPTING").build();
        ServiceNetworkPo outOfRange = poBuilder("OOR01").id(10L).acceptStatus("ACCEPTING").build();
        List<ServiceNetworkPo> archives = List.of(
                far, badLon, p5, p0, p4, p2, noLon, p1, outOfRange, p3);
        when(networkMapper.selectList(any())).thenReturn(archives);
        when(orgDealershipClient.lookupByCodes(anyCollection())).thenReturn(orgSuccess(
                recordAt("EQ00", "121.473962", "31.234567"),
                recordAt("EQ05", "121.478962", "31.234567"),
                recordAt("EQ06", "121.468962", "31.234567"),
                recordAt("EQ07P", "121.480962", "31.234567"),
                recordAt("EQ08U", "121.466962", "31.234567"),
                recordAt("EQ10", "121.483962", "31.234567"),
                recordAt("FAR1", "121.573962", "31.234567"),
                recordAt("NOLON", null, "31.234567"),
                recordAt("BADLON", "abc", "31.234567"),
                recordAt("OOR01", "181", "31.234567")));
        when(capabilityMapper.selectActiveByNetworkIds(anyCollection())).thenReturn(List.of());

        List<ServiceNetworkAppVo> result = service.listVisibleForMobile("121.473962", "31.234567", null);

        assertThat(result).extracting(ServiceNetworkAppVo::getDealershipCode)
                .containsExactly("EQ00", "EQ05", "EQ06", "EQ07P", "EQ08U", "EQ10");
        assertThat(result).extracting(ServiceNetworkAppVo::getDistanceMeters)
                .containsExactly(0L, 476L, 476L, 667L, 667L, 953L);
        assertThat(result).allSatisfy(vo -> {
            assertThat(vo.getEffectiveVisible()).isTrue();
            assertThat(vo.getDistanceMeters()).isNotNull();
            assertThat(vo.getDistanceMeters()).isLessThanOrEqualTo(5000L);
        });
        ServiceNetworkAppVo paused = result.get(3);
        assertThat(paused.getAcceptStatus()).isEqualTo(AcceptStatus.PAUSED);
        assertThat(paused.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);
        assertThat(paused.getCanAcceptOrder()).isFalse();
        assertThat(paused.getCanInitiateBooking()).isFalse();
        ServiceNetworkAppVo unavailable = result.get(4);
        assertThat(unavailable.getAcceptStatus()).isEqualTo(AcceptStatus.UNAVAILABLE);
        assertThat(unavailable.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);
        assertThat(unavailable.getCanAcceptOrder()).isFalse();
        assertThat(unavailable.getCanInitiateBooking()).isFalse();
        ServiceNetworkAppVo accepting = result.get(0);
        assertThat(accepting.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);
        assertThat(accepting.getCanAcceptOrder()).isTrue();
    }

    @Test
    @DisplayName("Mobile 带定位半径边界：distanceMeters <= radiusMeters 含等号；半径内无结果返回空列表")
    void mobileNearbyRadiusInclusiveAndEmptyResult() {
        ServiceNetworkPo archive = poBuilder("BND01").id(1L).build();
        when(networkMapper.selectList(any())).thenReturn(List.of(archive));
        when(orgDealershipClient.lookupByCodes(anyCollection()))
                .thenReturn(orgSuccess(recordAt("BND01", "121.483962", "31.234567")));
        when(capabilityMapper.selectActiveByNetworkIds(anyCollection())).thenReturn(List.of());

        List<ServiceNetworkAppVo> exact = service.listVisibleForMobile("121.473962", "31.234567", "953");
        assertThat(exact).hasSize(1);
        assertThat(exact.get(0).getDistanceMeters()).isEqualTo(953L);

        List<ServiceNetworkAppVo> smaller = service.listVisibleForMobile("121.473962", "31.234567", "952");
        assertThat(smaller).isEmpty();

        List<ServiceNetworkAppVo> noStoreInRadius = service.listVisibleForMobile("121.473962", "31.234567", "100");
        assertThat(noStoreInRadius).isEmpty();
    }

    @Test
    @DisplayName("Mobile 列表：ORG 整体故障返回 DEALERSHIP_BASE_UNAVAILABLE(501005)，无定位与带定位均不得空列表伪装")
    void mobileListOrgUnavailable() {
        when(networkMapper.selectList(any())).thenReturn(List.of(poBuilder("SHAS01").id(1L).build()));
        when(orgDealershipClient.lookupByCodes(anyCollection())).thenReturn(OrgLookupResult.unavailable());
        assertThatThrownBy(() -> service.listVisibleForMobile())
                .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE));
        assertThatThrownBy(() -> service.listVisibleForMobile("121.473962", "31.234567", "5000"))
                .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE));
        assertThatThrownBy(() -> service.listVisibleForMobile("", "", ""))
                .satisfies(e -> assertAscError(e, AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE));
    }

    @Test
    @DisplayName("Mobile 详情：可见返回详情；不存在/不可见/ORG 不可用/ORG 缺失统一 NOT_FOUND(501001)")
    void mobileDetailUnifiedNotFound() {
        ServiceNetworkPo visible = poBuilder("SHAS01").id(1L).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(visible);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkId(1L)).thenReturn(List.of(capPo(1L, "cap_1")));
        ServiceNetworkAppVo vo = service.getVisibleDetailForMobile("SHAS01");
        assertThat(vo.getDealershipCode()).isEqualTo("SHAS01");
        assertThat(vo.getCanAcceptOrder()).isTrue();
        assertThat(vo.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);

        // 不存在
        when(networkMapper.selectActiveByDealershipCode("NONE")).thenReturn(null);
        assertThatThrownBy(() -> service.getVisibleDetailForMobile("NONE"))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_NOT_FOUND));

        // 不可见（HIDDEN）
        ServiceNetworkPo hidden = poBuilder("SHAS02").id(2L).displayStatus("HIDDEN").build();
        when(networkMapper.selectActiveByDealershipCode("SHAS02")).thenReturn(hidden);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS02")))
                .thenReturn(orgSuccess(validRecord("SHAS02")));
        assertThatThrownBy(() -> service.getVisibleDetailForMobile("SHAS02"))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_NOT_FOUND));

        // ORG 上游不可用
        ServiceNetworkPo p3 = poBuilder("SHAS03").id(3L).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS03")).thenReturn(p3);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS03"))).thenReturn(OrgLookupResult.unavailable());
        assertThatThrownBy(() -> service.getVisibleDetailForMobile("SHAS03"))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_NOT_FOUND));

        // ORG 成功但记录缺失
        ServiceNetworkPo p4 = poBuilder("SHAS04").id(4L).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS04")).thenReturn(p4);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS04")))
                .thenReturn(OrgLookupResult.available(Map.of()));
        assertThatThrownBy(() -> service.getVisibleDetailForMobile("SHAS04"))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_NOT_FOUND));
    }

    @Test
    @DisplayName("内部状态单查：返回派生契约字段；档案不存在 -> SERVICE_NETWORK_NOT_FOUND(501001)")
    void serviceStatusSingle() {
        ServiceNetworkPo archive = poBuilder("SHAS01").id(1L).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(archive);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkId(1L)).thenReturn(List.of(capPo(1L, "cap_1")));
        ServiceNetworkStatusExService status = service.getNetworkStatus("SHAS01");
        assertThat(status.getDealershipCode()).isEqualTo("SHAS01");
        assertThat(status.getEffectiveVisible()).isTrue();
        assertThat(status.getBaseEligible()).isTrue();
        assertThat(status.getAuthEffective()).isTrue();
        assertThat(status.getCanAcceptOrder()).isTrue();
        assertThat(status.getCanInitiateBooking()).isTrue();
        assertThat(status.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);
        assertThat(status.getCapabilityCodes()).containsExactly("cap_1");
        assertThat(status.getUnknown()).isFalse();
        assertThat(status.getEvaluatedAt()).isNotNull();

        when(networkMapper.selectActiveByDealershipCode("NONE")).thenReturn(null);
        assertThatThrownBy(() -> service.getNetworkStatus("NONE"))
                .satisfies(e -> assertAscError(e, AscErrorCode.SERVICE_NETWORK_NOT_FOUND));
    }

    @Test
    @DisplayName("内部状态单查：ORG 上游故障时返回 unknown=true 且不可展示/不可接单（fail-safe）")
    void serviceStatusUnknownWhenOrgUnavailable() {
        ServiceNetworkPo archive = poBuilder("SHAS01").id(1L).build();
        when(networkMapper.selectActiveByDealershipCode("SHAS01")).thenReturn(archive);
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01"))).thenReturn(OrgLookupResult.unavailable());
        when(capabilityMapper.selectActiveByNetworkId(1L)).thenReturn(List.of());
        ServiceNetworkStatusExService status = service.getNetworkStatus("SHAS01");
        assertThat(status.getUnknown()).isTrue();
        assertThat(status.getEffectiveVisible()).isFalse();
        assertThat(status.getBaseEligible()).isFalse();
        assertThat(status.getCanAcceptOrder()).isFalse();
        assertThat(status.getCanInitiateBooking()).isFalse();
        assertThat(status.getDisplayLabel()).isNull();
    }

    @Test
    @DisplayName("内部状态批量：去重保序，已存在门店返回判定，缺失/无效档案返回 unknown=true 安全缺省项")
    void serviceStatusBatch() {
        ServiceNetworkPo archive = poBuilder("SHAS01").id(1L).build();
        when(networkMapper.selectActiveByDealershipCodes(anyCollection())).thenReturn(List.of(archive));
        when(orgDealershipClient.lookupByCodes(List.of("SHAS01")))
                .thenReturn(orgSuccess(validRecord("SHAS01")));
        when(capabilityMapper.selectActiveByNetworkIds(anyCollection())).thenReturn(List.of(capPo(1L, "cap_1")));

        List<ServiceNetworkStatusExService> result = service.batchGetNetworkStatus(
                List.of("SHAS01", "MISSING", "SHAS01", "  "));
        assertThat(result).hasSize(2);
        assertThat(result.get(0).getDealershipCode()).isEqualTo("SHAS01");
        assertThat(result.get(0).getCanAcceptOrder()).isTrue();
        assertThat(result.get(0).getUnknown()).isFalse();
        assertThat(result.get(1).getDealershipCode()).isEqualTo("MISSING");
        assertThat(result.get(1).getUnknown()).isTrue();
        assertThat(result.get(1).getEffectiveVisible()).isFalse();
        assertThat(result.get(1).getBaseEligible()).isFalse();
        assertThat(result.get(1).getAuthEffective()).isFalse();
        assertThat(result.get(1).getCanAcceptOrder()).isFalse();
        assertThat(result.get(1).getCanInitiateBooking()).isFalse();
        verify(orgDealershipClient).lookupByCodes(List.of("SHAS01"));
        assertThat(service.batchGetNetworkStatus(List.of())).isEmpty();
        assertThat(service.batchGetNetworkStatus(null)).isEmpty();
    }

    @Test
    @DisplayName("MPT capabilities 透传配置启用项；显式空列表返回空数组；未配置使用默认 10 项")
    void capabilitiesEndpointBasics() {
        capabilityProperties.setCapabilities(List.of(
                Map.of("code", "CAP_OIL", "label", "机油", "sort", 1, "enabled", true)));
        assertThat(service.listCapabilities()).extracting(v -> v.getCode()).containsExactly("CAP_OIL");

        capabilityProperties.setCapabilities(new ArrayList<>());
        assertThat(service.listCapabilities()).isEmpty();

        capabilityProperties.setCapabilities(null);
        assertThat(service.listCapabilities()).hasSize(10);
        assertThat(service.listCapabilities().get(0).getCode()).isEqualTo("MAINTENANCE");
    }

    @Test
    @DisplayName("常量：6 个权限点、配置项键与编码正则符合 DSN")
    void constantsContract() {
        assertThat(ServiceNetworkConstants.PERM_INFO_LIST).isEqualTo("afs:serviceNetwork:info:list");
        assertThat(ServiceNetworkConstants.PERM_INFO_QUERY).isEqualTo("afs:serviceNetwork:info:query");
        assertThat(ServiceNetworkConstants.PERM_INFO_ADD).isEqualTo("afs:serviceNetwork:info:add");
        assertThat(ServiceNetworkConstants.PERM_INFO_EDIT).isEqualTo("afs:serviceNetwork:info:edit");
        assertThat(ServiceNetworkConstants.PERM_ACCEPT_PAUSE).isEqualTo("afs:serviceNetwork:accept:pause");
        assertThat(ServiceNetworkConstants.PERM_ACCEPT_RESUME).isEqualTo("afs:serviceNetwork:accept:resume");
        assertThat(ServiceNetworkConstants.CAPABILITY_CONFIG_KEY).isEqualTo("asc.service-network.capabilities");
        assertThat(ServiceNetworkConstants.CAPABILITY_CODE_REGEX).isEqualTo("^[A-Za-z0-9_-]{1,32}$");
        assertThat(ServiceNetworkConstants.SERVICE_NAME).isEqualTo("afs-asc");
    }
}
