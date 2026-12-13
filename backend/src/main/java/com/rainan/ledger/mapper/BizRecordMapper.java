package com.rainan.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rainan.ledger.entity.BizRecord;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface BizRecordMapper extends BaseMapper<BizRecord> {

    @Update("UPDATE biz_record SET deleted = 1, deleted_at = #{deletedAt}, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND user_id = #{userId} AND deleted = 0")
    int softDelete(@Param("id") Long id,
                   @Param("userId") Long userId,
                   @Param("deletedAt") LocalDateTime deletedAt,
                   @Param("updatedAt") LocalDateTime updatedAt);

    @Select("SELECT id, user_id, category_id, type, amount, record_date, remark, mood_tag, receipt_path, "
            + "source, deleted, deleted_at, created_at, updated_at "
            + "FROM biz_record "
            + "WHERE user_id = #{userId} AND type = 1 AND deleted = 1 "
            + "ORDER BY deleted_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<BizRecord> selectTrashPage(@Param("userId") Long userId,
                                    @Param("limit") int limit,
                                    @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM biz_record WHERE user_id = #{userId} AND type = 1 AND deleted = 1")
    long countTrash(@Param("userId") Long userId);

    @Select("SELECT id, user_id, category_id, type, amount, record_date, remark, mood_tag, receipt_path, "
            + "source, deleted, deleted_at, created_at, updated_at "
            + "FROM biz_record WHERE id = #{id} AND deleted = 1")
    BizRecord selectTrashById(@Param("id") Long id);

    @Update("UPDATE biz_record SET deleted = 0, deleted_at = NULL, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND user_id = #{userId} AND deleted = 1")
    int restoreRecord(@Param("id") Long id,
                      @Param("userId") Long userId,
                      @Param("updatedAt") LocalDateTime updatedAt);

    @Delete("DELETE FROM biz_record WHERE id = #{id} AND user_id = #{userId} AND deleted = 1")
    int physicalDeleteTrashById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT id, user_id, category_id, type, amount, record_date, remark, mood_tag, receipt_path, "
            + "source, deleted, deleted_at, created_at, updated_at "
            + "FROM biz_record WHERE user_id = #{userId} AND deleted = 1")
    List<BizRecord> selectAllTrashByUserId(@Param("userId") Long userId);

    @Delete("DELETE FROM biz_record WHERE user_id = #{userId} AND deleted = 1")
    int physicalDeleteAllTrashByUserId(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM biz_record WHERE receipt_path = #{receiptPath}")
    long countByReceiptPath(@Param("receiptPath") String receiptPath);

    @Select("SELECT COUNT(*) FROM biz_record WHERE category_id = #{categoryId}")
    long countAllByCategoryId(@Param("categoryId") Long categoryId);

    @Select("SELECT receipt_path FROM biz_record WHERE user_id = #{userId} AND receipt_path IS NOT NULL")
    List<String> selectAllReceiptPathsByUserId(@Param("userId") Long userId);

    @Delete("DELETE FROM biz_record WHERE user_id = #{userId}")
    int physicalDeleteAllByUserId(@Param("userId") Long userId);
}
