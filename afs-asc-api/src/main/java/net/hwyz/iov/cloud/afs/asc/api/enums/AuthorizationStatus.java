package net.hwyz.iov.cloud.afs.asc.api.enums;

/**
 * 售后授权状态（持久化事实状态）。
 *
 * @author hwyz_leo
 */
public enum AuthorizationStatus {

    /** 未授权 */
    UNAUTHORIZED,
    /** 已授权 */
    AUTHORIZED,
    /** 已撤销 */
    REVOKED;

    /**
     * 安全解析授权状态，未知/非法值返回 null（调用方按 UNKNOWN 处理，不推断授权有效）。
     *
     * @param value 原始值
     * @return 枚举或 null
     */
    public static AuthorizationStatus from(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        for (AuthorizationStatus status : values()) {
            if (status.name().equals(trimmed)) {
                return status;
            }
        }
        return null;
    }
}
