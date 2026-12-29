package net.hwyz.iov.cloud.afs.asc.service.application.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 服务网络能力配置属性（AFS-ASC-REQ/DSN-CR-001：服务能力清单由 Nacos 配置维护）。
 * <p>
 * 配置项：{@code asc.service-network.capabilities}，元素格式 {@code {code,label,sort,enabled}}。
 * 使用原始 Map 列表接收配置，字段类型错误不阻断绑定，由 {@code CapabilityConfigService}
 * 做逐项防御性解析与容错（非法 code/重复项/label 缺失/sort 缺省等）。
 * <ul>
 *   <li>{@link #capabilities} 为 {@code null}（配置未提供）：使用代码内置默认 10 项；</li>
 *   <li>{@link #capabilities} 显式为空列表 {@code []}：视为空能力清单，不使用默认值。</li>
 * </ul>
 * 使用 {@code @RefreshScope + @ConfigurationProperties} 支持 Nacos 配置动态刷新。
 *
 * @author hwyz_leo
 */
@Data
@Component
@RefreshScope
@ConfigurationProperties(prefix = "asc.service-network", ignoreUnknownFields = true, ignoreInvalidFields = true)
public class ServiceNetworkCapabilityProperties {

    /** 服务能力配置列表（asc.service-network.capabilities） */
    private List<Map<String, Object>> capabilities;
}
