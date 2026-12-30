package net.hwyz.iov.cloud.afs.asc.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.afs.asc.api.enums.AcceptStatus;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayLabel;
import net.hwyz.iov.cloud.afs.asc.api.enums.DisplayStatus;

import java.util.List;

/**
 * 移动端/APP 服务网点视图（仅 visible 网点；默认不返回暂停原因等后台内部字段）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceNetworkAppVo {

    /** 稳定门店代码 */
    private String dealershipCode;

    /** 门店名称（来自 ORG） */
    private String name;

    /** 门店简称（来自 ORG） */
    private String shortName;

    /** 门店地址（来自 ORG） */
    private String address;

    /** 经度（来自 ORG） */
    private String lon;

    /** 纬度（来自 ORG） */
    private String lat;

    /** 省级行政区代码（来自 ORG） */
    private String provinceCode;

    /** 地区级行政区代码（来自 ORG） */
    private String cityCode;

    /** 县级行政区代码（来自 ORG） */
    private String countyCode;

    /** 大区代码（来自 ORG） */
    private String regionCode;

    /** 小区代码（来自 ORG） */
    private String areaCode;

    /** 营业时间（来自 ORG） */
    private String businessHours;

    /** 服务类型（来自 ORG） */
    private String serviceType;

    /** 服务能力编码集合 */
    private List<String> capabilityCodes;

    /** 对外展示状态 */
    private DisplayStatus displayStatus;

    /** 接单状态 */
    private AcceptStatus acceptStatus;

    /** 展示标签 */
    private DisplayLabel displayLabel;

    /** 可接单（派生） */
    private Boolean canAcceptOrder;

    /** 可发起预约（派生） */
    private Boolean canInitiateBooking;

    /** 对外可见（派生，移动端返回项恒为 true） */
    private Boolean effectiveVisible;

    /** 距请求位置的 WGS84 椭球距离（取整米；无定位请求为 null） */
    private Long distanceMeters;
}
