package com.sky.mapper;




import com.sky.entity.DishFlavor;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DishFlavorMapper {
    /**
     * 批量插入菜品口味
     * @param flavors
     */
    void insertBatch(@Param("flavors") List<DishFlavor> flavors);
    @Delete("delete from dish_flavor where dish_id = #{dish_id}")
    void deleteByDishId(Long dishid);
    @Select("select * from dish_flavor where dish_id = #{id}")
    List<DishFlavor> getByDishId(Long id);
}
