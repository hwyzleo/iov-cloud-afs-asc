package net.hwyz.iov.cloud.afs.asc.api.enums;

/**
 * 授权有效期派生有效状态。
 *
 * @author hwyz_leo
 */
public enum EffectiveAuthStatus {

    /** 授权有效（含起止当日） */
    VALID,
    /** 授权已过期 */
    EXPIRED,
    /** 授权已撤销 */
    REVOKED,
    /** 未授权 */
    UNAUTHORIZED,
    /** 未知/无法判定 */
    UNKNOWN
}
