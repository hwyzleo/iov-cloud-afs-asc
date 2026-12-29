package net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import net.hwyz.iov.cloud.afs.asc.service.infrastructure.persistence.po.ServiceNetworkPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/**
 * 服务网络档案 Mapper。
 *
 * @author hwyz_leo
 */
@Mapper
public interface ServiceNetworkMapper extends BaseMapper<ServiceNetworkPo> {

    /**
     * 按门店代码查询有效档案（row_valid=1）。
     */
    @Select("SELECT * FROM tb_service_network WHERE dealership_code = #{dealershipCode} AND row_valid = 1 LIMIT 1")
    ServiceNetworkPo selectActiveByDealershipCode(@Param("dealershipCode") String dealershipCode);

    /**
     * 统计门店代码占用数（包含逻辑删除记录，用于 dealership_code 唯一校验）。
     */
    @Select("SELECT COUNT(1) FROM tb_service_network WHERE dealership_code = #{dealershipCode}")
    long countByDealershipCodeIncludingInvalid(@Param("dealershipCode") String dealershipCode);

    /**
     * 按门店代码批量查询有效档案（row_valid=1）。
     */
    @Select("<script>"
            + "SELECT * FROM tb_service_network WHERE row_valid = 1 AND dealership_code IN "
            + "<foreach collection='codes' item='code' open='(' separator=',' close=')'>#{code}</foreach>"
            + "</script>")
    List<ServiceNetworkPo> selectActiveByDealershipCodes(@Param("codes") Collection<String> codes);

    /**
     * 乐观锁更新售后授权/展示/描述字段（row_version 条件更新 +1）。
     */
    @Update("UPDATE tb_service_network SET "
            + "authorization_status = #{po.authorizationStatus}, "
            + "authorization_start_date = #{po.authorizationStartDate}, "
            + "authorization_end_date = #{po.authorizationEndDate}, "
            + "authorization_granted_at = #{po.authorizationGrantedAt}, "
            + "authorization_revoked_at = #{po.authorizationRevokedAt}, "
            + "display_status = #{po.displayStatus}, "
            + "description = #{po.description}, "
            + "modify_by = #{po.modifyBy}, "
            + "modify_time = #{po.modifyTime}, "
            + "row_version = row_version + 1 "
            + "WHERE id = #{po.id} AND row_version = #{expectedRowVersion} AND row_valid = 1")
    int updateArchiveWithVersion(@Param("po") ServiceNetworkPo po,
                                 @Param("expectedRowVersion") Integer expectedRowVersion);

    /**
     * 乐观锁暂停接单（仅 ACCEPTING -> PAUSED，row_version +1）。
     */
    @Update("UPDATE tb_service_network SET "
            + "accept_status = 'PAUSED', "
            + "pause_reason = #{pauseReason}, "
            + "pause_start_time = #{pauseStartTime}, "
            + "modify_by = #{modifyBy}, "
            + "modify_time = #{modifyTime}, "
            + "row_version = row_version + 1 "
            + "WHERE id = #{id} AND row_version = #{expectedRowVersion} AND row_valid = 1 "
            + "AND accept_status = 'ACCEPTING'")
    int pauseAcceptWithVersion(@Param("id") Long id,
                               @Param("pauseReason") String pauseReason,
                               @Param("pauseStartTime") LocalDateTime pauseStartTime,
                               @Param("modifyBy") String modifyBy,
                               @Param("modifyTime") Date modifyTime,
                               @Param("expectedRowVersion") Integer expectedRowVersion);

    /**
     * 乐观锁恢复接单（仅 PAUSED/UNAVAILABLE -> ACCEPTING，清空暂停原因/时间，row_version +1）。
     */
    @Update("UPDATE tb_service_network SET "
            + "accept_status = 'ACCEPTING', "
            + "pause_reason = NULL, "
            + "pause_start_time = NULL, "
            + "modify_by = #{modifyBy}, "
            + "modify_time = #{modifyTime}, "
            + "row_version = row_version + 1 "
            + "WHERE id = #{id} AND row_version = #{expectedRowVersion} AND row_valid = 1 "
            + "AND accept_status IN ('PAUSED', 'UNAVAILABLE')")
    int resumeAcceptWithVersion(@Param("id") Long id,
                                @Param("modifyBy") String modifyBy,
                                @Param("modifyTime") Date modifyTime,
                                @Param("expectedRowVersion") Integer expectedRowVersion);
}
