package net.hwyz.iov.cloud.afs.asc.service.application.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.AuthorizationStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkAppVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCreateVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkMptVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkPauseVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkQueryVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkResumeVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkUpdateVo;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.OrgLookupResult;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.ServiceNetworkEvaluation;
import net.hwyz.iov.cloud.afs.asc.service.domain.model.MobileNearbyQuery;
import net.hwyz.iov.cloud.afs.asc.service.domain.service.GeoDistanceCalculator;
import net.hwyz.iov.cloud.afs.asc.service.domain.service.ServiceNetworkAcceptStateMachine;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.client.OrgDealershipClient;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.mapper.ServiceNetworkCapabilityMapper;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.mapper.ServiceNetworkMapper;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkCapabilityPo;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkPo;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import net.hwyz.iov.cloud.framework.common.exception.CommonErrorCode;
import net.hwyz.iov.cloud.framework.common.util.XssValidator;
import net.hwyz.iov.cloud.framework.security.util.SecurityUtils;
import net.hwyz.iov.cloud.framework.web.util.PageUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 服务网络应用服务（MPT 管理、Mobile 查询、内部 Feign 状态契约共用）。
 *
 * @author hwyz_leo
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceNetworkAppService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of(ServiceNetworkConstants.ZONE_ASIA_SHANGHAI);
    private static final int MAX_DEALERSHIP_CODE_LENGTH = 64;
    private static final int MAX_PAUSE_REASON_LENGTH = 255;
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final ServiceNetworkMapper serviceNetworkMapper;
    private final ServiceNetworkCapabilityMapper serviceNetworkCapabilityMapper;
    private final OrgDealershipClient orgDealershipClient;
    private final ServiceNetworkStatusEvaluator statusEvaluator;
    private final CapabilityConfigService capabilityConfigService;

    // ==================== MPT 管理后台 ====================

    /**
     * 分页查询服务网络档案（调用方 Controller 负责 startPage；保留 PageHelper 分页信息）。
     */
    public List<ServiceNetworkMptVo> list(ServiceNetworkQueryVo query) {
        ServiceNetworkQueryVo criteria = query == null ? new ServiceNetworkQueryVo() : query;
        LambdaQueryWrapper<ServiceNetworkPo> wrapper = new LambdaQueryWrapper<>();
        String dealershipCode = trimToNull(criteria.getDealershipCode());
        if (dealershipCode != null) {
            wrapper.eq(ServiceNetworkPo::getDealershipCode, dealershipCode);
        }
        String authFilter = trimToNull(criteria.getAuthorizationStatus());
        if (authFilter != null) {
            AuthorizationStatus status = AuthorizationStatus.from(authFilter);
            if (status == null) {
                throw invalidParam("授权状态筛选值非法，仅支持 UNAUTHORIZED/AUTHORIZED/REVOKED");
            }
            wrapper.eq(ServiceNetworkPo::getAuthorizationStatus, status.name());
        }
        String displayFilter = trimToNull(criteria.getDisplayStatus());
        if (displayFilter != null) {
            DisplayStatus status = DisplayStatus.from(displayFilter);
            if (status == null) {
                throw invalidParam("展示状态筛选值非法，仅支持 SHOW/HIDDEN");
            }
            wrapper.eq(ServiceNetworkPo::getDisplayStatus, status.name());
        }
        String acceptFilter = trimToNull(criteria.getAcceptStatus());
        if (acceptFilter != null) {
            AcceptStatus status = AcceptStatus.from(acceptFilter);
            if (status == null) {
                throw invalidParam("接单状态筛选值非法，仅支持 ACCEPTING/PAUSED/UNAVAILABLE");
            }
            wrapper.eq(ServiceNetworkPo::getAcceptStatus, status.name());
        }
        wrapper.orderByDesc(ServiceNetworkPo::getId);
        List<ServiceNetworkPo> archives = serviceNetworkMapper.selectList(wrapper);
        List<ServiceNetworkPo> archiveList = archives == null ? Collections.emptyList() : archives;
        Map<Long, List<String>> capabilityMap = loadCapabilitiesMap(archiveList);
        List<String> codes = archiveList.stream().map(ServiceNetworkPo::getDealershipCode).toList();
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(codes);
        warnMissingCapabilities(capabilityMap.values());
        return PageUtil.convert(archiveList,
                po -> toMptVo(po, orgLookup, capabilityMap.getOrDefault(po.getId(), Collections.emptyList())));
    }

    /**
     * 查询单个售后网点档案详情（MPT）。
     */
    public ServiceNetworkMptVo getDetail(String dealershipCode) {
        String code = normalizeDealershipCode(dealershipCode);
        ServiceNetworkPo archive = requireActiveArchive(code);
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        List<String> capabilities = loadCapabilityCodes(archive.getId());
        capabilityConfigService.warnMissingCapabilityCodes(capabilities);
        return toMptVo(archive, orgLookup, capabilities);
    }

    /**
     * 新建售后网点档案（唯一代码、ORG 存在/有效/基础前置、授权有效期、能力结构/配置校验；主表+能力同事务）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceNetworkMptVo create(ServiceNetworkCreateVo request) {
        if (request == null) {
            throw invalidParam("请求体不能为空");
        }
        String code = normalizeDealershipCode(request.getDealershipCode());
        if (serviceNetworkMapper.countByDealershipCodeIncludingInvalid(code) > 0) {
            throw new AscException(AscErrorCode.SERVICE_NETWORK_DUPLICATE, "门店代码[" + code + "]已存在服务网络档案");
        }

        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        if (!orgLookup.isAvailable()) {
            throw new AscException(AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE, "门店基础资料服务暂不可用或结果未知，请稍后重试");
        }
        DealershipExService record = orgLookup.find(code);
        if (record == null) {
            throw new AscException(AscErrorCode.DEALERSHIP_BASE_NOT_FOUND,
                    "门店代码[" + code + "]在 EDD-ORG 不存在或记录无效");
        }
        ServiceNetworkStatusEvaluator.OrgRecordAssessment assessment = statusEvaluator.assessOrgRecord(record);
        if (assessment == ServiceNetworkStatusEvaluator.OrgRecordAssessment.MALFORMED) {
            throw new AscException(AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE,
                    "EDD-ORG 门店基础字段缺失或取值无法识别，无法确认门店状态");
        }
        if (assessment != ServiceNetworkStatusEvaluator.OrgRecordAssessment.ELIGIBLE) {
            throw new AscException(AscErrorCode.DEALERSHIP_BASE_INELIGIBLE,
                    "门店基础状态不满足售后建档前置条件（需营业、启用且服务类型含售后 A）");
        }

        AuthorizationStatus authorizationStatus = parseAuthorizationStatusOrDefault(
                request.getAuthorizationStatus(), AuthorizationStatus.UNAUTHORIZED);
        DisplayStatus displayStatus = parseDisplayStatusOrDefault(request.getDisplayStatus(), DisplayStatus.HIDDEN);
        AcceptStatus acceptStatus = parseCreateAcceptStatus(request.getAcceptStatus());
        validateAuthorizationPeriod(authorizationStatus, request.getAuthorizationStartDate(),
                request.getAuthorizationEndDate());
        List<String> capabilities = capabilityConfigService
                .validateAndNormalizeCodes(request.getCapabilityCodes());
        String description = normalizeDescription(request.getDescription());

        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        Date nowDate = toDate(now);
        String operator = currentOperator();
        ServiceNetworkPo archive = ServiceNetworkPo.builder()
                .dealershipCode(code)
                .authorizationStatus(authorizationStatus.name())
                .authorizationStartDate(request.getAuthorizationStartDate())
                .authorizationEndDate(request.getAuthorizationEndDate())
                .authorizationGrantedAt(authorizationStatus == AuthorizationStatus.AUTHORIZED ? now : null)
                .authorizationRevokedAt(authorizationStatus == AuthorizationStatus.REVOKED ? now : null)
                .displayStatus(displayStatus.name())
                .acceptStatus(acceptStatus.name())
                .pauseReason(null)
                .pauseStartTime(null)
                .description(description)
                .createBy(operator)
                .createTime(nowDate)
                .modifyBy(operator)
                .modifyTime(nowDate)
                .rowVersion(1)
                .rowValid(true)
                .build();
        serviceNetworkMapper.insert(archive);
        replaceCapabilities(archive.getId(), capabilities, operator, nowDate);
        capabilityConfigService.warnMissingCapabilityCodes(capabilities);
        return toMptVo(archive, orgLookup, capabilities);
    }

    /**
     * 修改售后网点档案（授权/有效期、展示、服务能力；rowVersion 必填乐观锁）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceNetworkMptVo update(String dealershipCode, ServiceNetworkUpdateVo request) {
        String code = normalizeDealershipCode(dealershipCode);
        if (request == null) {
            throw invalidParam("请求体不能为空");
        }
        Integer expectedRowVersion = requireRowVersion(request.getRowVersion());
        ServiceNetworkPo existing = requireActiveArchive(code);
        assertRowVersionMatch(existing, expectedRowVersion);

        AuthorizationStatus authorizationStatus = request.getAuthorizationStatus() == null
                ? requireExistingAuthorizationStatus(existing)
                : parseAuthorizationStatus(request.getAuthorizationStatus());
        DisplayStatus displayStatus = request.getDisplayStatus() == null
                ? requireExistingDisplayStatus(existing)
                : parseDisplayStatus(request.getDisplayStatus());
        LocalDate start = request.getAuthorizationStartDate();
        LocalDate end = request.getAuthorizationEndDate();
        validateAuthorizationPeriod(authorizationStatus, start, end);
        List<String> capabilities = request.getCapabilityCodes() == null
                ? loadCapabilityCodes(existing.getId())
                : capabilityConfigService.validateAndNormalizeCodes(request.getCapabilityCodes());
        String description = request.getDescription() == null
                ? existing.getDescription()
                : normalizeDescription(request.getDescription());

        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        Date nowDate = toDate(now);
        String operator = currentOperator();
        LocalDateTime grantedAt = existing.getAuthorizationGrantedAt();
        LocalDateTime revokedAt = existing.getAuthorizationRevokedAt();
        if (authorizationStatus == AuthorizationStatus.AUTHORIZED) {
            if (!AuthorizationStatus.AUTHORIZED.name().equals(existing.getAuthorizationStatus()) || grantedAt == null) {
                grantedAt = now;
            }
        } else if (authorizationStatus == AuthorizationStatus.REVOKED) {
            if (!AuthorizationStatus.REVOKED.name().equals(existing.getAuthorizationStatus())) {
                revokedAt = now;
            }
        }
        ServiceNetworkPo updatePo = ServiceNetworkPo.builder()
                .id(existing.getId())
                .authorizationStatus(authorizationStatus.name())
                .authorizationStartDate(start)
                .authorizationEndDate(end)
                .authorizationGrantedAt(grantedAt)
                .authorizationRevokedAt(revokedAt)
                .displayStatus(displayStatus.name())
                .description(description)
                .modifyBy(operator)
                .modifyTime(nowDate)
                .build();
        int rows = serviceNetworkMapper.updateArchiveWithVersion(updatePo, expectedRowVersion);
        if (rows <= 0) {
            throw rowVersionConflict();
        }
        replaceCapabilities(existing.getId(), capabilities, operator, nowDate);
        ServiceNetworkPo latest = requireActiveArchive(code);
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        capabilityConfigService.warnMissingCapabilityCodes(capabilities);
        return toMptVo(latest, orgLookup, capabilities);
    }

    /**
     * 临时暂停接单（仅 ACCEPTING -> PAUSED；pauseReason 必填 1~255；rowVersion 必填乐观锁）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceNetworkMptVo pause(String dealershipCode, ServiceNetworkPauseVo request) {
        String code = normalizeDealershipCode(dealershipCode);
        if (request == null) {
            throw invalidParam("请求体不能为空");
        }
        Integer expectedRowVersion = requireRowVersion(request.getRowVersion());
        ServiceNetworkPo existing = requireActiveArchive(code);
        assertRowVersionMatch(existing, expectedRowVersion);
        AcceptStatus current = requireExistingAcceptStatus(existing);
        ServiceNetworkAcceptStateMachine.assertCanPause(current);
        String pauseReason = validatePauseReason(request.getPauseReason());
        LocalDateTime pauseStartTime = request.getPauseStartTime() == null
                ? LocalDateTime.now(BUSINESS_ZONE)
                : request.getPauseStartTime();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        Date nowDate = toDate(now);
        String operator = currentOperator();
        int rows = serviceNetworkMapper.pauseAcceptWithVersion(existing.getId(), pauseReason, pauseStartTime,
                operator, nowDate, expectedRowVersion);
        if (rows <= 0) {
            throw rowVersionConflict();
        }
        ServiceNetworkPo latest = requireActiveArchive(code);
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        List<String> capabilities = loadCapabilityCodes(latest.getId());
        return toMptVo(latest, orgLookup, capabilities);
    }

    /**
     * 恢复接单（仅 PAUSED/UNAVAILABLE -> ACCEPTING；清空暂停原因/时间；rowVersion 必填乐观锁）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceNetworkMptVo resume(String dealershipCode, ServiceNetworkResumeVo request) {
        String code = normalizeDealershipCode(dealershipCode);
        if (request == null) {
            throw invalidParam("请求体不能为空");
        }
        Integer expectedRowVersion = requireRowVersion(request.getRowVersion());
        ServiceNetworkPo existing = requireActiveArchive(code);
        assertRowVersionMatch(existing, expectedRowVersion);
        AcceptStatus current = requireExistingAcceptStatus(existing);
        ServiceNetworkAcceptStateMachine.assertCanResume(current);
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        Date nowDate = toDate(now);
        String operator = currentOperator();
        int rows = serviceNetworkMapper.resumeAcceptWithVersion(existing.getId(), operator, nowDate,
                expectedRowVersion);
        if (rows <= 0) {
            throw rowVersionConflict();
        }
        ServiceNetworkPo latest = requireActiveArchive(code);
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        List<String> capabilities = loadCapabilityCodes(latest.getId());
        return toMptVo(latest, orgLookup, capabilities);
    }

    /**
     * 查询启用服务能力配置项（未配置启用项返回空数组）。
     */
    public List<ServiceNetworkCapabilityVo> listCapabilities() {
        return capabilityConfigService.listEnabledCapabilities();
    }

    // ==================== Mobile 契约基线 ====================

    /**
     * 移动端可见网点列表（无定位兼容重载，等价 lng/lat/radiusMeters 全空）：
     * 仅 effectiveVisible=true，保持既有排序与字段，distanceMeters=null；
     * ORG 整体故障返回明确上游不可用（不伪装空列表）。
     */
    public List<ServiceNetworkAppVo> listVisibleForMobile() {
        return listVisibleForMobile(null, null, null);
    }

    /**
     * 移动端可见网点列表（AFS-ASC-DSN-CR-002 §3）：
     * 无可选定位参数时走既有全量行为（distanceMeters=null）；
     * 带合法 lng/lat（及可选 radiusMeters）时在 effectiveVisible 候选上按 WGS84 椭球测距，
     * 仅返回坐标合法可算且 distanceMeters <= radiusMeters 的网点，
     * 按 distanceMeters 升序、同距 dealershipCode 升序稳定排序。
     * 个别门店坐标缺失/非法仅记录 WARN 并排除，不使整单失败；ORG 上游不可用仍 501005。
     */
    public List<ServiceNetworkAppVo> listVisibleForMobile(String lng, String lat, String radiusMeters) {
        MobileNearbyQuery query = MobileNearbyQuery.parse(lng, lat, radiusMeters);
        LambdaQueryWrapper<ServiceNetworkPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ServiceNetworkPo::getDisplayStatus, DisplayStatus.SHOW.name())
                .eq(ServiceNetworkPo::getAuthorizationStatus, AuthorizationStatus.AUTHORIZED.name())
                .orderByDesc(ServiceNetworkPo::getId);
        List<ServiceNetworkPo> archives = serviceNetworkMapper.selectList(wrapper);
        if (archives == null || archives.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> codes = archives.stream().map(ServiceNetworkPo::getDealershipCode).toList();
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(codes);
        if (!orgLookup.isAvailable()) {
            log.warn("移动端服务网络列表查询 EDD-ORG 上游不可用，拒绝以空列表伪装无网点（定位查询={}）",
                    query.hasLocation());
            throw new AscException(AscErrorCode.DEALERSHIP_BASE_UNAVAILABLE,
                    "门店基础资料服务暂不可用，请稍后重试");
        }
        Map<Long, List<String>> capabilityMap = loadCapabilitiesMap(archives);
        warnMissingCapabilities(capabilityMap.values());
        List<ServiceNetworkAppVo> result = new ArrayList<>();
        for (ServiceNetworkPo archive : archives) {
            ServiceNetworkEvaluation evaluation = statusEvaluator.evaluate(archive, orgLookup);
            if (!evaluation.isEffectiveVisible()) {
                continue;
            }
            DealershipExService record = orgLookup.find(archive.getDealershipCode());
            if (record == null) {
                continue;
            }
            List<String> capabilities = capabilityMap.getOrDefault(archive.getId(), Collections.emptyList());
            if (!query.hasLocation()) {
                result.add(toAppVo(archive, record, evaluation, capabilities, null));
                continue;
            }
            GeoDistanceCalculator.DistanceCalculation calculation = GeoDistanceCalculator.calculateDistanceMeters(
                    query.getLongitude().doubleValue(), query.getLatitude().doubleValue(),
                    record.getLon(), record.getLat());
            if (!calculation.isComputable()) {
                log.warn("移动端附近网点查询排除坐标不可计算门店，门店代码[{}]，原因[{}]",
                        archive.getDealershipCode(), calculation.getFailureReason());
                continue;
            }
            long distanceMeters = calculation.getDistanceMeters();
            if (distanceMeters > query.getRadiusMeters()) {
                continue;
            }
            result.add(toAppVo(archive, record, evaluation, capabilities, distanceMeters));
        }
        if (query.hasLocation()) {
            result.sort(Comparator
                    .comparing(ServiceNetworkAppVo::getDistanceMeters,
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(ServiceNetworkAppVo::getDealershipCode,
                            Comparator.nullsLast(Comparator.naturalOrder())));
        }
        return result;
    }

    /**
     * 移动端可见网点详情：不可见/不存在/未知统一 NOT_FOUND（不泄露隐藏网点状态、不伪造基础资料）。
     */
    public ServiceNetworkAppVo getVisibleDetailForMobile(String dealershipCode) {
        String code = normalizeDealershipCode(dealershipCode);
        ServiceNetworkPo archive = serviceNetworkMapper.selectActiveByDealershipCode(code);
        if (archive == null) {
            throw mobileNotFound();
        }
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        if (!orgLookup.isAvailable()) {
            log.warn("移动端服务网络详情查询 EDD-ORG 上游不可用，门店代码[{}]按 NOT_FOUND 安全缺省", code);
            throw mobileNotFound();
        }
        ServiceNetworkEvaluation evaluation = statusEvaluator.evaluate(archive, orgLookup);
        DealershipExService record = orgLookup.find(code);
        if (!evaluation.isEffectiveVisible() || record == null) {
            throw mobileNotFound();
        }
        List<String> capabilities = loadCapabilityCodes(archive.getId());
        capabilityConfigService.warnMissingCapabilityCodes(capabilities);
        return toAppVo(archive, record, evaluation, capabilities, null);
    }

    // ==================== 内部 Feign 只读状态契约 ====================

    /**
     * 单查服务网络状态（档案不存在返回 SERVICE_NETWORK_NOT_FOUND）。
     */
    public ServiceNetworkStatusExService getNetworkStatus(String dealershipCode) {
        String code = normalizeDealershipCode(dealershipCode);
        ServiceNetworkPo archive = requireActiveArchive(code);
        OrgLookupResult orgLookup = orgDealershipClient.lookupByCodes(List.of(code));
        List<String> capabilities = loadCapabilityCodes(archive.getId());
        return toStatusEx(archive, orgLookup, capabilities);
    }

    /**
     * 批量查询服务网络状态：按去重后的入参顺序返回；缺失/无效档案返回 unknown=true 的安全缺省项。
     */
    public List<ServiceNetworkStatusExService> batchGetNetworkStatus(List<String> dealershipCodes) {
        if (dealershipCodes == null || dealershipCodes.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String raw : dealershipCodes) {
            String code = trimToNull(raw);
            if (code != null) {
                normalized.add(code);
            }
        }
        if (normalized.isEmpty()) {
            return Collections.emptyList();
        }
        List<ServiceNetworkPo> archives = serviceNetworkMapper.selectActiveByDealershipCodes(normalized);
        Map<String, ServiceNetworkPo> archiveByCode = new HashMap<>();
        if (archives != null) {
            for (ServiceNetworkPo archive : archives) {
                if (archive != null && archive.getDealershipCode() != null) {
                    archiveByCode.putIfAbsent(archive.getDealershipCode(), archive);
                }
            }
        }
        List<String> foundCodes = normalized.stream().filter(archiveByCode::containsKey).toList();
        OrgLookupResult orgLookup = foundCodes.isEmpty()
                ? OrgLookupResult.available(Collections.emptyMap())
                : orgDealershipClient.lookupByCodes(foundCodes);
        Map<Long, List<String>> capabilityMap = loadCapabilitiesMap(new ArrayList<>(archiveByCode.values()));
        List<ServiceNetworkStatusExService> result = new ArrayList<>(normalized.size());
        for (String code : normalized) {
            ServiceNetworkPo archive = archiveByCode.get(code);
            if (archive == null) {
                result.add(unknownStatus(code, statusEvaluator.now()));
            } else {
                result.add(toStatusEx(archive, orgLookup,
                        capabilityMap.getOrDefault(archive.getId(), Collections.emptyList())));
            }
        }
        return result;
    }

    // ==================== 内部装配与校验 ====================

    private ServiceNetworkMptVo toMptVo(ServiceNetworkPo archive, OrgLookupResult orgLookup,
                                        List<String> capabilities) {
        ServiceNetworkEvaluation evaluation = statusEvaluator.evaluate(archive, orgLookup);
        DealershipExService record = orgLookup != null && orgLookup.isAvailable()
                ? orgLookup.find(archive.getDealershipCode())
                : null;
        return ServiceNetworkMptVo.builder()
                .dealershipCode(archive.getDealershipCode())
                .authorizationStatus(AuthorizationStatus.from(archive.getAuthorizationStatus()))
                .authorizationStartDate(archive.getAuthorizationStartDate())
                .authorizationEndDate(archive.getAuthorizationEndDate())
                .authorizationEffectiveStatus(evaluation.getAuthorizationEffectiveStatus())
                .displayStatus(DisplayStatus.from(archive.getDisplayStatus()))
                .capabilityCodes(capabilities == null ? Collections.emptyList() : capabilities)
                .acceptStatus(AcceptStatus.from(archive.getAcceptStatus()))
                .pauseReason(archive.getPauseReason())
                .pauseStartTime(archive.getPauseStartTime())
                .rowVersion(archive.getRowVersion())
                .baseInfo(evaluation.isBaseUnavailable() ? null : record)
                .baseUnavailable(evaluation.isBaseUnavailable())
                .effectiveVisible(evaluation.isEffectiveVisible())
                .canAcceptOrder(evaluation.isCanAcceptOrder())
                .canInitiateBooking(evaluation.isCanInitiateBooking())
                .displayLabel(evaluation.getDisplayLabel())
                .unknownReason(evaluation.getUnknownReason())
                .build();
    }

    private ServiceNetworkAppVo toAppVo(ServiceNetworkPo archive, DealershipExService record,
                                        ServiceNetworkEvaluation evaluation, List<String> capabilities,
                                        Long distanceMeters) {
        return ServiceNetworkAppVo.builder()
                .dealershipCode(archive.getDealershipCode())
                .name(record.getName())
                .shortName(record.getShortName())
                .address(record.getAddress())
                .lon(record.getLon())
                .lat(record.getLat())
                .provinceCode(record.getProvinceCode())
                .cityCode(record.getCityCode())
                .countyCode(record.getCountyCode())
                .regionCode(record.getRegionCode())
                .areaCode(record.getAreaCode())
                .businessHours(record.getBusinessHours())
                .serviceType(record.getServiceType())
                .capabilityCodes(capabilities == null ? Collections.emptyList() : capabilities)
                .displayStatus(DisplayStatus.from(archive.getDisplayStatus()))
                .acceptStatus(AcceptStatus.from(archive.getAcceptStatus()))
                .displayLabel(evaluation.getDisplayLabel())
                .canAcceptOrder(evaluation.isCanAcceptOrder())
                .canInitiateBooking(evaluation.isCanInitiateBooking())
                .effectiveVisible(evaluation.isEffectiveVisible())
                .distanceMeters(distanceMeters)
                .build();
    }

    private ServiceNetworkStatusExService toStatusEx(ServiceNetworkPo archive, OrgLookupResult orgLookup,
                                                     List<String> capabilities) {
        ServiceNetworkEvaluation evaluation = statusEvaluator.evaluate(archive, orgLookup);
        return ServiceNetworkStatusExService.builder()
                .dealershipCode(archive.getDealershipCode())
                .effectiveVisible(evaluation.isEffectiveVisible())
                .baseEligible(evaluation.isBaseEligible())
                .authEffective(evaluation.isAuthEffective())
                .displayStatus(DisplayStatus.from(archive.getDisplayStatus()))
                .acceptStatus(AcceptStatus.from(archive.getAcceptStatus()))
                .displayLabel(evaluation.getDisplayLabel())
                .canAcceptOrder(evaluation.isCanAcceptOrder())
                .canInitiateBooking(evaluation.isCanInitiateBooking())
                .capabilityCodes(capabilities == null ? Collections.emptyList() : capabilities)
                .unknown(evaluation.isUnknown())
                .evaluatedAt(evaluation.getEvaluatedAt())
                .build();
    }

    private ServiceNetworkStatusExService unknownStatus(String dealershipCode, Instant evaluatedAt) {
        return ServiceNetworkStatusExService.builder()
                .dealershipCode(dealershipCode)
                .effectiveVisible(false)
                .baseEligible(false)
                .authEffective(false)
                .displayStatus(null)
                .acceptStatus(null)
                .displayLabel(null)
                .canAcceptOrder(false)
                .canInitiateBooking(false)
                .capabilityCodes(Collections.emptyList())
                .unknown(true)
                .evaluatedAt(evaluatedAt)
                .build();
    }

    private ServiceNetworkPo requireActiveArchive(String dealershipCode) {
        ServiceNetworkPo archive = serviceNetworkMapper.selectActiveByDealershipCode(dealershipCode);
        if (archive == null) {
            throw new AscException(AscErrorCode.SERVICE_NETWORK_NOT_FOUND,
                    "售后网点档案不存在，门店代码[" + dealershipCode + "]");
        }
        return archive;
    }

    private AscException mobileNotFound() {
        return new AscException(AscErrorCode.SERVICE_NETWORK_NOT_FOUND, "售后网点不存在或不可见");
    }

    private void replaceCapabilities(Long networkId, List<String> capabilities, String operator, Date nowDate) {
        serviceNetworkCapabilityMapper.deleteByNetworkId(networkId);
        if (capabilities == null || capabilities.isEmpty()) {
            return;
        }
        for (String capabilityCode : capabilities) {
            ServiceNetworkCapabilityPo capabilityPo = ServiceNetworkCapabilityPo.builder()
                    .networkId(networkId)
                    .capabilityCode(capabilityCode)
                    .createBy(operator)
                    .createTime(nowDate)
                    .modifyBy(operator)
                    .modifyTime(nowDate)
                    .rowVersion(1)
                    .rowValid(true)
                    .build();
            serviceNetworkCapabilityMapper.insert(capabilityPo);
        }
    }

    private List<String> loadCapabilityCodes(Long networkId) {
        if (networkId == null) {
            return Collections.emptyList();
        }
        List<ServiceNetworkCapabilityPo> capabilityPoList =
                serviceNetworkCapabilityMapper.selectActiveByNetworkId(networkId);
        if (capabilityPoList == null || capabilityPoList.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> codes = new ArrayList<>(capabilityPoList.size());
        for (ServiceNetworkCapabilityPo po : capabilityPoList) {
            if (po != null && po.getCapabilityCode() != null) {
                codes.add(po.getCapabilityCode());
            }
        }
        return codes;
    }

    private Map<Long, List<String>> loadCapabilitiesMap(List<ServiceNetworkPo> archives) {
        Map<Long, List<String>> result = new HashMap<>();
        if (archives == null || archives.isEmpty()) {
            return result;
        }
        List<Long> networkIds = new ArrayList<>();
        for (ServiceNetworkPo archive : archives) {
            if (archive != null && archive.getId() != null) {
                networkIds.add(archive.getId());
            }
        }
        if (networkIds.isEmpty()) {
            return result;
        }
        List<ServiceNetworkCapabilityPo> capabilityPoList =
                serviceNetworkCapabilityMapper.selectActiveByNetworkIds(networkIds);
        if (capabilityPoList == null || capabilityPoList.isEmpty()) {
            return result;
        }
        for (ServiceNetworkCapabilityPo po : capabilityPoList) {
            if (po == null || po.getNetworkId() == null || po.getCapabilityCode() == null) {
                continue;
            }
            result.computeIfAbsent(po.getNetworkId(), key -> new ArrayList<>()).add(po.getCapabilityCode());
        }
        return result;
    }

    private void warnMissingCapabilities(Collection<List<String>> capabilityLists) {
        if (capabilityLists == null || capabilityLists.isEmpty()) {
            return;
        }
        Set<String> allCodes = new LinkedHashSet<>();
        for (List<String> codes : capabilityLists) {
            if (codes != null) {
                allCodes.addAll(codes);
            }
        }
        if (!allCodes.isEmpty()) {
            capabilityConfigService.warnMissingCapabilityCodes(allCodes);
        }
    }

    private String normalizeDealershipCode(String raw) {
        String code = trimToNull(raw);
        if (code == null) {
            throw invalidParam("门店代码不能为空");
        }
        if (code.length() > MAX_DEALERSHIP_CODE_LENGTH) {
            throw invalidParam("门店代码长度不能超过" + MAX_DEALERSHIP_CODE_LENGTH);
        }
        return code;
    }

    private Integer requireRowVersion(Integer rowVersion) {
        if (rowVersion == null || rowVersion < 1) {
            throw invalidParam("rowVersion 必填且必须为正整数");
        }
        return rowVersion;
    }

    private void assertRowVersionMatch(ServiceNetworkPo existing, Integer expectedRowVersion) {
        if (existing.getRowVersion() == null || !existing.getRowVersion().equals(expectedRowVersion)) {
            throw rowVersionConflict();
        }
    }

    private AscException rowVersionConflict() {
        return new AscException(AscErrorCode.ROW_VERSION_CONFLICT, "数据已被更新，请刷新后重试");
    }

    private AscException invalidParam(String detail) {
        return new AscException(CommonErrorCode.INVALID_PARAM, detail);
    }

    private AuthorizationStatus parseAuthorizationStatus(String value) {
        AuthorizationStatus status = AuthorizationStatus.from(value);
        if (status == null) {
            throw invalidParam("授权状态取值非法，仅支持 UNAUTHORIZED/AUTHORIZED/REVOKED");
        }
        return status;
    }

    private AuthorizationStatus parseAuthorizationStatusOrDefault(String value, AuthorizationStatus defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return parseAuthorizationStatus(value);
    }

    private DisplayStatus parseDisplayStatus(String value) {
        DisplayStatus status = DisplayStatus.from(value);
        if (status == null) {
            throw invalidParam("展示状态取值非法，仅支持 SHOW/HIDDEN");
        }
        return status;
    }

    private DisplayStatus parseDisplayStatusOrDefault(String value, DisplayStatus defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return parseDisplayStatus(value);
    }

    private AcceptStatus parseCreateAcceptStatus(String value) {
        if (value == null || value.isBlank()) {
            return AcceptStatus.UNAVAILABLE;
        }
        AcceptStatus status = AcceptStatus.from(value);
        if (status == null) {
            throw invalidParam("接单状态取值非法，仅支持 ACCEPTING/PAUSED/UNAVAILABLE");
        }
        if (status == AcceptStatus.PAUSED) {
            throw new AscException(AscErrorCode.ACCEPT_STATUS_TRANSITION_INVALID,
                    "新建档案不可直接设置为 PAUSED，请使用暂停接单操作");
        }
        return status;
    }

    private AuthorizationStatus requireExistingAuthorizationStatus(ServiceNetworkPo existing) {
        AuthorizationStatus status = AuthorizationStatus.from(existing.getAuthorizationStatus());
        if (status == null) {
            throw invalidParam("当前档案授权状态无法识别，请明确传入有效授权状态");
        }
        return status;
    }

    private DisplayStatus requireExistingDisplayStatus(ServiceNetworkPo existing) {
        DisplayStatus status = DisplayStatus.from(existing.getDisplayStatus());
        if (status == null) {
            throw invalidParam("当前档案展示状态无法识别，请明确传入有效展示状态");
        }
        return status;
    }

    private AcceptStatus requireExistingAcceptStatus(ServiceNetworkPo existing) {
        AcceptStatus status = AcceptStatus.from(existing.getAcceptStatus());
        if (status == null) {
            throw new AscException(AscErrorCode.ACCEPT_STATUS_TRANSITION_INVALID,
                    "当前接单状态无法识别，不允许执行接单状态操作");
        }
        return status;
    }

    private void validateAuthorizationPeriod(AuthorizationStatus status, LocalDate start, LocalDate end) {
        if (status == AuthorizationStatus.AUTHORIZED && (start == null || end == null)) {
            throw new AscException(AscErrorCode.AUTHORIZATION_PERIOD_INVALID,
                    "已授权状态授权起止日期必填");
        }
        if (start != null || end != null) {
            if (start == null || end == null) {
                throw new AscException(AscErrorCode.AUTHORIZATION_PERIOD_INVALID,
                        "授权起止日期必须成对填写");
            }
            if (end.isBefore(start)) {
                throw new AscException(AscErrorCode.AUTHORIZATION_PERIOD_INVALID,
                        "授权结束日期不能早于开始日期");
            }
        }
    }

    private String validatePauseReason(String rawReason) {
        if (rawReason == null) {
            throw new AscException(AscErrorCode.PAUSE_REASON_REQUIRED, "暂停接单原因不能为空");
        }
        String reason = rawReason.trim();
        if (reason.isEmpty()) {
            throw new AscException(AscErrorCode.PAUSE_REASON_REQUIRED, "暂停接单原因不能为空");
        }
        if (reason.length() > MAX_PAUSE_REASON_LENGTH) {
            throw new AscException(AscErrorCode.PAUSE_REASON_REQUIRED, "暂停接单原因长度不能超过255");
        }
        if (XssValidator.containsHtml(reason)) {
            throw invalidParam("暂停接单原因包含非法内容");
        }
        return reason;
    }

    private String normalizeDescription(String rawDescription) {
        String description = trimToNull(rawDescription);
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw invalidParam("描述长度不能超过" + MAX_DESCRIPTION_LENGTH);
        }
        return description;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Date toDate(LocalDateTime dateTime) {
        return Date.from(dateTime.atZone(BUSINESS_ZONE).toInstant());
    }

    private String currentOperator() {
        try {
            String username = SecurityUtils.getUsername();
            return username == null || username.isBlank() ? "system" : username;
        } catch (Exception e) {
            return "system";
        }
    }
}
