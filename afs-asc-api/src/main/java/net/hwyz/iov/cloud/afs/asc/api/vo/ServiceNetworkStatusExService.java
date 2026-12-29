package net.hwyz.iov.cloud.afs.asc.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;

import java.time.Instant;
import java.util.List;

/**
 * 服务网络只读状态契约（供 AFS 内部模块及其他服务 Feign 只读消费）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceNetworkStatusExService {

    /** 稳定门店代码 */
    private String dealershipCode;

    /** 对外可见（派生） */
    private Boolean effectiveVisible;

    /** 门店基础合规（派生） */
    private Boolean baseEligible;

    /** 授权有效（派生） */
    private Boolean authEffective;

    /** 对外展示状态（持久化事实） */
    private DisplayStatus displayStatus;

    /** 接单状态（持久化事实） */
    private AcceptStatus acceptStatus;

    /** 展示标签（派生；不可见时为 null） */
    private DisplayLabel displayLabel;

    /** 可接单（派生；不依赖 display_status） */
    private Boolean canAcceptOrder;

    /** 可发起预约（基础守卫） */
    private Boolean canInitiateBooking;

    /** 服务能力编码集合 */
    private List<String> capabilityCodes;

    /** 是否未知/上游异常（未知时不得推断可接单/可展示） */
    private Boolean unknown;

    /** 判定时间（Asia/Shanghai 业务时区的绝对时刻） */
    private Instant evaluatedAt;
}
