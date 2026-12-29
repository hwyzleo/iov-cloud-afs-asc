package net.hwyz.iov.cloud.afs.asc.api.constant;

/**
 * 服务网络模块常量（权限点、能力配置、格式与时区均以 AFS-ASC-DSN-CR-001 为准）。
 *
 * @author hwyz_leo
 */
public final class ServiceNetworkConstants {

    private ServiceNetworkConstants() {
    }

    /** 服务名（框架 ServiceNameConstants 尚未登记 AFS_ASC，使用本模块常量） */
    public static final String SERVICE_NAME = "afs-asc";

    /** 权限点（6 个确定值） */
    public static final String PERM_INFO_LIST = "afs:serviceNetwork:info:list";
    public static final String PERM_INFO_QUERY = "afs:serviceNetwork:info:query";
    public static final String PERM_INFO_ADD = "afs:serviceNetwork:info:add";
    public static final String PERM_INFO_EDIT = "afs:serviceNetwork:info:edit";
    public static final String PERM_ACCEPT_PAUSE = "afs:serviceNetwork:accept:pause";
    public static final String PERM_ACCEPT_RESUME = "afs:serviceNetwork:accept:resume";

    /** 服务能力清单配置项（Nacos 配置，元素 {code,label,sort,enabled}，支持动态刷新） */
    public static final String CAPABILITY_CONFIG_KEY = "asc.service-network.capabilities";

    /** 服务能力编码结构：trim 后非空、长度 <= 32、^[A-Za-z0-9_-]{1,32}$ */
    public static final String CAPABILITY_CODE_REGEX = "^[A-Za-z0-9_-]{1,32}$";
    public static final int MAX_CAPABILITY_CODE_LENGTH = 32;

    /** ORG 批量查询单次上限 */
    public static final int ORG_BATCH_LIMIT = 200;

    /** 业务时区固定 Asia/Shanghai */
    public static final String ZONE_ASIA_SHANGHAI = "Asia/Shanghai";

    /** 门店营业状态：营业 */
    public static final String DEALERSHIP_STATE_OPEN = "1";
    /** 门店营业状态：停业 */
    public static final String DEALERSHIP_STATE_CLOSED = "0";
    /** 门店营业状态：撤销 */
    public static final String DEALERSHIP_STATE_REVOKED = "5";
    /** 售后门店服务类型标记 */
    public static final String SERVICE_TYPE_AFTER_SALES = "A";
}
