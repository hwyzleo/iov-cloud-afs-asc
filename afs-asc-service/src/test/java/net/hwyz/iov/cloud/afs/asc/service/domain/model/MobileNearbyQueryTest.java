package net.hwyz.iov.cloud.afs.asc.service.domain.model;

import net.hwyz.iov.cloud.afs.asc.api.exception.AscErrorCode;
import net.hwyz.iov.cloud.afs.asc.api.exception.AscException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AFS-ASC-DSN-CR-002 §3.1/§7：移动端附近查询参数解析矩阵单元测试。
 */
class MobileNearbyQueryTest {

    private void assertInvalid(String lng, String lat, String radius) {
        assertThatThrownBy(() -> MobileNearbyQuery.parse(lng, lat, radius))
                .isInstanceOf(AscException.class)
                .satisfies(e -> {
                    AscException ex = (AscException) e;
                    assertThat(ex.getErrorCode()).isEqualTo(AscErrorCode.SERVICE_NETWORK_INVALID_QUERY_PARAM);
                    assertThat(ex.getErrorCode().getCode()).isEqualTo("501011");
                    assertThat(ex.getMessage()).isNotBlank();
                });
    }

    @Test
    @DisplayName("全缺省/全空白视为无定位（走既有全量路径）")
    void allAbsentOrBlankIsNoLocation() {
        for (String[] args : new String[][]{
                {null, null, null},
                {"", "", ""},
                {"   ", "  ", " "},
                {"", "", null},
                {null, "", ""}}) {
            MobileNearbyQuery query = MobileNearbyQuery.parse(args[0], args[1], args[2]);
            assertThat(query.hasLocation()).isFalse();
        }
        assertThat(MobileNearbyQuery.noLocation().hasLocation()).isFalse();
    }

    @Test
    @DisplayName("合法定位与边界：lng -180/180、lat -90/90、radius 缺省 5000 / 100 / 50000")
    void validCoordinatesAndBoundaries() {
        MobileNearbyQuery defaultRadius = MobileNearbyQuery.parse("121.473962", "31.234567", null);
        assertThat(defaultRadius.hasLocation()).isTrue();
        assertThat(defaultRadius.getLongitude()).isEqualByComparingTo(new BigDecimal("121.473962"));
        assertThat(defaultRadius.getLatitude()).isEqualByComparingTo(new BigDecimal("31.234567"));
        assertThat(defaultRadius.getRadiusMeters()).isEqualTo(5000);

        MobileNearbyQuery minBound = MobileNearbyQuery.parse("-180", "-90", "100");
        assertThat(minBound.hasLocation()).isTrue();
        assertThat(minBound.getLongitude()).isEqualByComparingTo("-180");
        assertThat(minBound.getLatitude()).isEqualByComparingTo("-90");
        assertThat(minBound.getRadiusMeters()).isEqualTo(100);

        MobileNearbyQuery maxBound = MobileNearbyQuery.parse("180", "90", "50000");
        assertThat(maxBound.hasLocation()).isTrue();
        assertThat(maxBound.getLongitude()).isEqualByComparingTo("180");
        assertThat(maxBound.getLatitude()).isEqualByComparingTo("90");
        assertThat(maxBound.getRadiusMeters()).isEqualTo(50000);

        MobileNearbyQuery explicit = MobileNearbyQuery.parse("0", "0", "5000");
        assertThat(explicit.getRadiusMeters()).isEqualTo(5000);
        assertThat(MobileNearbyQuery.parse("+120.5", "-30.25", "0100").getRadiusMeters()).isEqualTo(100);
    }

    @Test
    @DisplayName("lng/lat 未成对/空串/非十进制/NaN/Infinity/越界 -> 501011")
    void invalidCoordinates() {
        assertInvalid("121.473962", null, null);
        assertInvalid(null, "31.234567", null);
        assertInvalid("121.473962", "", null);
        assertInvalid("", "31.234567", null);
        assertInvalid("121.473962", "   ", null);
        assertInvalid("abc", "31.234567", null);
        assertInvalid("121.473962", "def", null);
        assertInvalid("NaN", "31.234567", null);
        assertInvalid("121.473962", "NaN", null);
        assertInvalid("Infinity", "31.234567", null);
        assertInvalid("121.473962", "-Infinity", null);
        assertInvalid("1e2", "31.234567", null);
        assertInvalid("121.473962", "3.1E1", null);
        assertInvalid("180.0001", "31.234567", null);
        assertInvalid("-180.0001", "31.234567", null);
        assertInvalid("121.473962", "90.0001", null);
        assertInvalid("121.473962", "-90.0001", null);
    }

    @Test
    @DisplayName("radiusMeters 非严格整数/越界/空串/负数/小数/非数字/溢出或缺少合法 lng/lat -> 501011")
    void invalidRadiusAndUnpairedRadius() {
        assertInvalid("121.473962", "31.234567", "99");
        assertInvalid("121.473962", "31.234567", "50001");
        assertInvalid("121.473962", "31.234567", "5000.0");
        assertInvalid("121.473962", "31.234567", "5000.5");
        assertInvalid("121.473962", "31.234567", "-1");
        assertInvalid("121.473962", "31.234567", "+5000");
        assertInvalid("121.473962", "31.234567", "abc");
        assertInvalid("121.473962", "31.234567", "1e3");
        assertInvalid("121.473962", "31.234567", "");
        assertInvalid("121.473962", "31.234567", "   ");
        assertInvalid("121.473962", "31.234567", "99999999999999999999");
        assertInvalid(null, null, "5000");
        assertInvalid("", "", "5000");
        assertInvalid("121.473962", null, "5000");
        assertInvalid(null, "31.234567", "5000");
        assertInvalid("bad", "31.234567", "5000");
    }
}
