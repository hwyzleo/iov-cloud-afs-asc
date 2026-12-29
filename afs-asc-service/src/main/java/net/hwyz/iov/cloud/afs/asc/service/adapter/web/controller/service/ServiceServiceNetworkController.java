package net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkStatusExService;
import net.hwyz.iov.cloud.afs.asc.service.application.service.ServiceNetworkAppService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 服务网络内部 Feign 状态契约实现（/service/service-network，机器面裸 DTO，无权限注解）。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/service/service-network")
public class ServiceServiceNetworkController {

    private final ServiceNetworkAppService serviceNetworkAppService;

    /**
     * 单查门店服务网络状态。
     */
    @GetMapping("/{dealershipCode}/status")
    public ServiceNetworkStatusExService getNetworkStatus(@PathVariable("dealershipCode") String dealershipCode) {
        log.info("服务间调用查询服务网络状态，门店代码[{}]", dealershipCode);
        return serviceNetworkAppService.getNetworkStatus(dealershipCode);
    }

    /**
     * 批量查询门店服务网络状态。
     */
    @PostMapping("/status/batch")
    public List<ServiceNetworkStatusExService> batchGetNetworkStatus(
            @RequestBody(required = false) List<String> dealershipCodes) {
        log.info("服务间调用批量查询服务网络状态，数量[{}]", dealershipCodes == null ? 0 : dealershipCodes.size());
        return serviceNetworkAppService.batchGetNetworkStatus(dealershipCodes);
    }
}
