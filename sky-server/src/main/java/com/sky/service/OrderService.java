package com.sky.service;

import com.sky.dto.*;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.result.PageResult;
import com.sky.vo.OrderVO;

/**
 * 订单服务：用户端方法统一以user开头，与管理端方法区分
 */
public interface OrderService {

    //====================== 用户端 ======================

    OrderSubmitVO userSubmit(OrdersSubmitDTO ordersSubmitDTO);
    /**
     * 订单支付
     * @param ordersPaymentDTO
     * @return
     */
    OrderPaymentVO userPayment(OrdersPaymentDTO ordersPaymentDTO) throws Exception;

    /**
     * 支付成功，修改订单状态
     * @param outTradeNo
     */
    void paySuccess(String outTradeNo);

    /**
     * 历史订单分页查询
     *
     * @param ordersPageQueryDTO 分页参数（page、pageSize、status）
     * @return 分页结果
     */
    PageResult userHistoryOrders(OrdersPageQueryDTO ordersPageQueryDTO);

    OrderVO userOrderDetail(Long id);

    void userCancel(Long id);

    void userRepetition(Long id);

    void userReminder(Long id);

    //====================== 管理端 ======================

    /**
     * 管理端取消订单
     *
     * @param ordersCancelDTO 订单id、取消原因
     */
    void cancel(OrdersCancelDTO ordersCancelDTO);

    PageResult page(OrdersPageQueryDTO ordersPageQueryDTO);

    /**
     * 各个状态的订单数量统计
     *
     * @return 待接单、待派送、派送中的订单数量
     */
    OrderStatisticsVO statistics();

    /**
     * 管理端查询订单详情
     *
     * @param id 订单id
     * @return 订单信息（含订单明细和菜品摘要）
     */
    OrderVO getOrderDetails(Long id);

    void confirm(OrdersConfirmDTO ordersConfirmDTO);

    void rejection(OrdersRejectionDTO ordersRejectionDTO);

    void delivery(Long id);

    /**
     * 管理端完成订单：派送中(4) -> 已完成(5)
     *
     * @param id 订单id
     */
    void complete(Long id);
}
