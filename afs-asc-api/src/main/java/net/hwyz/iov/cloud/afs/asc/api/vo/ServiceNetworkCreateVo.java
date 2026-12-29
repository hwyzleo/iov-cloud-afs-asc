package net.hwyz.iov.cloud.afs.asc.api.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 新建售后网点档案请求（仅售后专属字段；不接受任何门店基础资料字段写入）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ServiceNetworkCreateVo {

    /** 稳定门店代码（来自 EDD-ORG） */
    private String dealershipCode;

    /** 售后授权状态，缺省 UNAUTHORIZED */
    private String authorizationStatus;

    /** 授权有效期开始日期 */
    private LocalDate authorizationStartDate;

    /** 授权有效期结束日期（含当日） */
    private LocalDate authorizationEndDate;

    /** 对外展示状态，缺省 HIDDEN */
    private String displayStatus;

    /** 服务能力编码集合 */
    private List<String> capabilityCodes;

    /** 接单状态（可选，缺省 UNAVAILABLE；建档不支持直接 PAUSED） */
    private String acceptStatus;

    /** 描述 */
    private String description;
}
