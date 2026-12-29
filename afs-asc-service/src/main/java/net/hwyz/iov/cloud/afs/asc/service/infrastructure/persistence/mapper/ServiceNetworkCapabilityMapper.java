package net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkCapabilityPo;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 服务网络服务能力子表 Mapper。
 *
 * @author hwyz_leo
 */
@Mapper
public interface ServiceNetworkCapabilityMapper extends BaseMapper<ServiceNetworkCapabilityPo> {

    /**
     * 物理删除某档案下全部能力项（整集合替换，避免逻辑删除与唯一约束冲突）。
     */
    @Delete("DELETE FROM tb_service_network_capability WHERE network_id = #{networkId}")
    int deleteByNetworkId(@Param("networkId") Long networkId);

    /**
     * 查询某档案下有效能力项。
     */
    @Select("SELECT * FROM tb_service_network_capability WHERE network_id = #{networkId} AND row_valid = 1 ORDER BY id ASC")
    List<ServiceNetworkCapabilityPo> selectActiveByNetworkId(@Param("networkId") Long networkId);

    /**
     * 批量查询多个档案下有效能力项。
     */
    @Select("<script>"
            + "SELECT * FROM tb_service_network_capability WHERE row_valid = 1 AND network_id IN "
            + "<foreach collection='networkIds' item='networkId' open='(' separator=',' close=')'>#{networkId}</foreach>"
            + " ORDER BY id ASC"
            + "</script>")
    List<ServiceNetworkCapabilityPo> selectActiveByNetworkIds(@Param("networkIds") Collection<Long> networkIds);
}
