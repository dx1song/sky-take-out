package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.annotation.AutoFill;
import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Setmeal;
import com.sky.entity.SetmealDish;
import com.sky.enumeration.OperationType;
import com.sky.vo.SetmealVO;
import lombok.Value;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SetmealMapper {

    Page<SetmealVO> pageQuery(SetmealPageQueryDTO setmealPageQueryDTO);

    @AutoFill(value = OperationType.INSERT)
    int insert(Setmeal setmeal);

    @AutoFill(value = OperationType.UPDATE)
    int update(Setmeal setmeal);

    int insertSetmealDishes(@Param("setmealDishes") List<SetmealDish> setmealDishes);

    @Select("SELECT * FROM setmeal WHERE id = #{id}")
    SetmealDTO getById(Long id);

    int deleteBatch(@Param("ids") List<Long> ids);

}
