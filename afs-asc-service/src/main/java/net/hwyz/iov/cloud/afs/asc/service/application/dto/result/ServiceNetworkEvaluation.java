package net.hwyz.iov.cloud.afs.asc.service.application.dto.result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.EffectiveAuthStatus;

import java.time.Instant;

/**
 * 服务网络状态派生判定结果（ServiceNetworkStatusEvaluator 唯一产出）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceNetworkEvaluation {

    /** 授权有效期派生状态 */
    private EffectiveAuthStatus authorizationEffectiveStatus;

    /** 门店基础合规（ORG 可用且记录存在且字段可识别且 state=1/enable=true/serviceType 含 A/档案有效） */
    private boolean baseEligible;

    /** 授权有效（AUTHORIZED 且 start <= 今日 <= end，Asia/Shanghai） */
    private boolean authEffective;

    /** 对外可见（baseEligible && authEffective && display_status=SHOW） */
    private boolean effectiveVisible;

    /** 可接单（baseEligible && authEffective && accept_status=ACCEPTING，不依赖 display_status） */
    private boolean canAcceptOrder;

    /** 可发起预约（基础守卫，等同 canAcceptOrder） */
    private boolean canInitiateBooking;

    /** 展示标签（不可见时为 null） */
    private DisplayLabel displayLabel;

    /** 是否存在未知/上游异常/字段缺失 */
    private boolean unknown;

    /** ORG 基础资料是否不可用/未知/字段缺失（MPT 基础摘要为 null 并标注） */
    private boolean baseUnavailable;

    /** 未知/异常/降级原因（可空） */
    private String unknownReason;

    /** 判定时刻 */
    private Instant evaluatedAt;
}
