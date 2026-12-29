package net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import net.hwyz.iov.cloud.framework.mysql.po.BasePo;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 服务网络档案持久化对象（tb_service_network）。
 * <p>
 * 仅保存售后专属状态（授权、展示、接单、暂停事实），不保存门店基础资料。
 *
 * @author hwyz_leo
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("tb_service_network")
public class ServiceNetworkPo extends BasePo {

    private static final long serialVersionUID = 1L;

    /** 主键 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 稳定门店代码 */
    @TableField("dealership_code")
    private String dealershipCode;

    /** 售后授权状态：UNAUTHORIZED/AUTHORIZED/REVOKED */
    @TableField("authorization_status")
    private String authorizationStatus;

    /** 授权有效期开始日期 */
    @TableField("authorization_start_date")
    private LocalDate authorizationStartDate;

    /** 授权有效期结束日期（含当日） */
    @TableField("authorization_end_date")
    private LocalDate authorizationEndDate;

    /** 最近授权时间 */
    @TableField("authorization_granted_at")
    private LocalDateTime authorizationGrantedAt;

    /** 最近撤销时间 */
    @TableField("authorization_revoked_at")
    private LocalDateTime authorizationRevokedAt;

    /** 对外展示状态：SHOW/HIDDEN */
    @TableField("display_status")
    private String displayStatus;

    /** 接单状态：ACCEPTING/PAUSED/UNAVAILABLE */
    @TableField("accept_status")
    private String acceptStatus;

    /** 暂停接单原因 */
    @TableField("pause_reason")
    private String pauseReason;

    /** 暂停接单开始时间 */
    @TableField("pause_start_time")
    private LocalDateTime pauseStartTime;
}
