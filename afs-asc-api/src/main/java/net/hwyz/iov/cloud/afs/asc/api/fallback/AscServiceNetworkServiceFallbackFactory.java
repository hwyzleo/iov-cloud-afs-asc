package net.hwyz.iov.cloud.afs.asc.api.fallback;

import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.service.AscServiceNetworkService;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;

/**
 * 服务网络状态契约降级处理：上游故障/超时返回 null（不返回空列表，不伪装为无数据）。
 *
 * @author hwyz_leo
 */
@Slf4j
@Component
public class AscServiceNetworkServiceFallbackFactory implements FallbackFactory<AscServiceNetworkService> {

    @Override
    public AscServiceNetworkService create(Throwable throwable) {
        return new AscServiceNetworkService() {
            @Override
            public ServiceNetworkStatusExService getNetworkStatus(String dealershipCode) {
                log.error("服务网络根据门店代码[{}]查询状态调用失败，降级返回 null", dealershipCode, throwable);
                return null;
            }

            @Override
            public List<ServiceNetworkStatusExService> batchGetNetworkStatus(List<String> dealershipCodes) {
                int codeCount = dealershipCodes == null ? 0 : new HashSet<>(dealershipCodes).size();
                log.error("服务网络批量查询状态调用失败，门店代码数量[{}]，降级返回 null", codeCount, throwable);
                return null;
            }
        };
    }
}
