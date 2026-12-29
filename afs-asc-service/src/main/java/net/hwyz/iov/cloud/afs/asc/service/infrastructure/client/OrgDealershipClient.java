package net.hwyz.iov.cloud.afs.asc.service.infrastructure.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.service.application.dto.result.OrgLookupResult;
import net.hwyz.iov.cloud.edd.org.api.service.OrgDealershipService;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * EDD-ORG 门店基础资料读适配器。
 * <p>
 * 统一优先使用批量契约 {@code getDealershipsByCodes}（单店使用单元素 batch）：
 * 成功返回列表可用于区分「不存在/记录无效（列表缺失）」与「上游故障/未知（fallback null 或异常）」。
 * 单次查询超过 200 个代码时按 200 分片并合并；任一分片失败即整体视为上游不可用（避免把缺失误判为无效）。
 *
 * @author hwyz_leo
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrgDealershipClient {

    private final OrgDealershipService orgDealershipService;

    /**
     * 批量查询 ORG 门店基础资料（分片 <= 200）。
     *
     * @param rawCodes 门店代码集合
     * @return 查询结果（available=false 表示上游故障/未知）
     */
    public OrgLookupResult lookupByCodes(Collection<String> rawCodes) {
        if (rawCodes == null || rawCodes.isEmpty()) {
            return OrgLookupResult.available(Map.of());
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String raw : rawCodes) {
            if (raw == null) {
                continue;
            }
            String code = raw.trim();
            if (!code.isEmpty()) {
                normalized.add(code);
            }
        }
        if (normalized.isEmpty()) {
            return OrgLookupResult.available(Map.of());
        }
        List<String> codes = new ArrayList<>(normalized);
        Map<String, DealershipExService> records = new HashMap<>();
        for (int from = 0; from < codes.size(); from += ServiceNetworkConstants.ORG_BATCH_LIMIT) {
            int to = Math.min(from + ServiceNetworkConstants.ORG_BATCH_LIMIT, codes.size());
            List<String> chunk = codes.subList(from, to);
            List<DealershipExService> response;
            try {
                response = orgDealershipService.getDealershipsByCodes(new ArrayList<>(chunk));
            } catch (Exception e) {
                log.warn("EDD-ORG 批量门店基础资料查询异常（上游故障/未知），门店代码数量[{}]，原因[{}]",
                        chunk.size(), e.getClass().getSimpleName());
                return OrgLookupResult.unavailable();
            }
            if (response == null) {
                log.warn("EDD-ORG 批量门店基础资料查询返回 null（降级/上游故障/未知），门店代码数量[{}]", chunk.size());
                return OrgLookupResult.unavailable();
            }
            for (DealershipExService record : response) {
                if (record == null) {
                    continue;
                }
                String code = record.getCode();
                if (code == null || code.isBlank()) {
                    continue;
                }
                records.putIfAbsent(code.trim(), record);
            }
        }
        return OrgLookupResult.available(records);
    }

    /**
     * 单查支持场景（不用于区分不存在与上游故障：两者均可能返回 null；需区分时使用 batch）。
     *
     * @param dealershipCode 门店代码
     * @return ORG 记录或 null（不存在/无效或上游故障）
     */
    public DealershipExService getByCode(String dealershipCode) {
        if (dealershipCode == null || dealershipCode.isBlank()) {
            return null;
        }
        try {
            return orgDealershipService.getByCode(dealershipCode.trim());
        } catch (Exception e) {
            log.warn("EDD-ORG 单查门店基础资料异常，门店代码[{}]，原因[{}]",
                    dealershipCode, e.getClass().getSimpleName());
            return null;
        }
    }
}
