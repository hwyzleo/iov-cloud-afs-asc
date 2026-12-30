package net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller.mobile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkAppVo;
import net.hwyz.iov.cloud.afs.asc.service.application.service.ServiceNetworkAppService;
import net.hwyz.iov.cloud.framework.common.bean.ApiResponse;
import net.hwyz.iov.cloud.framework.web.controller.BaseController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 移动端/APP 服务网点查询契约基线（/api/mobile/service-network/v1）。
 * <p>
 * 仅返回 effectiveVisible=true 网点；完整查询筛选/距离/分页与 UFR-09-002 对齐项待对齐，
 * 默认不返回暂停原因等后台内部字段。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/mobile/service-network/v1")
public class MobileServiceNetworkController extends BaseController {

    private final ServiceNetworkAppService serviceNetworkAppService;

    /**
     * 查询当前可见售后网点列表（effectiveVisible=true；可选按定位与半径筛选附近网点）。
     * <p>
     * lng/lat/radiusMeters 均可选；无定位参数保持既有行为（distanceMeters=null）；
     * 参数非法返回业务异常 501011（HTTP 200 + ApiResponse code=501011，无 data）。
     */
    @GetMapping("/list")
    public ApiResponse<List<ServiceNetworkAppVo>> list(
            @RequestParam(value = "lng", required = false) String lng,
            @RequestParam(value = "lat", required = false) String lat,
            @RequestParam(value = "radiusMeters", required = false) String radiusMeters) {
        log.info("移动端查询可见服务网点列表，定位查询={}", lng != null || lat != null || radiusMeters != null);
        return ApiResponse.ok(serviceNetworkAppService.listVisibleForMobile(lng, lat, radiusMeters));
    }

    /**
     * 查询单个可见售后网点详情（不可见/不存在/未知统一 NOT_FOUND）。
     */
    @GetMapping("/{dealershipCode}")
    public ApiResponse<ServiceNetworkAppVo> detail(@PathVariable("dealershipCode") String dealershipCode) {
        log.info("移动端查询服务网点详情，门店代码[{}]", dealershipCode);
        return ApiResponse.ok(serviceNetworkAppService.getVisibleDetailForMobile(dealershipCode));
    }
}
