package net.hwyz.iov.cloud.afs.asc.api.enums;

/**
 * 对外展示状态（持久化展示意愿，不直接等于最终可见）。
 *
 * @author hwyz_leo
 */
public enum DisplayStatus {

    /** 展示 */
    SHOW,
    /** 不展示 */
    HIDDEN;

    /**
     * 安全解析展示状态，未知/非法值返回 null。
     *
     * @param value 原始值
     * @return 枚举或 null
     */
    public static DisplayStatus from(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        for (DisplayStatus status : values()) {
            if (status.name().equals(trimmed)) {
                return status;
            }
        }
        return null;
    }
}
