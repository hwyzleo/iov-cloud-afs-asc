package net.hwyz.iov.cloud.afs.asc.service.domain.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AFS-ASC-DSN-CR-001 D-004/Q8：营业时间解析单元测试。
 */
class BusinessHoursParserTest {

    @Test
    @DisplayName("24小时制 HH:mm-HH:mm：左闭右开边界与常规时段")
    void singleRangeBoundaries() {
        assertThat(BusinessHoursParser.isOpen("09:00-18:00", LocalTime.of(9, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen("09:00-18:00", LocalTime.of(12, 30))).isTrue();
        assertThat(BusinessHoursParser.isOpen("09:00-18:00", LocalTime.of(17, 59))).isTrue();
        assertThat(BusinessHoursParser.isOpen("09:00-18:00", LocalTime.of(18, 0))).isFalse();
        assertThat(BusinessHoursParser.isOpen("09:00-18:00", LocalTime.of(8, 59))).isFalse();
    }

    @Test
    @DisplayName("多时段英文逗号分隔：任一时段命中即营业中")
    void multipleSegments() {
        String hours = "09:00-12:00,14:00-18:00";
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(10, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(13, 0))).isFalse();
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(14, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(18, 0))).isFalse();
    }

    @Test
    @DisplayName("跨日时段（如 22:00-02:00）：晚间与凌晨为营业，白天与 02:00 后非营业")
    void overnightRange() {
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(22, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(23, 59))).isTrue();
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(0, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(1, 59))).isTrue();
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(2, 0))).isFalse();
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(12, 0))).isFalse();
        assertThat(BusinessHoursParser.isOpen("22:00-02:00", LocalTime.of(21, 59))).isFalse();
    }

    @Test
    @DisplayName("多段含跨日：任一命中即营业中")
    void multipleSegmentsIncludingOvernight() {
        String hours = "09:00-12:00,22:00-02:00";
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(10, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(1, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen(hours, LocalTime.of(15, 0))).isFalse();
    }

    @Test
    @DisplayName("缺失/空白/格式非法/无法解析一律返回 null（不推断营业中）")
    void invalidReturnsNull() {
        for (String invalid : new String[]{null, "", "   ", "09:00", "09:00-", "09:00-24:00", "25:00-26:00",
                "9:00-18:00", "09:60-18:00", "09:00~18:00", "abc", "09:00-18:00,", ",09:00-18:00",
                "09:00-18:00,,10:00-11:00", "09:00-09:00"}) {
            assertThat(BusinessHoursParser.isOpen(invalid, LocalTime.of(10, 0)))
                    .as("非法营业时间应返回 null: %s", invalid).isNull();
        }
        assertThat(BusinessHoursParser.isOpen("09:00-18:00", null)).isNull();
    }

    @Test
    @DisplayName("时段两端与逗号周围空白可容忍，但空段仍视为非法")
    void whitespaceTolerance() {
        assertThat(BusinessHoursParser.isOpen(" 09:00-18:00 , 20:00-22:00 ", LocalTime.of(21, 0))).isTrue();
        assertThat(BusinessHoursParser.isOpen("09:00-18:00, ", LocalTime.of(10, 0))).isNull();
    }
}
