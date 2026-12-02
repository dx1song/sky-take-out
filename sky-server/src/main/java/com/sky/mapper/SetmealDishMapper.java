package com.sky.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SetmealDishMapper {
    List<Long> getSetmealIdsByDishIds(List<Long> dishIds);

    /**
     * 根据套餐id删除套餐菜品关系（新增/修改/删除套餐时复用）
     * @param setmealId
     */
    void deleteBySetmealId(@Param("setmealId") Long setmealId);
}
