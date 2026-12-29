package net.hwyz.iov.cloud.afs.asc.service.application.service;

import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.AuthorizationStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.OrgLookupResult;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.ServiceNetworkEvaluation;
import net.hwyz.iov.cloud.afs.asc.service.domain.service.BusinessHoursParser;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkPo;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 服务网络状态判定器（AFS-ASC-DSN-CR-001 §5.2/§5.3 唯一实现）。
 * <p>
 * 严格 fail-safe：ORG 上游故障/字段缺失/未知枚举/营业时间非法一律不推断可展示或可接单；
 * 展示可见性与接单状态相互独立（HIDDEN 仍可接单）；授权到期按 Asia/Shanghai 当日日期派生，无需定时任务。
 *
 * @author hwyz_leo
 */
@Slf4j
@Component
public class ServiceNetworkStatusEvaluator {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of(ServiceNetworkConstants.ZONE_ASIA_SHANGHAI);
    private static final Set<String> VALID_STATES = Set.of("0", "1", "2", "3", "4", "5");
    private static final Set<String> VALID_SERVICE_TYPES = Set.of("S", "D", "A");

    private final Clock clock;

    public ServiceNetworkStatusEvaluator() {
        this(Clock.systemUTC());
    }

    /**
     * 测试友好构造器：可注入固定 Clock。
     *
     * @param clock 时钟
     */
    ServiceNetworkStatusEvaluator(Clock clock) {
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    /**
     * ORG 门店记录基础字段可识别性与前置合规评估结果。
     */
    public enum OrgRecordAssessment {
        /** 字段可识别且满足 state=1、enable=true、serviceType 含 A */
        ELIGIBLE,
        /** 字段可识别但不满足基础前置（停用/停业/永久停业/临时停业/其他非营业/serviceType 不含 A） */
        INELIGIBLE,
        /** 字段缺失或取值无法识别（视为上游数据未知，不解释为无门店/不合规） */
        MALFORMED
    }

    /**
     * 评估 ORG 门店记录的基础字段（不涉及 AFS 档案）。
     * <p>
     * 永久停业映射 state=5+enable=false；临时停业 state=0；其余非营业状态(state=2/3/4)与停用(enable=false)
     * 均不满足前置；任何字段缺失/非法枚举一律返回 MALFORMED（未知 fail-safe）。
     *
     * @param record ORG 门店记录
     * @return 评估结果
     */
    public OrgRecordAssessment assessOrgRecord(DealershipExService record) {
        if (record == null) {
            return OrgRecordAssessment.MALFORMED;
        }
        if (record.getCode() == null || record.getCode().isBlank()) {
            return OrgRecordAssessment.MALFORMED;
        }
        String state = record.getState();
        if (state == null || !VALID_STATES.contains(state.trim())) {
            return OrgRecordAssessment.MALFORMED;
        }
        if (record.getEnable() == null) {
            return OrgRecordAssessment.MALFORMED;
        }
        String serviceType = record.getServiceType();
        if (serviceType == null || serviceType.isBlank()) {
            return OrgRecordAssessment.MALFORMED;
        }
        boolean hasAfterSales = false;
        String[] tokens = serviceType.split(",", -1);
        for (String rawToken : tokens) {
            String token = rawToken.trim();
            if (token.isEmpty() || !VALID_SERVICE_TYPES.contains(token)) {
                return OrgRecordAssessment.MALFORMED;
            }
            if (ServiceNetworkConstants.SERVICE_TYPE_AFTER_SALES.equals(token)) {
                hasAfterSales = true;
            }
        }
        boolean openAndEnabled = ServiceNetworkConstants.DEALERSHIP_STATE_OPEN.equals(state.trim())
                && Boolean.TRUE.equals(record.getEnable())
                && hasAfterSales;
        return openAndEnabled ? OrgRecordAssessment.ELIGIBLE : OrgRecordAssessment.INELIGIBLE;
    }

    /**
     * 计算服务网络派生判定结果。
     *
     * @param archive   AFS 售后档案（可为 null，表示不存在/无效）
     * @param orgLookup ORG 批量查询解析结果
     * @return 派生判定结果
     */
    public ServiceNetworkEvaluation evaluate(ServiceNetworkPo archive, OrgLookupResult orgLookup) {
        List<String> reasons = new ArrayList<>();
        boolean orgLookupAvailable = orgLookup != null && orgLookup.isAvailable();
        String dealershipCode = archive == null ? null : archive.getDealershipCode();
        DealershipExService record = null;
        boolean orgRecordPresent = false;
        OrgRecordAssessment assessment = null;
        boolean baseUnavailable = false;

        if (!orgLookupAvailable) {
            baseUnavailable = true;
            reasons.add("ORG 上游不可用或查询失败（结果未知）");
        } else if (dealershipCode != null) {
            record = orgLookup.find(dealershipCode);
            orgRecordPresent = record != null;
            if (record == null) {
                reasons.add("ORG 门店不存在或记录无效");
            } else {
                assessment = assessOrgRecord(record);
                if (assessment == OrgRecordAssessment.MALFORMED) {
                    baseUnavailable = true;
                    reasons.add("ORG 门店基础字段缺失或取值无法识别");
                }
            }
        } else {
            reasons.add("AFS 售后档案不存在");
        }

        boolean archiveValid = archive != null && Boolean.TRUE.equals(archive.getRowValid());
        if (archive == null) {
            if (!reasons.contains("AFS 售后档案不存在")) {
                reasons.add("AFS 售后档案不存在");
            }
        } else if (!archiveValid) {
            reasons.add("AFS 售后档案无效（row_valid=0）");
        }

        boolean orgFieldsRecognized = orgLookupAvailable && orgRecordPresent
                && assessment != null && assessment != OrgRecordAssessment.MALFORMED;
        boolean baseEligible = orgFieldsRecognized
                && assessment == OrgRecordAssessment.ELIGIBLE
                && archiveValid;

        // 授权有效期派生（Asia/Shanghai 当日，含起止端点）
        EffectiveAuthStatus effectiveAuthStatus = EffectiveAuthStatus.UNKNOWN;
        boolean authEffective = false;
        AuthorizationStatus persistedAuth = archive == null ? null : AuthorizationStatus.from(archive.getAuthorizationStatus());
        if (archive != null) {
            if (persistedAuth == null) {
                reasons.add("授权状态缺失或取值无法识别");
            } else if (persistedAuth == AuthorizationStatus.UNAUTHORIZED) {
                effectiveAuthStatus = EffectiveAuthStatus.UNAUTHORIZED;
            } else if (persistedAuth == AuthorizationStatus.REVOKED) {
                effectiveAuthStatus = EffectiveAuthStatus.REVOKED;
            } else {
                LocalDate start = archive.getAuthorizationStartDate();
                LocalDate end = archive.getAuthorizationEndDate();
                if (start == null || end == null || end.isBefore(start)) {
                    effectiveAuthStatus = EffectiveAuthStatus.UNKNOWN;
                    reasons.add("授权有效期缺失或非法");
                } else {
                    LocalDate today = LocalDate.now(clock.withZone(BUSINESS_ZONE));
                    if (today.isBefore(start)) {
                        effectiveAuthStatus = EffectiveAuthStatus.UNKNOWN;
                        reasons.add("授权尚未生效");
                    } else if (today.isAfter(end)) {
                        effectiveAuthStatus = EffectiveAuthStatus.EXPIRED;
                    } else {
                        effectiveAuthStatus = EffectiveAuthStatus.VALID;
                        authEffective = true;
                    }
                }
            }
        }

        DisplayStatus displayStatus = archive == null ? null : DisplayStatus.from(archive.getDisplayStatus());
        AcceptStatus acceptStatus = archive == null ? null : AcceptStatus.from(archive.getAcceptStatus());
        if (archive != null && displayStatus == null) {
            reasons.add("展示状态缺失或取值无法识别");
        }
        if (archive != null && acceptStatus == null) {
            reasons.add("接单状态缺失或取值无法识别");
        }

        boolean effectiveVisible = baseEligible && authEffective && displayStatus == DisplayStatus.SHOW;
        boolean canAcceptOrder = baseEligible && authEffective && acceptStatus == AcceptStatus.ACCEPTING;
        boolean canInitiateBooking = canAcceptOrder;

        DisplayLabel displayLabel = null;
        if (effectiveVisible) {
            if (acceptStatus == AcceptStatus.PAUSED || acceptStatus == AcceptStatus.UNAVAILABLE) {
                displayLabel = DisplayLabel.PAUSED;
            } else if (acceptStatus == null) {
                displayLabel = DisplayLabel.UNKNOWN;
            } else {
                // acceptStatus == ACCEPTING：按 Asia/Shanghai 当前时刻与 ORG 营业时间判定
                Boolean open = BusinessHoursParser.isOpen(record.getBusinessHours(),
                        LocalTime.now(clock.withZone(BUSINESS_ZONE)));
                if (open == null) {
                    displayLabel = DisplayLabel.UNKNOWN;
                    reasons.add("营业时间缺失、格式非法或无法解析");
                    log.warn("服务网络门店[{}]营业时间缺失/格式非法/无法解析，展示标签降级为未知", dealershipCode);
                } else {
                    displayLabel = open ? DisplayLabel.OPEN : DisplayLabel.RESTING;
                }
            }
        }

        boolean unknown = !orgLookupAvailable
                || baseUnavailable
                || archive == null
                || effectiveAuthStatus == EffectiveAuthStatus.UNKNOWN
                || (archive != null && (displayStatus == null || acceptStatus == null))
                || (effectiveVisible && acceptStatus == AcceptStatus.ACCEPTING
                && displayLabel == DisplayLabel.UNKNOWN);

        String unknownReason = reasons.isEmpty() ? null : String.join("; ", reasons);
        return ServiceNetworkEvaluation.builder()
                .authorizationEffectiveStatus(effectiveAuthStatus)
                .baseEligible(baseEligible)
                .authEffective(authEffective)
                .effectiveVisible(effectiveVisible)
                .canAcceptOrder(canAcceptOrder)
                .canInitiateBooking(canInitiateBooking)
                .displayLabel(displayLabel)
                .unknown(unknown)
                .baseUnavailable(baseUnavailable)
                .unknownReason(unknownReason)
                .evaluatedAt(Instant.now(clock))
                .build();
    }

    /**
     * 当前判定时刻（供批量缺失项使用）。
     *
     * @return 当前时刻
     */
    public Instant now() {
        return Instant.now(clock);
    }
}
