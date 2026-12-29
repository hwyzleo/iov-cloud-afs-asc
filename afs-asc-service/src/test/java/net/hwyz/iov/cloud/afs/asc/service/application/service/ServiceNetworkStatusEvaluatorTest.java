package net.hwyz.iov.cloud.afs.asc.service.application.service;

import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.OrgLookupResult;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.ServiceNetworkEvaluation;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkPo;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AFS-ASC-DSN-CR-001 §5.2/§5.3/§12：状态判定真值表、授权日期边界、未知 fail-safe 单元测试。
 */
class ServiceNetworkStatusEvaluatorTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final String CODE = "SHAS01";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

    private ServiceNetworkStatusEvaluator evaluatorAt(int hour, int minute) {
        return evaluatorAt(LocalDateTime.of(TODAY, java.time.LocalTime.of(hour, minute)));
    }

    private ServiceNetworkStatusEvaluator evaluatorAt(LocalDateTime shanghaiWallClock) {
        Instant instant = shanghaiWallClock.atZone(SHANGHAI).toInstant();
        return new ServiceNetworkStatusEvaluator(Clock.fixed(instant, ZoneOffset.UTC));
    }

    private ServiceNetworkPo.ServiceNetworkPoBuilder<?, ?> validArchiveBuilder() {
        return ServiceNetworkPo.builder()
                .id(1L)
                .dealershipCode(CODE)
                .authorizationStatus("AUTHORIZED")
                .authorizationStartDate(LocalDate.of(2026, 12, 1))
                .authorizationEndDate(LocalDate.of(2026, 12, 31))
                .displayStatus("SHOW")
                .acceptStatus("ACCEPTING")
                .rowValid(true)
                .rowVersion(1);
    }

    private ServiceNetworkPo validArchive() {
        return validArchiveBuilder().build();
    }

    private DealershipExService.DealershipExServiceBuilder validRecordBuilder() {
        return DealershipExService.builder()
                .code(CODE)
                .name("上海售后服务中心")
                .state("1")
                .enable(true)
                .serviceType("S,D,A")
                .businessHours("09:00-18:00");
    }

    private DealershipExService validRecord() {
        return validRecordBuilder().build();
    }

    private OrgLookupResult available(DealershipExService record) {
        return OrgLookupResult.available(record == null ? Map.of() : Map.of(record.getCode(), record));
    }

    @Test
    @DisplayName("正常营业可接单且在营业时间内 -> 可见/可接单/可预约，标签 OPEN")
    void normalOpen() {
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(validArchive(), available(validRecord()));
        assertThat(ev.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.VALID);
        assertThat(ev.isBaseEligible()).isTrue();
        assertThat(ev.isAuthEffective()).isTrue();
        assertThat(ev.isEffectiveVisible()).isTrue();
        assertThat(ev.isCanAcceptOrder()).isTrue();
        assertThat(ev.isCanInitiateBooking()).isTrue();
        assertThat(ev.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);
        assertThat(ev.isUnknown()).isFalse();
        assertThat(ev.isBaseUnavailable()).isFalse();
        assertThat(ev.getUnknownReason()).isNull();
        assertThat(ev.getEvaluatedAt()).isNotNull();
    }

    @Test
    @DisplayName("营业中但非营业时间 -> 可见/可接单，标签 RESTING（不改变接单）")
    void restingOutsideHours() {
        ServiceNetworkEvaluation ev = evaluatorAt(20, 0).evaluate(validArchive(), available(validRecord()));
        assertThat(ev.isEffectiveVisible()).isTrue();
        assertThat(ev.isCanAcceptOrder()).isTrue();
        assertThat(ev.isCanInitiateBooking()).isTrue();
        assertThat(ev.getDisplayLabel()).isEqualTo(DisplayLabel.RESTING);
        assertThat(ev.isUnknown()).isFalse();
    }

    @Test
    @DisplayName("跨日时段 22:00-02:00：凌晨按 Asia/Shanghai 时区判定为 OPEN")
    void overnightBusinessHoursUsesShanghaiZone() {
        // 2026-12-30 01:00 Asia/Shanghai = 2026-12-29 17:00 UTC
        LocalDateTime shanghaiTime = LocalDateTime.of(2026, 12, 30, 1, 0);
        ServiceNetworkStatusEvaluator evaluator = evaluatorAt(shanghaiTime);
        DealershipExService record = validRecordBuilder().businessHours("22:00-02:00").build();
        ServiceNetworkPo archive = validArchiveBuilder()
                .authorizationEndDate(LocalDate.of(2026, 12, 30)).build();
        ServiceNetworkEvaluation ev = evaluator.evaluate(archive, available(record));
        assertThat(ev.isEffectiveVisible()).isTrue();
        assertThat(ev.getDisplayLabel()).isEqualTo(DisplayLabel.OPEN);
        assertThat(ev.isCanAcceptOrder()).isTrue();
    }

    @Test
    @DisplayName("多时段英文逗号分隔：休息时段 RESTING，营业时段 OPEN")
    void multiSegmentBusinessHours() {
        DealershipExService record = validRecordBuilder().businessHours("09:00-12:00,14:00-18:00").build();
        assertThat(evaluatorAt(13, 0).evaluate(validArchive(), available(record)).getDisplayLabel())
                .isEqualTo(DisplayLabel.RESTING);
        assertThat(evaluatorAt(15, 0).evaluate(validArchive(), available(record)).getDisplayLabel())
                .isEqualTo(DisplayLabel.OPEN);
    }

    @Test
    @DisplayName("营业时间缺失/格式非法/无法解析 -> 标签 UNKNOWN，不推断营业中，其他布尔按已确认状态")
    void businessHoursUnknown() {
        for (String hours : new String[]{null, "", "   ", "09:00", "25:00-26:00", "09:00-18:00,", "bad"}) {
            DealershipExService record = validRecordBuilder().businessHours(hours).build();
            ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(validArchive(), available(record));
            assertThat(ev.getDisplayLabel()).as("hours=%s", hours).isEqualTo(DisplayLabel.UNKNOWN);
            assertThat(ev.isEffectiveVisible()).isTrue();
            assertThat(ev.isCanAcceptOrder()).isTrue();
            assertThat(ev.isCanInitiateBooking()).isTrue();
            assertThat(ev.isUnknown()).isTrue();
            assertThat(ev.getUnknownReason()).contains("营业时间");
        }
    }

    @Test
    @DisplayName("HIDDEN 仍可接单（canAcceptOrder 不依赖 display_status），APP 不可见且无标签")
    void hiddenStillAcceptsOrder() {
        ServiceNetworkPo archive = validArchiveBuilder().displayStatus("HIDDEN").build();
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(archive, available(validRecord()));
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.getDisplayLabel()).isNull();
        assertThat(ev.isCanAcceptOrder()).isTrue();
        assertThat(ev.isCanInitiateBooking()).isTrue();
        assertThat(ev.isUnknown()).isFalse();
    }

    @Test
    @DisplayName("PAUSED 可见但不可接单/不可预约，标签 PAUSED（暂不接单）")
    void paused() {
        ServiceNetworkPo archive = validArchiveBuilder().acceptStatus("PAUSED").build();
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(archive, available(validRecord()));
        assertThat(ev.isEffectiveVisible()).isTrue();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.isCanInitiateBooking()).isFalse();
        assertThat(ev.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);
    }

    @Test
    @DisplayName("UNAVAILABLE 可见并标注暂不接单，不可接单/不可预约")
    void unavailable() {
        ServiceNetworkPo archive = validArchiveBuilder().acceptStatus("UNAVAILABLE").build();
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(archive, available(validRecord()));
        assertThat(ev.isEffectiveVisible()).isTrue();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.isCanInitiateBooking()).isFalse();
        assertThat(ev.getDisplayLabel()).isEqualTo(DisplayLabel.PAUSED);
    }

    @Test
    @DisplayName("门店停用 enable=false -> 前置不满足，不展示/不接单")
    void disabled() {
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0)
                .evaluate(validArchive(), available(validRecordBuilder().enable(false).build()));
        assertThat(ev.isBaseEligible()).isFalse();
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.getDisplayLabel()).isNull();
        assertThat(ev.isBaseUnavailable()).isFalse();
    }

    @Test
    @DisplayName("永久停业 state=5+enable=false / 临时停业 state=0 / 其他非营业 state=2,3,4 / state=5+enable=true -> 均不满足")
    void nonOperatingStates() {
        for (String state : new String[]{"0", "2", "3", "4", "5"}) {
            for (boolean enable : new boolean[]{true, false}) {
                if ("0".equals(state) && !enable) {
                    continue;
                }
                DealershipExService record = validRecordBuilder().state(state).enable(enable).build();
                ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(validArchive(), available(record));
                assertThat(ev.isBaseEligible()).as("state=%s enable=%s", state, enable).isFalse();
                assertThat(ev.isEffectiveVisible()).isFalse();
                assertThat(ev.isCanAcceptOrder()).isFalse();
                assertThat(ev.getDisplayLabel()).isNull();
                assertThat(ev.isUnknown()).isFalse();
            }
        }
    }

    @Test
    @DisplayName("ORG 成功列表缺失该门店（不存在/无效）-> baseEligible=false、不可见、不接单，非上游不可用")
    void orgRecordMissing() {
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0)
                .evaluate(validArchive(), OrgLookupResult.available(Map.of()));
        assertThat(ev.isBaseEligible()).isFalse();
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.getDisplayLabel()).isNull();
        assertThat(ev.isBaseUnavailable()).isFalse();
        assertThat(ev.isUnknown()).isFalse();
        assertThat(ev.getUnknownReason()).contains("ORG 门店不存在或记录无效");
    }

    @Test
    @DisplayName("serviceType 不含 A -> 前置不满足（已知不合规，非未知）")
    void serviceTypeWithoutAfterSales() {
        DealershipExService record = validRecordBuilder().serviceType("S,D").build();
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(validArchive(), available(record));
        assertThat(ev.isBaseEligible()).isFalse();
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.isUnknown()).isFalse();
        assertThat(ev.isBaseUnavailable()).isFalse();
    }

    @Test
    @DisplayName("授权过期派生 EXPIRED，不可见/不可接单；撤销/未授权同样失效")
    void authExpiredRevokedUnauthorized() {
        ServiceNetworkPo expired = validArchiveBuilder()
                .authorizationEndDate(LocalDate.of(2026, 12, 28)).build();
        ServiceNetworkEvaluation expiredEv = evaluatorAt(10, 0).evaluate(expired, available(validRecord()));
        assertThat(expiredEv.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.EXPIRED);
        assertThat(expiredEv.isAuthEffective()).isFalse();
        assertThat(expiredEv.isEffectiveVisible()).isFalse();
        assertThat(expiredEv.isCanAcceptOrder()).isFalse();
        assertThat(expiredEv.getDisplayLabel()).isNull();
        assertThat(expiredEv.isUnknown()).isFalse();

        ServiceNetworkPo revoked = validArchiveBuilder().authorizationStatus("REVOKED").build();
        ServiceNetworkEvaluation revokedEv = evaluatorAt(10, 0).evaluate(revoked, available(validRecord()));
        assertThat(revokedEv.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.REVOKED);
        assertThat(revokedEv.isAuthEffective()).isFalse();

        ServiceNetworkPo unauthorized = validArchiveBuilder().authorizationStatus("UNAUTHORIZED").build();
        ServiceNetworkEvaluation unauthEv = evaluatorAt(10, 0).evaluate(unauthorized, available(validRecord()));
        assertThat(unauthEv.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.UNAUTHORIZED);
        assertThat(unauthEv.isAuthEffective()).isFalse();
        assertThat(unauthEv.isUnknown()).isFalse();
    }

    @Test
    @DisplayName("授权有效期含起止端点，Asia/Shanghai 当日判定")
    void authorizationDateBoundaries() {
        ServiceNetworkPo sameDay = validArchiveBuilder()
                .authorizationStartDate(LocalDate.of(2026, 12, 29))
                .authorizationEndDate(LocalDate.of(2026, 12, 29)).build();
        ServiceNetworkEvaluation startBoundary = evaluatorAt(0, 0).evaluate(sameDay, available(validRecord()));
        assertThat(startBoundary.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.VALID);
        assertThat(startBoundary.isAuthEffective()).isTrue();
        assertThat(startBoundary.isEffectiveVisible()).isTrue();

        ServiceNetworkEvaluation endBoundary = evaluatorAt(23, 59).evaluate(sameDay, available(validRecord()));
        assertThat(endBoundary.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.VALID);

        // 跨日边界：UTC 仍是 12-29，但 Asia/Shanghai 已是 12-30 -> 对 end=12-29 判过期
        Instant shanghaiNextDayInstant = LocalDateTime.of(2026, 12, 30, 1, 0).atZone(SHANGHAI).toInstant();
        assertThat(shanghaiNextDayInstant.atZone(ZoneOffset.UTC).toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 29));
        ServiceNetworkStatusEvaluator shanghaiNextDay =
                new ServiceNetworkStatusEvaluator(Clock.fixed(shanghaiNextDayInstant, ZoneOffset.UTC));
        ServiceNetworkPo end29 = validArchiveBuilder().authorizationEndDate(LocalDate.of(2026, 12, 29)).build();
        ServiceNetworkEvaluation nextDayEv = shanghaiNextDay.evaluate(end29, available(validRecord()));
        assertThat(nextDayEv.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.EXPIRED);
        assertThat(nextDayEv.isAuthEffective()).isFalse();
    }

    @Test
    @DisplayName("授权尚未到开始日期 / AUTHORIZED 缺日期 -> 不可判定 UNKNOWN，不推断有效")
    void authorizationNotYetEffectiveOrMissingDates() {
        ServiceNetworkPo future = validArchiveBuilder()
                .authorizationStartDate(LocalDate.of(2026, 12, 30))
                .authorizationEndDate(LocalDate.of(2027, 1, 31)).build();
        ServiceNetworkEvaluation futureEv = evaluatorAt(10, 0).evaluate(future, available(validRecord()));
        assertThat(futureEv.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.UNKNOWN);
        assertThat(futureEv.isAuthEffective()).isFalse();
        assertThat(futureEv.isEffectiveVisible()).isFalse();
        assertThat(futureEv.isUnknown()).isTrue();

        for (ServiceNetworkPo missing : new ServiceNetworkPo[]{
                validArchiveBuilder().authorizationStartDate(null).build(),
                validArchiveBuilder().authorizationEndDate(null).build(),
                validArchiveBuilder().authorizationStartDate(LocalDate.of(2026, 12, 30))
                        .authorizationEndDate(LocalDate.of(2026, 12, 1)).build()}) {
            ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(missing, available(validRecord()));
            assertThat(ev.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.UNKNOWN);
            assertThat(ev.isAuthEffective()).isFalse();
            assertThat(ev.isEffectiveVisible()).isFalse();
            assertThat(ev.isUnknown()).isTrue();
        }
    }

    @Test
    @DisplayName("ORG fallback null / 异常（OrgLookupResult.unavailable）-> baseUnavailable、unknown、不可见/不接单")
    void orgUpstreamUnavailable() {
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0)
                .evaluate(validArchive(), OrgLookupResult.unavailable());
        assertThat(ev.isBaseEligible()).isFalse();
        assertThat(ev.isAuthEffective()).isTrue();
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.isCanInitiateBooking()).isFalse();
        assertThat(ev.getDisplayLabel()).isNull();
        assertThat(ev.isBaseUnavailable()).isTrue();
        assertThat(ev.isUnknown()).isTrue();
        assertThat(ev.getUnknownReason()).contains("ORG 上游不可用");
    }

    @Test
    @DisplayName("ONG 字段缺失/取值无法识别（state/enable/serviceType）-> unknown+baseUnavailable，不推断")
    void orgFieldMissingOrUnrecognized() {
        DealershipExService[] malformed = new DealershipExService[]{
                validRecordBuilder().state(null).build(),
                validRecordBuilder().state("9").build(),
                validRecordBuilder().enable(null).build(),
                validRecordBuilder().serviceType(null).build(),
                validRecordBuilder().serviceType("").build(),
                validRecordBuilder().serviceType("A,X").build(),
                validRecordBuilder().serviceType("S,,A").build(),
                validRecordBuilder().code(" ").build()};
        for (DealershipExService record : malformed) {
            ServiceNetworkEvaluation ev = evaluatorAt(10, 0)
                    .evaluate(validArchive(), OrgLookupResult.available(Map.of(CODE, record)));
            assertThat(ev.isBaseEligible()).isFalse();
            assertThat(ev.isEffectiveVisible()).isFalse();
            assertThat(ev.isCanAcceptOrder()).isFalse();
            assertThat(ev.isBaseUnavailable()).isTrue();
            assertThat(ev.isUnknown()).isTrue();
            assertThat(ev.getDisplayLabel()).isNull();
        }
    }

    @Test
    @DisplayName("AFS 档案 row_valid=0 -> 不进入展示/接单判定")
    void afsArchiveInvalid() {
        ServiceNetworkPo archive = validArchiveBuilder().rowValid(false).build();
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0).evaluate(archive, available(validRecord()));
        assertThat(ev.isBaseEligible()).isFalse();
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.getDisplayLabel()).isNull();
        assertThat(ev.getUnknownReason()).contains("AFS 售后档案无效");
    }

    @Test
    @DisplayName("未知/非法枚举一律安全缺省：授权未知不有效、展示未知不可见、接单未知不可接单")
    void unknownEnumsFailSafe() {
        ServiceNetworkPo badAuth = validArchiveBuilder().authorizationStatus("WHATEVER").build();
        ServiceNetworkEvaluation badAuthEv = evaluatorAt(10, 0).evaluate(badAuth, available(validRecord()));
        assertThat(badAuthEv.getAuthorizationEffectiveStatus()).isEqualTo(EffectiveAuthStatus.UNKNOWN);
        assertThat(badAuthEv.isAuthEffective()).isFalse();
        assertThat(badAuthEv.isEffectiveVisible()).isFalse();
        assertThat(badAuthEv.isCanAcceptOrder()).isFalse();
        assertThat(badAuthEv.isUnknown()).isTrue();

        ServiceNetworkPo badDisplay = validArchiveBuilder().displayStatus("WHATEVER").build();
        ServiceNetworkEvaluation badDisplayEv = evaluatorAt(10, 0).evaluate(badDisplay, available(validRecord()));
        assertThat(badDisplayEv.isEffectiveVisible()).isFalse();
        assertThat(badDisplayEv.getDisplayLabel()).isNull();
        // 展示与接单独立：展示未知不阻止 canAcceptOrder（基础/授权/接单状态均有效）
        assertThat(badDisplayEv.isCanAcceptOrder()).isTrue();
        assertThat(badDisplayEv.isUnknown()).isTrue();

        ServiceNetworkPo badAccept = validArchiveBuilder().acceptStatus("WHATEVER").build();
        ServiceNetworkEvaluation badAcceptEv = evaluatorAt(10, 0).evaluate(badAccept, available(validRecord()));
        assertThat(badAcceptEv.isEffectiveVisible()).isTrue();
        assertThat(badAcceptEv.isCanAcceptOrder()).isFalse();
        assertThat(badAcceptEv.isCanInitiateBooking()).isFalse();
        assertThat(badAcceptEv.getDisplayLabel()).isEqualTo(DisplayLabel.UNKNOWN);
        assertThat(badAcceptEv.isUnknown()).isTrue();
    }

    @Test
    @DisplayName("服务能力字符串 null 不影响判定；acceptStatus/AFS 缺失均安全缺省")
    void nullArchiveSafeDefaults() {
        ServiceNetworkEvaluation ev = evaluatorAt(10, 0)
                .evaluate(null, OrgLookupResult.unavailable());
        assertThat(ev.isBaseEligible()).isFalse();
        assertThat(ev.isAuthEffective()).isFalse();
        assertThat(ev.isEffectiveVisible()).isFalse();
        assertThat(ev.isCanAcceptOrder()).isFalse();
        assertThat(ev.isCanInitiateBooking()).isFalse();
        assertThat(ev.getDisplayLabel()).isNull();
        assertThat(ev.isUnknown()).isTrue();
    }

    @Test
    @DisplayName("assessOrgRecord：state=5+enable=false 永久停业、state=0 临时停业均为 INELIGIBLE，字段缺失 MALFORMED")
    void assessOrgRecordClassification() {
        ServiceNetworkStatusEvaluator evaluator = evaluatorAt(10, 0);
        assertThat(evaluator.assessOrgRecord(validRecord()))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.ELIGIBLE);
        assertThat(evaluator.assessOrgRecord(validRecordBuilder().state("5").enable(false).build()))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.INELIGIBLE);
        assertThat(evaluator.assessOrgRecord(validRecordBuilder().state("0").build()))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.INELIGIBLE);
        assertThat(evaluator.assessOrgRecord(validRecordBuilder().serviceType("S").build()))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.INELIGIBLE);
        assertThat(evaluator.assessOrgRecord(validRecordBuilder().state(null).build()))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.MALFORMED);
        assertThat(evaluator.assessOrgRecord(validRecordBuilder().enable(null).build()))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.MALFORMED);
        assertThat(evaluator.assessOrgRecord(null))
                .isEqualTo(ServiceNetworkStatusEvaluator.OrgRecordAssessment.MALFORMED);
        // 确认 AcceptStatus 枚举值解析
        assertThat(AcceptStatus.from("ACCEPTING")).isEqualTo(AcceptStatus.ACCEPTING);
    }
}
