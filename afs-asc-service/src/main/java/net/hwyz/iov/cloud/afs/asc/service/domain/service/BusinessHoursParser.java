package net.hwyz.iov.cloud.afs.asc.service.domain.service;

import net.hwyz.iov.cloud.afs.asc.api.constant.ServiceNetworkConstants;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 门店营业时间解析（AFS-ASC-DSN-CR-001 D-004/Q8）。
 * <p>
 * 24 小时制 {@code HH:mm-HH:mm}，多时段英文逗号分隔，支持跨日（如 22:00-02:00）；
 * 业务时区由调用方固定为 Asia/Shanghai。缺失/格式非法/无法解析返回 null（不推断营业中）。
 * 时段判定区间为左闭右开 [start, end)；跨日时段为 [start, 24:00) ∪ [00:00, end)。
 *
 * @author hwyz_leo
 */
public final class BusinessHoursParser {

    private static final Pattern SEGMENT_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d-([01]\\d|2[0-3]):[0-5]\\d$");

    private BusinessHoursParser() {
    }

    /**
     * 解析并判断给定时刻是否处于营业时间内。
     *
     * @param businessHours 营业时间原始值（来自 ORG）
     * @param time          待判定时刻（Asia/Shanghai 墙钟时间）
     * @return true-营业时间内；false-非营业时间；null-缺失/格式非法/无法解析（未知）
     */
    public static Boolean isOpen(String businessHours, LocalTime time) {
        if (businessHours == null || time == null) {
            return null;
        }
        String trimmed = businessHours.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String[] segments = trimmed.split(",", -1);
        if (segments.length == 0) {
            return null;
        }
        List<TimeRange> ranges = new ArrayList<>(segments.length);
        for (String rawSegment : segments) {
            String segment = rawSegment.trim();
            if (segment.isEmpty()) {
                return null;
            }
            Matcher matcher = SEGMENT_PATTERN.matcher(segment);
            if (!matcher.matches()) {
                return null;
            }
            LocalTime start = parseTime(segment.substring(0, 5));
            LocalTime end = parseTime(segment.substring(6, 11));
            if (start == null || end == null) {
                return null;
            }
            if (start.equals(end)) {
                // 起止相同的零长度时段语义不明，按无法解析处理，不推断营业中
                return null;
            }
            ranges.add(new TimeRange(start, end));
        }
        for (TimeRange range : ranges) {
            if (range.contains(time)) {
                return true;
            }
        }
        return false;
    }

    private static LocalTime parseTime(String hhmm) {
        try {
            String[] parts = hhmm.split(":");
            return LocalTime.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private record TimeRange(LocalTime start, LocalTime end) {
        boolean contains(LocalTime time) {
            if (start.isBefore(end)) {
                return !time.isBefore(start) && time.isBefore(end);
            }
            // 跨日：如 22:00-02:00
            return !time.isBefore(start) || time.isBefore(end);
        }
    }
}
