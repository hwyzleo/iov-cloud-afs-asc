package net.hwyz.iov.cloud.afs.asc.api.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 临时暂停接单请求（pauseReason 必填 1~255，rowVersion 必填乐观锁；pauseStartTime 可选）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ServiceNetworkPauseVo {

    /** 暂停接单原因（必填，1~255） */
    private String pauseReason;

    /** 乐观锁版本（必填） */
    private Integer rowVersion;

    /** 暂停开始时间（可选，未传取服务端当前时间） */
    private LocalDateTime pauseStartTime;
}
