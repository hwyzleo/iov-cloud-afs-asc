package net.hwyz.iov.cloud.afs.asc.service.application.service;

import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.edd.dict.api.service.DictionaryService;
import net.hwyz.iov.cloud.edd.dict.api.vo.response.DictionaryResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 服务能力字典服务（Q6：EDD-DICT 字典驱动，不硬编码最终业务枚举）。
 * <p>
 * 规则（AFS-ASC-DSN-CR-001 §4.2/§6.1）：
 * <ul>
 *   <li>字典未配置/为空/查询失败时，能力字典接口返回空数组 []，写入仅做结构校验，不阻断；</li>
 *   <li>字典已配置（返回非空启用项）时，写入编码必须为启用字典项之一，否则 CAPABILITY_CODE_INVALID；</li>
 *   <li>查询展示缺项时以 code 原值回退并记录告警；字典故障不影响授权/展示/接单判定。</li>
 * </ul>
 *
 * @author hwyz_leo
 */
@Slf4j
@Service
public class CapabilityDictionaryService {

    private static final Pattern CAPABILITY_CODE_PATTERN =
            Pattern.compile(ServiceNetworkConstants.CAPABILITY_CODE_REGEX);

    private final DictionaryService dictionaryService;
    private final String dictionaryCode;

    public CapabilityDictionaryService(
            DictionaryService dictionaryService,
            @Value("${asc.service-network.capability-dictionary-code:afs_service_capability}")
            String dictionaryCode) {
        this.dictionaryService = dictionaryService;
        this.dictionaryCode = dictionaryCode == null || dictionaryCode.isBlank()
                ? ServiceNetworkConstants.DEFAULT_CAPABILITY_DICTIONARY_CODE
                : dictionaryCode.trim();
    }

    /**
     * 返回启用字典项（{code,label,sort}），按 sort 升序、code 升序；未配置/失败返回空数组。
     *
     * @return 启用字典项列表
     */
    public List<ServiceNetworkCapabilityVo> listEnabledCapabilities() {
        return parseOptions(safeGetItems());
    }

    /**
     * 校验并规范化能力编码集合：始终做结构校验；字典已配置（非空启用项）时校验必须命中启用项。
     *
     * @param rawCodes 原始编码集合
     * @return trim、去重、保持顺序后的编码列表
     */
    public List<String> validateAndNormalizeCodes(List<String> rawCodes) {
        if (rawCodes == null || rawCodes.isEmpty()) {
            return new ArrayList<>();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String rawCode : rawCodes) {
            String code = normalizeStructuralCode(rawCode);
            normalized.add(code);
        }
        List<ServiceNetworkCapabilityVo> options = listEnabledCapabilities();
        if (!options.isEmpty()) {
            Set<String> enabledCodes = new LinkedHashSet<>();
            for (ServiceNetworkCapabilityVo option : options) {
                enabledCodes.add(option.getCode());
            }
            for (String code : normalized) {
                if (!enabledCodes.contains(code)) {
                    throw new AscException(AscErrorCode.CAPABILITY_CODE_INVALID,
                            "服务能力编码[" + code + "]不在已启用字典项内");
                }
            }
        }
        return new ArrayList<>(normalized);
    }

    /**
     * 查询展示能力编码标签：字典缺项回退 code 原值并记录告警；字典未配置/故障时全部回退 code。
     *
     * @param codes 能力编码列表
     * @return code -> label（保持输入顺序）
     */
    public Map<String, String> resolveCapabilityLabels(List<String> codes) {
        Map<String, String> result = new LinkedHashMap<>();
        if (codes == null || codes.isEmpty()) {
            return result;
        }
        List<ServiceNetworkCapabilityVo> options = listEnabledCapabilities();
        Map<String, String> labelByCode = new HashMap<>();
        for (ServiceNetworkCapabilityVo option : options) {
            labelByCode.put(option.getCode(), option.getLabel());
        }
        for (String rawCode : codes) {
            if (rawCode == null) {
                continue;
            }
            String code = rawCode.trim();
            if (code.isEmpty()) {
                continue;
            }
            String label = labelByCode.get(code);
            if (label == null || label.isBlank()) {
                if (!options.isEmpty()) {
                    log.warn("服务能力字典[{}]缺少编码[{}]，展示回退为原编码", dictionaryCode, code);
                }
                result.put(code, code);
            } else {
                result.put(code, label);
            }
        }
        return result;
    }

