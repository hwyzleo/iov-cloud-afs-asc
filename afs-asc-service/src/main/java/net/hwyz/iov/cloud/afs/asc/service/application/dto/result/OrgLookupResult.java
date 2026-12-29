package net.hwyz.iov.cloud.afs.asc.service.application.dto.result;

import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * EDD-ORG 批量查询解析结果。
 * <p>
 * available=false 表示上游故障/超时/fallback null（结果未知，不得解释为无门店）；
 * available=true 时 records 中缺失某 code 表示该门店不存在或已逻辑删除（row_valid≠1）。
 *
 * @author hwyz_leo
 */
public final class OrgLookupResult {

    private final boolean available;
    private final Map<String, DealershipExService> records;

    private OrgLookupResult(boolean available, Map<String, DealershipExService> records) {
        this.available = available;
        this.records = Collections.unmodifiableMap(new LinkedHashMap<>(records));
    }

    public static OrgLookupResult available(Map<String, DealershipExService> records) {
        return new OrgLookupResult(true, records == null ? Collections.emptyMap() : records);
    }

    public static OrgLookupResult unavailable() {
        return new OrgLookupResult(false, Collections.emptyMap());
    }

    public boolean isAvailable() {
        return available;
    }

    /**
     * 按门店代码取 ORG 记录（仅 available=true 时可查询）。
     *
     * @param dealershipCode 门店代码
     * @return ORG 记录，缺失返回 null
     */
    public DealershipExService find(String dealershipCode) {
        if (!available || dealershipCode == null) {
            return null;
        }
        return records.get(dealershipCode);
    }

    public Map<String, DealershipExService> getRecords() {
        return records;
    }
}
