package net.hwyz.iov.cloud.afs.asc.service.domain.service;

import org.gavaghan.geodesy.Ellipsoid;
import org.gavaghan.geodesy.GeodeticCalculator;
import org.gavaghan.geodesy.GeodeticCurve;
import org.gavaghan.geodesy.GlobalCoordinates;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * WGS84 椭球测距与坐标解析工具（AFS-ASC-DSN-CR-002 §4，对齐 EDD-ORG GeodeticCalculator 口径）。
 * <p>
 * 纯函数工具：经度 -180~180、纬度 -90~90（含端点）；非法/缺失坐标返回不可计算信号，不伪造距离。
 *
 * @author hwyz_leo
 */
public final class GeoDistanceCalculator {

    private static final BigDecimal MIN_LONGITUDE = new BigDecimal("-180");
    private static final BigDecimal MAX_LONGITUDE = new BigDecimal("180");
    private static final BigDecimal MIN_LATITUDE = new BigDecimal("-90");
    private static final BigDecimal MAX_LATITUDE = new BigDecimal("90");
    private static final Pattern DECIMAL_PATTERN = Pattern.compile("^[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)$");

    private GeoDistanceCalculator() {
    }

    /**
     * 解析并校验经度（WGS84 十进制度，-180~180）。
     *
     * @param raw 原始字符串（可为 null/空白/非法）
     * @return 经度值
     * @throws IllegalArgumentException 缺失、非十进制或越界
     */
    public static BigDecimal parseLongitude(String raw) {
        return parseCoordinate(raw, "经度", MIN_LONGITUDE, MAX_LONGITUDE);
    }

    /**
     * 解析并校验纬度（WGS84 十进制度，-90~90）。
     *
     * @param raw 原始字符串（可为 null/空白/非法）
     * @return 纬度值
     * @throws IllegalArgumentException 缺失、非十进制或越界
     */
    public static BigDecimal parseLatitude(String raw) {
        return parseCoordinate(raw, "纬度", MIN_LATITUDE, MAX_LATITUDE);
    }

    private static BigDecimal parseCoordinate(String raw, String label, BigDecimal min, BigDecimal max) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(label + "缺失");
        }
        String trimmed = raw.trim();
        if (!DECIMAL_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(label + "为非合法十进制数字");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(trimmed);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + "为非合法十进制数字");
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new IllegalArgumentException(label + "超出WGS84范围[" + min.toPlainString() + "," + max.toPlainString() + "]");
        }
        return value;
    }

    /**
     * 计算两点 WGS84 椭球距离并取整为米（Math.round）。
     *
     * @param fromLongitude 起点经度
     * @param fromLatitude  起点纬度
     * @param toLongitude   终点经度
     * @param toLatitude    终点纬度
     * @return 取整米距离
     */
    public static long distanceMeters(double fromLongitude, double fromLatitude,
                                      double toLongitude, double toLatitude) {
        GeodeticCurve curve = new GeodeticCalculator().calculateGeodeticCurve(
                Ellipsoid.WGS84,
                new GlobalCoordinates(fromLatitude, fromLongitude),
                new GlobalCoordinates(toLatitude, toLongitude));
        return Math.round(curve.getEllipsoidalDistance());
    }

    /**
     * 解析门店坐标并计算距请求位置距离；坐标缺失/非法/超范围返回不可计算信号（不伪造距离）。
     *
     * @param originLongitude 起点经度
     * @param originLatitude  起点纬度
     * @param targetLonRaw    门店经度原始字符串
     * @param targetLatRaw    门店纬度原始字符串
     * @return 计算结果（distanceMeters=null 表示不可计算且 failureReason 说明原因）
     */
    public static DistanceCalculation calculateDistanceMeters(double originLongitude, double originLatitude,
                                                              String targetLonRaw, String targetLatRaw) {
        try {
            BigDecimal longitude = parseLongitude(targetLonRaw);
            BigDecimal latitude = parseLatitude(targetLatRaw);
            long distance = distanceMeters(originLongitude, originLatitude,
                    longitude.doubleValue(), latitude.doubleValue());
            return DistanceCalculation.computable(distance);
        } catch (IllegalArgumentException e) {
            return DistanceCalculation.notComputable(e.getMessage());
        }
    }

    /**
     * 门店距离计算结果：不可计算时 distanceMeters=null 且 failureReason 非空。
     */
    public static final class DistanceCalculation {

        private final Long distanceMeters;
        private final String failureReason;

        private DistanceCalculation(Long distanceMeters, String failureReason) {
            this.distanceMeters = distanceMeters;
            this.failureReason = failureReason;
        }

        public static DistanceCalculation computable(long distanceMeters) {
            return new DistanceCalculation(distanceMeters, null);
        }

        public static DistanceCalculation notComputable(String failureReason) {
            return new DistanceCalculation(null, failureReason);
        }

        public boolean isComputable() {
            return distanceMeters != null;
        }

        public Long getDistanceMeters() {
            return distanceMeters;
        }

        public String getFailureReason() {
            return failureReason;
        }
    }
}
