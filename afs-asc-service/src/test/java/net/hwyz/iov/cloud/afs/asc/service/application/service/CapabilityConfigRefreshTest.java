package net.hwyz.iov.cloud.afs.asc.service.application.service;

import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.service.application.config.ServiceNetworkCapabilityProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.autoconfigure.ConfigurationPropertiesRebinderAutoConfiguration;
import org.springframework.cloud.autoconfigure.RefreshAutoConfiguration;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AFS-ASC-REQ/DSN-CR-001：Nacos 配置动态刷新联动验证
 * （Spring Cloud 标准 @RefreshScope + @ConfigurationProperties + ContextRefresher）。
 * <p>
 * 使用真实 RefreshAutoConfiguration/ConfigurationPropertiesRebinder 自动配置，不启动 Nacos 服务：
 * 模拟 Nacos 配置变更更新 Environment 属性源后执行 ContextRefresher.refresh()，验证运行中配置生效。
 */
class CapabilityConfigRefreshTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    RefreshAutoConfiguration.class,
                    ConfigurationPropertiesRebinderAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class)
            .withPropertyValues(
                    "asc.service-network.capabilities[0].code=CAP_A",
                    "asc.service-network.capabilities[0].label=配置A",
                    "asc.service-network.capabilities[0].sort=1",
                    "asc.service-network.capabilities[0].enabled=true");

    @Test
    @DisplayName("配置刷新：Environment 中 capabilities 变更后 ContextRefresher.refresh() 使新配置生效")
    void refreshAppliesChangedCapabilities() {
        contextRunner.run(context -> {

            CapabilityConfigService service = context.getBean(CapabilityConfigService.class);
            assertThat(service.listEnabledCapabilities())
                    .extracting(ServiceNetworkCapabilityVo::getCode)
                    .containsExactly("CAP_A");
            assertThat(service.validateAndNormalizeCodes(java.util.List.of("CAP_A")))
                    .containsExactly("CAP_A");

            // 模拟 Nacos 推送新配置：替换为排序/启用项不同的两份条目
            Map<String, Object> changed = new LinkedHashMap<>();
            changed.put("asc.service-network.capabilities[0].code", "CAP_B");
            changed.put("asc.service-network.capabilities[0].label", "配置B");
            changed.put("asc.service-network.capabilities[0].sort", "1");
            changed.put("asc.service-network.capabilities[0].enabled", "true");
            changed.put("asc.service-network.capabilities[1].code", "CAP_A");
            changed.put("asc.service-network.capabilities[1].label", "配置A-历史");
            changed.put("asc.service-network.capabilities[1].sort", "2");
            changed.put("asc.service-network.capabilities[1].enabled", "false");
            context.getEnvironment().getPropertySources()
                    .addFirst(new MapPropertySource("nacos-simulated-change", changed));

            ContextRefresher refresher = context.getBean(ContextRefresher.class);
            refresher.refresh();

            assertThat(service.listEnabledCapabilities())
                    .extracting(ServiceNetworkCapabilityVo::getCode)
                    .containsExactly("CAP_B");
            assertThat(service.listEnabledCapabilities().get(0).getLabel()).isEqualTo("配置B");
            assertThat(service.resolveCapabilityLabels(java.util.List.of("CAP_A")))
                    .containsEntry("CAP_A", "配置A-历史");
            assertThat(service.validateAndNormalizeCodes(java.util.List.of("CAP_B")))
                    .containsExactly("CAP_B");
        });
    }

    @Test
    @DisplayName("配置格式异常：字段类型非法时保留条目并由服务容错解析，不导致启动失败")
    void invalidFieldTypesDoNotBreakStartup() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ConfigurationPropertiesAutoConfiguration.class,
                        RefreshAutoConfiguration.class,
                        ConfigurationPropertiesRebinderAutoConfiguration.class))
                .withUserConfiguration(TestConfig.class)
                .withPropertyValues(
                        "asc.service-network.capabilities[0].code=CAP_OK",
                        "asc.service-network.capabilities[0].label=可用能力",
                        "asc.service-network.capabilities[0].sort=not-a-number",
                        "asc.service-network.capabilities[0].enabled=not-a-boolean")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    CapabilityConfigService service = context.getBean(CapabilityConfigService.class);
                    assertThat(service.listEnabledCapabilities())
                            .extracting(ServiceNetworkCapabilityVo::getCode)
                            .containsExactly("CAP_OK");
                    assertThat(service.listEnabledCapabilities().get(0).getSort())
                            .isEqualTo(Integer.MAX_VALUE);
                });
    }

    @Test
    @DisplayName("配置格式异常：元素为标量导致列表绑定失败时不导致启动失败，回退默认清单")
    void malformedElementShapeFallsBackWithoutStartupFailure() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ConfigurationPropertiesAutoConfiguration.class,
                        RefreshAutoConfiguration.class,
                        ConfigurationPropertiesRebinderAutoConfiguration.class))
                .withUserConfiguration(TestConfig.class)
                .withPropertyValues(
                        "asc.service-network.capabilities[0]=NOT_AN_OBJECT",
                        "asc.service-network.capabilities[1].code=CAP_OK")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    CapabilityConfigService service = context.getBean(CapabilityConfigService.class);
                    assertThat(service.listEnabledCapabilities()).hasSize(10);
                    assertThat(service.listEnabledCapabilities().get(0).getCode()).isEqualTo("MAINTENANCE");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ServiceNetworkCapabilityProperties.class)
    @Import(CapabilityConfigService.class)
    static class TestConfig {
    }
}
