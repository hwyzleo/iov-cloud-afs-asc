package net.hwyz.iov.cloud.afs.asc.api.exception;

import net.hwyz.iov.cloud.framework.common.exception.BusinessException;
import net.hwyz.iov.cloud.framework.common.exception.ErrorCode;

/**
 * AFS-ASC 业务异常（统一走框架 BusinessException + ErrorCode）。
 *
 * @author hwyz_leo
 */
public class AscException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public AscException(ErrorCode errorCode) {
        super(errorCode);
    }

    public AscException(ErrorCode errorCode, String detail) {
        super(errorCode, detail);
    }

    /**
     * 服务网络通用业务异常（501000 + 明确明细）。
     *
     * @param detail 明细
     * @return 异常
     */
    public static AscException base(String detail) {
        return new AscException(AscErrorCode.SERVICE_NETWORK_BASE, detail);
    }
}
