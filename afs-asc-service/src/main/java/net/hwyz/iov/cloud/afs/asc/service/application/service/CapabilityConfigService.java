package net.hwyz.iov.cloud.afs.asc.service.application.service;

import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.service.application.config.ServiceNetworkCapabilityProperties;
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
 * 服务能力配置服务（AFS-ASC-REQ/DSN-CR-001：能力清单由 Nacos 配置 {@code asc.service-network.capabilities} 驱动）。
 * <p>
 * 规则：
 * <ul>
 *   <li>配置未提供（属性为 null）时使用代码内置默认 10 项能力；配置显式为空列表 [] 时视为空能力清单；</li>
 *   <li>配置非空（存在启用项）时，写入编码必须为启用项之一，否则 CAPABILITY_CODE_INVALID(501010)；</li>
 *   <li>配置为空/缺失/仅禁用项时，写入仅做结构校验，不阻断；</li>
 *   <li>展示 label 从全部配置项（含 enabled=false 历史项）解析，缺项回退原 code 并 warn，不抛异常；</li>
 *   <li>非法项忽略并 warn、重复 code 保留首个并 warn、label 缺失回退 code、sort 缺失按大数排在末尾。</li>
 * </ul>
 *
 * @author hwyz_leo
 */
@Slf4j
@Service
public class CapabilityConfigService {

    private static final Pattern CAPABILITY_CODE_PATTERN =
            Pattern.compile(ServiceNetworkConstants.CAPABILITY_CODE_REGEX);

    /** sort 缺省值：排在所有显式 sort 之后（同 sort 再按 code 升序） */
    private static final int DEFAULT_SORT = Integer.MAX_VALUE;

    private static final List<CapabilityEntry> DEFAULT_CAPABILITIES = List.of(
            entry("MAINTENANCE", "保养", 1),
            entry("MECHANICAL_REPAIR", "机电维修", 2),
            entry("SHEET_METAL", "钣金", 3),
            entry("PAINT", "喷漆", 4),
            entry("ACCIDENT_REPAIR", "事故车维修", 5),
            entry("EV_HIGH_VOLTAGE", "三电/高压电维修", 6),
            entry("ROADSIDE_ASSIST", "道路救援", 7),
            entry("TIRE_SERVICE", "轮胎服务", 8),
            entry("CAR_WASH", "洗车美容", 9),
            entry("WARRANTY_CLAIM", "质保索赔", 10));

    private final ServiceNetworkCapabilityProperties properties;

    public CapabilityConfigService(ServiceNetworkCapabilityProperties properties) {
        this.properties = properties;
    }

    /**
     * 返回启用能力项（{code,label,sort}），按 sort 升序、code 升序；无启用项返回空数组。
     *
     * @return 启用能力项列表
     */
    public List<ServiceNetworkCapabilityVo> listEnabledCapabilities() {
        List<ServiceNetworkCapabilityVo> options = new ArrayList<>();
        for (CapabilityEntry entry : safeEntries()) {
            if (!entry.enabled()) {
                continue;
            }
            options.add(ServiceNetworkCapabilityVo.builder()
                    .code(entry.code())
                    .label(entry.label())
                    .sort(entry.sort())
                    .build());
        }
        options.sort(Comparator
                .comparing((ServiceNetworkCapabilityVo vo) -> vo.getSort() == null ? DEFAULT_SORT : vo.getSort())
                .thenComparing(ServiceNetworkCapabilityVo::getCode));
        return options;
    }

