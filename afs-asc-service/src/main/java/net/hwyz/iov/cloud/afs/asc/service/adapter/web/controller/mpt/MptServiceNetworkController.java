package net.hwyz.iov.cloud.afs.asc.service.adapter.web.controller.mpt;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCapabilityVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkCreateVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkMptVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkPauseVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkQueryVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkResumeVo;
import net.hwyz.iov.cloud.afs.asc.api.vo.ServiceNetworkUpdateVo;
import net.hwyz.iov.cloud.afs.asc.service.application.service.ServiceNetworkAppService;
import net.hwyz.iov.cloud.framework.audit.annotation.Log;
import net.hwyz.iov.cloud.framework.audit.enums.BusinessType;
import net.hwyz.iov.cloud.framework.common.bean.ApiResponse;
import net.hwyz.iov.cloud.framework.common.bean.PageResult;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import net.hwyz.iov.cloud.framework.security.util.SecurityUtils;
import net.hwyz.iov.cloud.framework.web.controller.BaseController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 服务网络管理后台接口（服务内路由 /api/mpt/service-network/v1，网关/MPT-UI 前缀 /afs-asc/api/mpt/service-network/v1）。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/mpt/service-network/v1")
public class MptServiceNetworkController extends BaseController {

    private final ServiceNetworkAppService serviceNetworkAppService;

    /**
     * 分页查询服务网络档案（仅 dealershipCode 精确 + 售后状态筛选）。
     */
    @RequiresPermissions(ServiceNetworkConstants.PERM_INFO_LIST)
    @GetMapping("/list")
    public ApiResponse<PageResult<ServiceNetworkMptVo>> list(ServiceNetworkQueryVo query) {
        log.info("管理后台用户[{}]分页查询服务网络档案", SecurityUtils.getUsername());
        startPage();
        try {
            return ApiResponse.ok(getPageResult(serviceNetworkAppService.list(query)));
        } finally {
            clearPage();
        }
    }

    /**
     * 查询单个服务网络档案详情。
     */
    @RequiresPermissions(ServiceNetworkConstants.PERM_INFO_QUERY)
    @GetMapping("/{dealershipCode}")
    public ApiResponse<ServiceNetworkMptVo> detail(@PathVariable("dealershipCode") String dealershipCode) {
        log.info("管理后台用户[{}]查询服务网络档案详情，门店代码[{}]", SecurityUtils.getUsername(), dealershipCode);
        return ApiResponse.ok(serviceNetworkAppService.getDetail(dealershipCode));
    }

    /**
     * 新建售后网点档案。
     */
    @Log(title = "服务网络管理", businessType = BusinessType.INSERT)
    @RequiresPermissions(ServiceNetworkConstants.PERM_INFO_ADD)
    @PostMapping({"", "/"})
    public ApiResponse<ServiceNetworkMptVo> add(@RequestBody ServiceNetworkCreateVo request) {
        log.info("管理后台用户[{}]新建服务网络档案，门店代码[{}]", SecurityUtils.getUsername(),
                request == null ? null : request.getDealershipCode());
        return ApiResponse.ok(serviceNetworkAppService.create(request));
    }

    /**
     * 修改售后网点档案（授权/有效期、展示状态、服务能力；rowVersion 必填乐观锁）。
     */
    @Log(title = "服务网络管理", businessType = BusinessType.UPDATE)
    @RequiresPermissions(ServiceNetworkConstants.PERM_INFO_EDIT)
    @PutMapping("/{dealershipCode}")
    public ApiResponse<ServiceNetworkMptVo> update(@PathVariable("dealershipCode") String dealershipCode,
                                                   @RequestBody ServiceNetworkUpdateVo request) {
        log.info("管理后台用户[{}]修改服务网络档案，门店代码[{}]", SecurityUtils.getUsername(), dealershipCode);
        return ApiResponse.ok(serviceNetworkAppService.update(dealershipCode, request));
    }

    /**
     * 临时暂停接单（仅 ACCEPTING -> PAUSED，pauseReason 必填、rowVersion 必填乐观锁）。
     */
    @Log(title = "服务网络管理", businessType = BusinessType.UPDATE)
    @RequiresPermissions(ServiceNetworkConstants.PERM_ACCEPT_PAUSE)
    @PostMapping("/{dealershipCode}/accept/pause")
    public ApiResponse<ServiceNetworkMptVo> pause(@PathVariable("dealershipCode") String dealershipCode,
                                                  @RequestBody ServiceNetworkPauseVo request) {
        log.info("管理后台用户[{}]临时暂停接单，门店代码[{}]", SecurityUtils.getUsername(), dealershipCode);
        return ApiResponse.ok(serviceNetworkAppService.pause(dealershipCode, request));
    }

    /**
     * 恢复接单（仅 PAUSED/UNAVAILABLE -> ACCEPTING，rowVersion 必填乐观锁）。
     */
    @Log(title = "服务网络管理", businessType = BusinessType.UPDATE)
    @RequiresPermissions(ServiceNetworkConstants.PERM_ACCEPT_RESUME)
    @PostMapping("/{dealershipCode}/accept/resume")
    public ApiResponse<ServiceNetworkMptVo> resume(@PathVariable("dealershipCode") String dealershipCode,
                                                   @RequestBody ServiceNetworkResumeVo request) {
        log.info("管理后台用户[{}]恢复接单，门店代码[{}]", SecurityUtils.getUsername(), dealershipCode);
        return ApiResponse.ok(serviceNetworkAppService.resume(dealershipCode, request));
    }

    /**
     * 查询启用服务能力字典项（字典未配置/失败返回空数组 []）。
     */
    @RequiresPermissions(ServiceNetworkConstants.PERM_INFO_LIST)
    @GetMapping("/capabilities")
    public ApiResponse<List<ServiceNetworkCapabilityVo>> capabilities() {
        log.info("管理后台用户[{}]查询服务能力字典项", SecurityUtils.getUsername());
        return ApiResponse.ok(serviceNetworkAppService.listCapabilities());
    }
}
