package net.hwyz.iov.cloud.afs.asc.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.AuthorizationStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理后台服务网络档案视图（AFS-ASC-DSN-CR-001 §6.1）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceNetworkMptVo {

    /** 稳定门店代码 */
    private String dealershipCode;

    /** 售后授权状态 */
    private AuthorizationStatus authorizationStatus;

    /** 授权有效期开始日期 */
    private LocalDate authorizationStartDate;

    /** 授权有效期结束日期（含当日） */
    private LocalDate authorizationEndDate;

    /** 授权有效期派生有效状态 */
    private EffectiveAuthStatus authorizationEffectiveStatus;

    /** 对外展示状态 */
    private DisplayStatus displayStatus;

    /** 服务能力编码集合 */
    private List<String> capabilityCodes;

    /** 接单状态 */
    private AcceptStatus acceptStatus;

    /** 暂停接单原因 */
    private String pauseReason;

    /** 暂停接单开始时间 */
    private LocalDateTime pauseStartTime;

    /** 乐观锁版本 */
    private Integer rowVersion;

    /** ORG 门店基础摘要（只读，ORG 不可用或不存在时为 null，不伪造） */
    private DealershipExService baseInfo;

    /** ORG 基础资料是否不可用/未知 */
    private Boolean baseUnavailable;

    /** 对外可见（派生） */
    private Boolean effectiveVisible;

    /** 可接单（派生，不依赖 display_status） */
    private Boolean canAcceptOrder;

    /** 可发起预约（基础守卫，等同 canAcceptOrder） */
    private Boolean canInitiateBooking;

    /** 展示标签（派生，不可见时无标签） */
    private DisplayLabel displayLabel;

    /** 未知/异常/降级原因（无则 null） */
    private String unknownReason;
}
