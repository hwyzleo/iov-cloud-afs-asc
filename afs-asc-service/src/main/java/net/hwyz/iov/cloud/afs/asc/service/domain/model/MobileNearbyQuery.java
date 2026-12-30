package net.hwyz.iov.cloud.afs.asc.service.domain.model;

import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import net.hwyz.iov.cloud.afs.asc.service.domain.service.GeoDistanceCalculator;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * 移动端附近网点查询参数值对象（AFS-ASC-DSN-CR-002 §3.1）。
 * <p>
 * 全部参数缺省/空白视为无定位（走既有全量路径）；携带任意定位/半径参数时严格校验：
 * lng/lat 必须成对且为 WGS84 十进制度范围（-180~180 / -90~90）；
 * radiusMeters 必须为 100~50000 的严格整数（^[0-9]+$），缺省 5000；非法一律抛
 * AscException(501011 SERVICE_NETWORK_INVALID_QUERY_PARAM)。
 *
 * @author hwyz_leo
 */
public final class MobileNearbyQuery {

    /** 缺省搜索半径（米） */
    public static final int DEFAULT_RADIUS_METERS = 5000;
    /** 最小搜索半径（米） */
    public static final int MIN_RADIUS_METERS = 100;
    /** 最大搜索半径（米） */
    public static final int MAX_RADIUS_METERS = 50000;

    private static final Pattern RADIUS_PATTERN = Pattern.compile("^[0-9]+$");
    private static final MobileNearbyQuery NO_LOCATION = new MobileNearbyQuery(false, null, null, 0);

    private final boolean hasLocation;
    private final BigDecimal longitude;
    private final BigDecimal latitude;
    private final int radiusMeters;

    private MobileNearbyQuery(boolean hasLocation, BigDecimal longitude, BigDecimal latitude, int radiusMeters) {
        this.hasLocation = hasLocation;
        this.longitude = longitude;
        this.latitude = latitude;
        this.radiusMeters = radiusMeters;
    }

    /**
     * 无定位查询（等价 lng/lat/radiusMeters 全缺省或全 blank）。
     *
     * @return 无定位值对象
     */
    public static MobileNearbyQuery noLocation() {
        return NO_LOCATION;
    }

    /**
     * 解析/校验移动端附近查询参数。
     *
     * @param lngRaw         经度原文（可选）
     * @param latRaw         纬度原文（可选）
     * @param radiusMetersRaw 半径原文（可选，整数 100~50000，缺省 5000）
     * @return 解析后的查询值对象
     * @throws AscException 参数非法时抛出 501011 SERVICE_NETWORK_INVALID_QUERY_PARAM
     */
    public static MobileNearbyQuery parse(String lngRaw, String latRaw, String radiusMetersRaw) {
        String lng = trimToNull(lngRaw);
        String lat = trimToNull(latRaw);
        String radius = trimToNull(radiusMetersRaw);

        if (lng == null && lat == null && radius == null) {
            return NO_LOCATION;
        }
        // 其他参数存在时，radiusMeters 若显式传空串（blank）视为非法，而非缺省
        if (radiusMetersRaw != null && radius == null) {
            throw invalid("radiusMeters 不能为空字符串，且必须为 100~50000 的整数");
        }

        int parsedRadius = DEFAULT_RADIUS_METERS;
        if (radius != null) {
            if (!RADIUS_PATTERN.matcher(radius).matches()) {
                throw invalid("radiusMeters 必须为 100~50000 的整数");
            }
            try {
                parsedRadius = Integer.parseInt(radius);
            } catch (NumberFormatException e) {
                throw invalid("radiusMeters 必须为 100~50000 的整数");
            }
            if (parsedRadius < MIN_RADIUS_METERS || parsedRadius > MAX_RADIUS_METERS) {
                throw invalid("radiusMeters 必须在 100~50000 之间");
            }
        }

        if (lng == null || lat == null) {
            throw invalid("lng 与 lat 必须成对提供且均不能为空");
        }
        BigDecimal longitude = parseQueryLongitude(lng);
        BigDecimal latitude = parseQueryLatitude(lat);
        return new MobileNearbyQuery(true, longitude, latitude, parsedRadius);
    }

    private static BigDecimal parseQueryLongitude(String raw) {
        if (!raw.equals(raw.trim()) || raw.isEmpty()) {
            throw invalid("lng 不能为空白");
        }
        try {
            return GeoDistanceCalculator.parseLongitude(raw);
        } catch (IllegalArgumentException e) {
            throw invalid("lng " + e.getMessage());
        }
    }

    private static BigDecimal parseQueryLatitude(String raw) {
        if (!raw.equals(raw.trim()) || raw.isEmpty()) {
            throw invalid("lat 不能为空白");
        }
        try {
            return GeoDistanceCalculator.parseLatitude(raw);
        } catch (IllegalArgumentException e) {
            throw invalid("lat " + e.getMessage());
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static AscException invalid(String detail) {
        return new AscException(AscErrorCode.SERVICE_NETWORK_INVALID_QUERY_PARAM, detail);
    }

    public boolean hasLocation() {
        return hasLocation;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public int getRadiusMeters() {
        return radiusMeters;
    }
}
