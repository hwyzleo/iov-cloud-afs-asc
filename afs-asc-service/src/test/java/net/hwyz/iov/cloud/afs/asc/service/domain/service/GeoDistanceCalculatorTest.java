package net.hwyz.iov.cloud.afs.asc.service.domain.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AFS-ASC-DSN-CR-002 §4/§7：WGS84 椭球测距与坐标解析纯函数单元测试。
 */
class GeoDistanceCalculatorTest {

    @Test
    @DisplayName("WGS84 已知两点距离取整米（上海 121.473962,31.234567 -> 北京 116.407526,39.90403 = 1065413m）")
    void knownWgs84DistanceRoundedMeters() {
        long shanghaiToBeijing = GeoDistanceCalculator.distanceMeters(
                121.473962, 31.234567, 116.407526, 39.90403);
        assertThat(shanghaiToBeijing).isEqualTo(1065413L);

        long eastOffset = GeoDistanceCalculator.distanceMeters(
                121.473962, 31.234567, 121.483962, 31.234567);
        assertThat(eastOffset).isEqualTo(953L);

        long samePoint = GeoDistanceCalculator.distanceMeters(
                121.473962, 31.234567, 121.473962, 31.234567);
        assertThat(samePoint).isZero();

        // 同纬度东西对称偏移距离取整一致（同距排序测试基础）
        long westOffset = GeoDistanceCalculator.distanceMeters(
                121.473962, 31.234567, 121.463962, 31.234567);
        assertThat(westOffset).isEqualTo(eastOffset);
    }

    @Test
    @DisplayName("解析合法坐标：边界与小数")
    void parseValidCoordinates() {
        assertThat(GeoDistanceCalculator.parseLongitude("-180")).isEqualByComparingTo(new BigDecimal("-180"));
        assertThat(GeoDistanceCalculator.parseLongitude("180")).isEqualByComparingTo(new BigDecimal("180"));
        assertThat(GeoDistanceCalculator.parseLongitude("121.473962"))
                .isEqualByComparingTo(new BigDecimal("121.473962"));
        assertThat(GeoDistanceCalculator.parseLatitude("-90")).isEqualByComparingTo(new BigDecimal("-90"));
        assertThat(GeoDistanceCalculator.parseLatitude("90")).isEqualByComparingTo(new BigDecimal("90"));
        assertThat(GeoDistanceCalculator.parseLatitude("31.234567")).isEqualByComparingTo(new BigDecimal("31.234567"));
    }

    @Test
    @DisplayName("非法/缺失坐标返回不可计算信号且不伪造距离")
    void invalidTargetCoordinateReturnsNotComputable() {
        GeoDistanceCalculator.DistanceCalculation missingLon = GeoDistanceCalculator.calculateDistanceMeters(
                121.473962, 31.234567, null, "31.234567");
        assertThat(missingLon.isComputable()).isFalse();
        assertThat(missingLon.getDistanceMeters()).isNull();
        assertThat(missingLon.getFailureReason()).contains("经度");

        GeoDistanceCalculator.DistanceCalculation missingLat = GeoDistanceCalculator.calculateDistanceMeters(
                121.473962, 31.234567, "121.473962", " ");
        assertThat(missingLat.isComputable()).isFalse();
        assertThat(missingLat.getDistanceMeters()).isNull();
        assertThat(missingLat.getFailureReason()).contains("纬度");

        GeoDistanceCalculator.DistanceCalculation badLon = GeoDistanceCalculator.calculateDistanceMeters(
                121.473962, 31.234567, "abc", "31.234567");
        assertThat(badLon.isComputable()).isFalse();
        assertThat(badLon.getDistanceMeters()).isNull();
        assertThat(badLon.getFailureReason()).contains("经度", "十进制");

        GeoDistanceCalculator.DistanceCalculation nanLat = GeoDistanceCalculator.calculateDistanceMeters(
                121.473962, 31.234567, "121.473962", "NaN");
        assertThat(nanLat.isComputable()).isFalse();
        assertThat(nanLat.getFailureReason()).contains("纬度", "十进制");

        GeoDistanceCalculator.DistanceCalculation outOfRange = GeoDistanceCalculator.calculateDistanceMeters(
                121.473962, 31.234567, "181", "31.234567");
        assertThat(outOfRange.isComputable()).isFalse();
        assertThat(outOfRange.getDistanceMeters()).isNull();
        assertThat(outOfRange.getFailureReason()).contains("经度", "超出WGS84范围");

        GeoDistanceCalculator.DistanceCalculation outOfLat = GeoDistanceCalculator.calculateDistanceMeters(
                121.473962, 31.234567, "121.473962", "-90.1");
        assertThat(outOfLat.isComputable()).isFalse();
        assertThat(outOfLat.getFailureReason()).contains("纬度", "超出WGS84范围");
    }

    @Test
    @DisplayName("坐标解析非十进制/超范围抛 IllegalArgumentException")
    void parseInvalidCoordinateThrows() {
        assertThatThrownBy(() -> GeoDistanceCalculator.parseLongitude(null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("经度");
        assertThatThrownBy(() -> GeoDistanceCalculator.parseLongitude("1e2"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("十进制");
        assertThatThrownBy(() -> GeoDistanceCalculator.parseLatitude("NaN"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("十进制");
        assertThatThrownBy(() -> GeoDistanceCalculator.parseLongitude("-180.01"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("超出WGS84范围");
        assertThatThrownBy(() -> GeoDistanceCalculator.parseLatitude("90.01"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("超出WGS84范围");
    }
}
