package net.hwyz.iov.cloud.afs.asc.api.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 修改售后网点档案请求（仅售后专属字段；门店代码不可修改；rowVersion 必填乐观锁）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ServiceNetworkUpdateVo {

    /** 售后授权状态 */
    private String authorizationStatus;

    /** 授权有效期开始日期 */
    private LocalDate authorizationStartDate;

    /** 授权有效期结束日期（含当日） */
    private LocalDate authorizationEndDate;

    /** 对外展示状态 */
    private String displayStatus;

    /** 服务能力编码集合 */
    private List<String> capabilityCodes;

    /** 乐观锁版本（必填） */
    private Integer rowVersion;

    /** 描述（可选） */
    private String description;
}