    /**
     * 校验并规范化能力编码集合：始终做结构校验；存在启用配置项时编码必须命中启用项。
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
            normalized.add(normalizeStructuralCode(rawCode));
        }
        Set<String> enabledCodes = new LinkedHashSet<>();
        for (CapabilityEntry entry : safeEntries()) {
            if (entry.enabled()) {
                enabledCodes.add(entry.code());
            }
        }
        if (!enabledCodes.isEmpty()) {
            for (String code : normalized) {
                if (!enabledCodes.contains(code)) {
                    throw new AscException(AscErrorCode.CAPABILITY_CODE_INVALID,
                            "服务能力编码[" + code + "]不在已启用服务能力配置项内");
                }
            }
        }
        return new ArrayList<>(normalized);
    }

    /**
     * 查询展示能力编码标签：从全部配置项（含 enabled=false 历史项）解析，缺项回退 code 原值并 warn。
     *
     * @param codes 能力编码列表
     * @return code -> label（保持输入顺序）
     */
    public Map<String, String> resolveCapabilityLabels(List<String> codes) {
        Map<String, String> result = new LinkedHashMap<>();
        if (codes == null || codes.isEmpty()) {
            return result;
        }
        Map<String, String> labelByCode = new HashMap<>();
        for (CapabilityEntry entry : safeEntries()) {
            labelByCode.putIfAbsent(entry.code(), entry.label());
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
                log.warn("服务能力配置[{}]缺少编码[{}]，展示回退为原编码",
                        ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, code);
                result.put(code, code);
            } else {
                result.put(code, label);
            }
        }
        return result;
    }

    /**
     * 对查询展示的能力编码做缺项告警（缺项以 code 原值展示，不抛异常、不影响判定）。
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

    /**
     * 读取并解析配置，保证不抛出未捕获异常：
     * 属性未提供（null）使用默认 10 项；显式空列表返回空；读取/解析异常降级为空列表。
     */
    private List<CapabilityEntry> safeEntries() {
        List<Map<String, Object>> raw;
        try {
            raw = properties == null ? null : properties.getCapabilities();
        } catch (Exception e) {
            log.warn("读取服务能力配置[{}]异常，按空能力清单降级: {}",
                    ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, e.getClass().getSimpleName());
            return Collections.emptyList();
        }
        if (raw == null) {
            log.debug("服务能力配置[{}]未提供，使用内置默认 {} 项能力",
                    ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, DEFAULT_CAPABILITIES.size());
            return DEFAULT_CAPABILITIES;
        }
        try {
            return parseEntries(raw);
        } catch (Exception e) {
            log.warn("解析服务能力配置[{}]异常，按空能力清单降级: {}",
                    ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, e.getClass().getSimpleName());
            return Collections.emptyList();
        }
    }

    private List<CapabilityEntry> parseEntries(List<Map<String, Object>> raw) {
        if (raw.isEmpty()) {
            return Collections.emptyList();
        }
        List<CapabilityEntry> entries = new ArrayList<>();
        Set<String> seenCodes = new LinkedHashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            Map<String, Object> map = raw.get(i);
            int position = i + 1;
            if (map == null) {
                log.warn("服务能力配置[{}]第 {} 项为空，已忽略",
                        ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, position);
                continue;
            }
            String rawCode = stringValue(map.get("code"));
            String code = rawCode == null ? null : rawCode.trim();
            if (code == null || code.isEmpty() || !CAPABILITY_CODE_PATTERN.matcher(code).matches()) {
                log.warn("服务能力配置[{}]第 {} 项 code[{}]缺失或格式非法，已忽略",
                        ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, position, rawCode);
                continue;
            }
            if (!seenCodes.add(code)) {
                log.warn("服务能力配置[{}]存在重复 code[{}]，保留首个并忽略第 {} 项",
                        ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, code, position);
                continue;
            }
            String label = stringValue(map.get("label"));
            if (label == null || label.isBlank()) {
                label = code;
            } else {
                label = label.trim();
            }
            Integer sort = parseSort(map.get("sort"), position);
            boolean enabled = parseEnabled(map.get("enabled"), code);
            entries.add(new CapabilityEntry(code, label, sort, enabled));
        }
        return entries;
    }

    private static CapabilityEntry entry(String code, String label, int sort) {
        return new CapabilityEntry(code, label, sort, true);
    }

    private static String stringValue(Object value) {
        return value == null ? null : value.toString();
    }

    private static Integer parseSort(Object value, int position) {
        if (value == null) {
            return DEFAULT_SORT;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        String text = value.toString().trim();
        if (text.isEmpty()) {
            return DEFAULT_SORT;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            log.warn("服务能力配置[{}]第 {} 项 sort[{}]非法，按缺省大数排序",
                    ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, position, text);
            return DEFAULT_SORT;
        }
    }

    private static boolean parseEnabled(Object value, String code) {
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
        if (text.isEmpty()) {
            return true;
        }
        if ("0".equals(text) || "false".equals(text) || "no".equals(text)
                || "disabled".equals(text) || "off".equals(text)) {
            return false;
        }
        if (!("1".equals(text) || "true".equals(text) || "yes".equals(text)
                || "enabled".equals(text) || "on".equals(text))) {
            log.warn("服务能力配置[{}]编码[{}]的 enabled 值无法识别，按启用处理",
                    ServiceNetworkConstants.CAPABILITY_CONFIG_KEY, code);
        }
        return true;
    }

    /** 解析后的能力条目（含禁用历史项） */
    private record CapabilityEntry(String code, String label, Integer sort, boolean enabled) {
    }
}
