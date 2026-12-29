package net.hwyz.iov.cloud.afs.asc.api.service;

import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.fallback.AscServiceNetworkServiceFallbackFactory;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * 服务网络只读状态契约（供 AFS 预约/工单等模块及其他服务只读消费，不直连数据库）。
 * <p>
 * fallback 返回 null（单查/批量），调用方必须显式处理 null，不得解释为可接单或可展示。
 *
 * @author hwyz_leo
 */
@FeignClient(contextId = "ascServiceNetworkService", value = ServiceNetworkConstants.SERVICE_NAME,
        path = "/service/service-network", fallbackFactory = AscServiceNetworkServiceFallbackFactory.class)
public interface AscServiceNetworkService {

    /**
     * 查询单个门店服务网络状态。
     *
     * @param dealershipCode 稳定门店代码
     * @return 状态契约；档案不存在时服务返回业务错误（机器面非 2xx）
     */
    @GetMapping("/{dealershipCode}/status")
    ServiceNetworkStatusExService getNetworkStatus(@PathVariable("dealershipCode") String dealershipCode);

    /**
     * 批量查询门店服务网络状态（未知/缺失代码返回 unknown=true 的安全缺省项）。
     *
     * @param dealershipCodes 稳定门店代码列表
     * @return 状态契约列表；上游故障 fallback 返回 null
     */
    @PostMapping("/status/batch")
    List<ServiceNetworkStatusExService> batchGetNetworkStatus(@RequestBody List<String> dealershipCodes);
}
