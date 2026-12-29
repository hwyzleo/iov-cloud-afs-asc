package net.hwyz.iov.cloud.afs.asc.service.domain.service;

import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;

/**
 * 接单状态机（AFS-ASC-DSN-CR-001 §6.1）：
 * 暂停仅允许 ACCEPTING -> PAUSED；恢复仅允许 PAUSED/UNAVAILABLE -> ACCEPTING。
 *
 * @author hwyz_leo
 */
public final class ServiceNetworkAcceptStateMachine {

    private ServiceNetworkAcceptStateMachine() {
    }

    /**
     * 校验是否允许暂停接单。
     *
     * @param current 当前接单状态（未知/null 视为不允许）
     */
    public static void assertCanPause(AcceptStatus current) {
        if (current != AcceptStatus.ACCEPTING) {
            throw new AscException(AscErrorCode.ACCEPT_STATUS_TRANSITION_INVALID,
                    "当前接单状态不允许暂停接单，仅 ACCEPTING 可暂停");
        }
    }

    /**
     * 校验是否允许恢复接单。
     *
     * @param current 当前接单状态（未知/null 视为不允许）
     */
    public static void assertCanResume(AcceptStatus current) {
        if (current != AcceptStatus.PAUSED && current != AcceptStatus.UNAVAILABLE) {
            throw new AscException(AscErrorCode.ACCEPT_STATUS_TRANSITION_INVALID,
                    "当前接单状态不允许恢复接单，仅 PAUSED/UNAVAILABLE 可恢复");
        }
    }
}