    /**
     * 对查询展示的能力编码做字典缺项告警（缺项以 code 原值展示，不抛异常、不影响判定）。
     *
     * @param codes 能力编码集合
     */
    public void warnMissingCapabilityCodes(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return;
        }
        resolveCapabilityLabels(new ArrayList<>(codes));
    }

    private String normalizeStructuralCode(String rawCode) {
        if (rawCode == null) {
            throw new AscException(AscErrorCode.CAPABILITY_CODE_INVALID, "服务能力编码不能为空");
        }
        String code = rawCode.trim();
        if (code.isEmpty()) {
            throw new AscException(AscErrorCode.CAPABILITY_CODE_INVALID, "服务能力编码不能为空");
        }
        if (code.length() > ServiceNetworkConstants.MAX_CAPABILITY_CODE_LENGTH
                || !CAPABILITY_CODE_PATTERN.matcher(code).matches()) {
            throw new AscException(AscErrorCode.CAPABILITY_CODE_INVALID,
                    "服务能力编码[" + code + "]格式非法，需为 1-32 位字母/数字/下划线/连字符");
        }
        return code;
    }

    private List<Map<String, Object>> safeGetItems() {
        if (dictionaryService == null) {
            return Collections.emptyList();
        }
        DictionaryResponse response;
        try {
            response = dictionaryService.getDictionary(dictionaryCode);
        } catch (Exception e) {
            log.warn("调用 EDD-DICT 获取服务能力字典[{}]失败，能力字典降级为空数组: {}",
                    dictionaryCode, e.getClass().getSimpleName());
            return Collections.emptyList();
        }
        if (response == null) {
            log.info("EDD-DICT 服务能力字典[{}]未配置或降级返回 null，能力字典按空数组降级", dictionaryCode);
            return Collections.emptyList();
        }
        List<Map<String, Object>> items = response.getItems();
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> copy = new ArrayList<>();
        for (Map<String, Object> item : items) {
            if (item != null) {
                copy.add(item);
            }
        }
        return copy;
    }

    private List<ServiceNetworkCapabilityVo> parseOptions(List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, ServiceNetworkCapabilityVo> byCode = new LinkedHashMap<>();
        for (Map<String, Object> item : items) {
            if (item == null || !isEnabledItem(item.get("enable"))) {
                continue;
            }
            String code = firstNonBlank(item, "code", "value", "dictValue", "itemCode");
            if (code == null) {
                continue;
            }
            String label = firstNonBlank(item, "label", "name", "dictLabel", "itemLabel");
            if (label == null) {
                label = code;
            }
            Integer sort = parseSort(firstPresent(item, "sort", "sortOrder", "orderNum"));
            ServiceNetworkCapabilityVo vo = ServiceNetworkCapabilityVo.builder()
                    .code(code)
                    .label(label)
                    .sort(sort)
                    .build();
            byCode.putIfAbsent(code, vo);
        }
        List<ServiceNetworkCapabilityVo> options = new ArrayList<>(byCode.values());
        options.sort(Comparator
                .comparing((ServiceNetworkCapabilityVo vo) -> vo.getSort() == null ? Integer.MAX_VALUE : vo.getSort())
                .thenComparing(ServiceNetworkCapabilityVo::getCode));
        return options;
    }

    private static boolean isEnabledItem(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        String text = value.toString().trim().toLowerCase(Locale.ROOT);
        return !("0".equals(text) || "false".equals(text) || "no".equals(text) || "disabled".equals(text));
    }

    private static Object firstPresent(Map<String, Object> item, String... keys) {
        for (String key : keys) {
            if (item.containsKey(key) && item.get(key) != null) {
                return item.get(key);
            }
        }
        return null;
    }

    private static String firstNonBlank(Map<String, Object> item, String... keys) {
        for (String key : keys) {
            Object value = item.get(key);
            if (value != null) {
                String text = value.toString().trim();
                if (!text.isEmpty()) {
                    return text;
                }
            }
        }
        return null;
    }

    private static Integer parseSort(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
