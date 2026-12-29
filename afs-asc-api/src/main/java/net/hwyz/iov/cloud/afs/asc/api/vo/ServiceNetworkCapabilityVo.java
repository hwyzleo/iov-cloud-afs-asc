package net.hwyz.iov.cloud.afs.asc.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 服务能力配置项视图（{code,label,sort}）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceNetworkCapabilityVo {

    /** 能力编码 */
    private String code;

    /** 能力名称/标签（配置缺省回退 code） */
    private String label;

    /** 排序（升序） */
    private Integer sort;
}
