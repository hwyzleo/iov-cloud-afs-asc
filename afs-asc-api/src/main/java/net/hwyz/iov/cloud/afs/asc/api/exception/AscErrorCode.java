package net.hwyz.iov.cloud.afs.asc.api.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import net.hwyz.iov.cloud.framework.common.exception.ErrorCode;

/**
 * AFS-ASC 售后服务业务错误码（基码 501000，AFS-ASC-DSN-CR-001 §8.3）。
 *
 * @author hwyz_leo
 */
@Getter
@AllArgsConstructor
public enum AscErrorCode implements ErrorCode {

    /** 服务网络业务基码 */
    SERVICE_NETWORK_BASE("501000", "服务网络业务异常"),
    /** 售后网点档案不存在（或移动端不可见网点） */
    SERVICE_NETWORK_NOT_FOUND("501001", "售后网点档案不存在"),
    /** 同一门店代码重复建档 */
    SERVICE_NETWORK_DUPLICATE("501002", "门店代码已存在服务网络档案"),
    /** ORG 门店不存在/记录无效（batch 成功列表缺失） */
    DEALERSHIP_BASE_NOT_FOUND("501003", "门店在 EDD-ORG 不存在或记录无效"),
    /** 门店基础状态不满足建档/展示前置条件（非营业/停用/serviceType 不含 A） */
    DEALERSHIP_BASE_INELIGIBLE("501004", "门店基础状态不满足售后前置条件"),
    /** ORG 上游不可用/查询失败/未知（batch fallback null 或异常或字段缺失） */
    DEALERSHIP_BASE_UNAVAILABLE("501005", "门店基础资料服务暂不可用或结果未知"),
    /** 授权有效期非法（AUTHORIZED 时起止缺失或结束早于开始） */
    AUTHORIZATION_PERIOD_INVALID("501006", "授权有效期非法"),
    /** 临时暂停接单缺少原因 */
    PAUSE_REASON_REQUIRED("501007", "暂停接单原因不能为空"),
    /** 接单状态非法流转/当前状态不允许操作 */
    ACCEPT_STATUS_TRANSITION_INVALID("501008", "接单状态非法流转"),
    /** 乐观锁版本冲突 */
    ROW_VERSION_CONFLICT("501009", "数据版本冲突，请刷新后重试"),
    /** 服务能力编码非法（结构非法或不在启用能力配置项内） */
    CAPABILITY_CODE_INVALID("501010", "服务能力编码非法"),
    /** 移动端附近查询参数非法（lng/lat 未成对/空串/非十进制/越界，radiusMeters 非整数/越界/空串或缺少合法 lng/lat） */
    SERVICE_NETWORK_INVALID_QUERY_PARAM("501011", "移动端附近网点查询参数非法");

    private final String code;
    private final String message;
}
