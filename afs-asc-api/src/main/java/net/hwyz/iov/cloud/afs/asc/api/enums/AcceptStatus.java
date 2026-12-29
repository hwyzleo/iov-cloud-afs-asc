package net.hwyz.iov.cloud.afs.asc.api.enums;

/**
 * 接单状态（持久化事实状态，与展示状态独立）。
 *
 * @author hwyz_leo
 */
public enum AcceptStatus {

    /** 可接单 */
    ACCEPTING,
    /** 临时暂停接单 */
    PAUSED,
    /** 不可接单 */
    UNAVAILABLE;

    /**
     * 安全解析接单状态，未知/非法值返回 null（调用方不得推断为可接单）。
     *
     * @param value 原始值
     * @return 枚举或 null
     */
    public static AcceptStatus from(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        for (AcceptStatus status : values()) {
            if (status.name().equals(trimmed)) {
                return status;
            }
        }
        return null;
    }
}
