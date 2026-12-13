package com.sky.dto;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class OrdersPageQueryDTO implements Serializable {

    @ApiModelProperty("页面")
    private int page = 1;

    @ApiModelProperty("每页记录数")
    private int pageSize = 10;

    /**
     * 以下字段仅供管理端订单搜索使用
     */
    @ApiModelProperty("订单号")
    private String number;

    @ApiModelProperty("手机号")
    private String phone;

    @ApiModelProperty("订单状态")
    private Integer status;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @ApiModelProperty("下单开始时间")
    private LocalDateTime beginTime;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @ApiModelProperty("下单结束时间")
    private LocalDateTime endTime;

    /**
     * 下单用户id，由服务端从登录token中解析后填充，不需要前端传递
     */
    @ApiModelProperty(hidden = true)
    private Long userId;

}
