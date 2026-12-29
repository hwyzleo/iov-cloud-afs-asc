package net.hwyz.iov.cloud.afs.asc.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.framework.common.bean.BaseRequest;

/**
 * 管理后台服务网络档案列表查询参数（仅支持 dealershipCode 精确 + 售后状态筛选，Q11）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ServiceNetworkQueryVo extends BaseRequest {

    /** 门店代码（精确） */
    private String dealershipCode;

    /** 授权状态筛选（UNAUTHORIZED/AUTHORIZED/REVOKED） */
    private String authorizationStatus;

    /** 展示状态筛选（SHOW/HIDDEN） */
    private String displayStatus;

    /** 接单状态筛选（ACCEPTING/PAUSED/UNAVAILABLE） */
    private String acceptStatus;
}
