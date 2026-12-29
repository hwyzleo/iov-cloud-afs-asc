package net.hwyz.iov.cloud.afs.asc.api.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 恢复接单请求（rowVersion 必填乐观锁）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ServiceNetworkResumeVo {

    /** 乐观锁版本（必填） */
    private Integer rowVersion;
}
