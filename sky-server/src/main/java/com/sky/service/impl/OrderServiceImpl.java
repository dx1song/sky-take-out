package com.sky.service.impl;

import com.alibaba.fastjson.JSON;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.context.BaseContext;
import com.sky.dto.*;
import com.sky.entity.*;
import com.sky.exception.AddressBookBusinessException;
import com.sky.exception.OrderBusinessException;
import com.sky.mapper.*;
import com.sky.result.PageResult;
import com.sky.service.OrderService;
import com.sky.utils.WeChatPayUtil;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import com.sky.websocket.WebSocketServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class OrderServiceImpl implements OrderService {
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private OrderDetailMapper orderDetailMapper;
    @Autowired
    private AddressBookMapper addressBookMapper;
    @Autowired
    private ShoppingCartMapper shoppingCartMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private WebSocketServer webSocketServer;
    //当前没有微信支付商户号，微信支付工具类暂时不使用，后续接入商户号时可恢复调用
    @Autowired
    private WeChatPayUtil weChatPayUtil;
@Transactional
    public OrderSubmitVO userSubmit(OrdersSubmitDTO ordersSubmitDTO) {
        AddressBook addressBook = addressBookMapper.getById(ordersSubmitDTO.getAddressBookId());
        if (addressBook == null){
            throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
        }
        long userId= BaseContext.getCurrentId();
        ShoppingCart shoppingCart = new ShoppingCart();
        shoppingCart.setUserId(userId);
        List<ShoppingCart> shoppingCartList = shoppingCartMapper.list(shoppingCart);
        if (shoppingCartList == null || shoppingCartList.size() == 0){
            throw new AddressBookBusinessException(MessageConstant.SHOPPING_CART_IS_NULL);
        }
        Orders orders = new Orders();
        BeanUtils.copyProperties(ordersSubmitDTO, orders);
        orders.setOrderTime(LocalDateTime.now());
        orders.setPayStatus(Orders.UN_PAID);
        orders.setUserId(userId);
        orders.setNumber(String.valueOf(System.currentTimeMillis()));
        orders.setStatus(Orders.PENDING_PAYMENT);
        orders.setPhone(addressBook.getPhone());
        orders.setConsignee(addressBook.getConsignee());
        orders.setAddress(getFullAddress(addressBook));
        orderMapper.insert(orders);

        List<OrderDetail> orderDetails = new ArrayList<>();
        for (ShoppingCart cart : shoppingCartList) {
            OrderDetail orderDetail = new OrderDetail();
            BeanUtils.copyProperties(cart, orderDetail);
            orderDetail.setOrderId(orders.getId());
            orderDetails.add(orderDetail);
        }
        orderDetailMapper.batchInsert(orderDetails);
        //下单成功后清空当前用户的购物车
        shoppingCartMapper.clean(userId);
        OrderSubmitVO orderSubmitVO = OrderSubmitVO.builder()
                .id(orders.getId())
                .orderNumber(orders.getNumber())
                .orderAmount(orders.getAmount())
                .orderTime(orders.getOrderTime())
                .build();
        return orderSubmitVO;





    }
    /**
     * 拼接完整收货地址：省 + 市 + 区 + 详细地址
     *
     * @param addressBook
     * @return
     */
    private String getFullAddress(AddressBook addressBook) {
        StringBuilder address = new StringBuilder();
        if (addressBook.getProvinceName() != null) {
            address.append(addressBook.getProvinceName());
        }
        if (addressBook.getCityName() != null) {
            address.append(addressBook.getCityName());
        }
        if (addressBook.getDistrictName() != null) {
            address.append(addressBook.getDistrictName());
        }
        if (addressBook.getDetail() != null) {
            address.append(addressBook.getDetail());
        }
        return address.toString();
    }

    /**
     * 订单支付
     * 当前项目没有微信支付商户号，无法调用微信统一下单接口，
     * 这里跳过微信支付，直接按支付成功处理，前端收到成功响应后跳转支付成功页面
     *
     * @param ordersPaymentDTO
     * @return
     */
    public OrderPaymentVO userPayment(OrdersPaymentDTO ordersPaymentDTO) throws Exception {
        String orderNumber = ordersPaymentDTO.getOrderNumber();
        //校验订单是否存在
        Orders ordersDB = orderMapper.getByNumber(orderNumber);
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //已支付的订单不允许重复支付
        if (Orders.PAID.equals(ordersDB.getPayStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_ALREADY_PAID);
        }
        //跳过微信支付，直接更新订单状态
        paySuccess(orderNumber, ordersPaymentDTO.getPayMethod());
        return new OrderPaymentVO();
    }

    /**
     * 支付成功，修改订单状态
     *
     * @param outTradeNo
     */
    public void paySuccess(String outTradeNo) {
        paySuccess(outTradeNo, null);
    }

    /**
     * 支付成功，修改订单状态
     *
     * @param outTradeNo 订单号
     * @param payMethod  支付方式，微信支付回调时为空
     */
    private void paySuccess(String outTradeNo, Integer payMethod) {

        // 根据订单号查询订单
        Orders ordersDB = orderMapper.getByNumber(outTradeNo);
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }

        // 根据订单id更新订单的状态、支付方式、支付状态、结账时间
        Orders orders = Orders.builder()
                .id(ordersDB.getId())
                .status(Orders.TO_BE_CONFIRMED)
                .payStatus(Orders.PAID)
                .payMethod(payMethod)
                .checkoutTime(LocalDateTime.now())
                .build();

        orderMapper.update(orders);
        //通过websocket向商家端浏览器推送新订单消息，type=1表示来单提醒
        Map<String, Object> map = new HashMap<>();
        map.put("type", 1);
        map.put("orderId", ordersDB.getId());
        map.put("content", "订单号：" + outTradeNo);
        String json = JSON.toJSONString(map);
        //商家端收到该消息后播放语音（如：您有新的订单，请及时处理）
        webSocketServer.sendToAllClient(json);
    }
    /**
     * 历史订单分页查询
     *
     * @param ordersPageQueryDTO 分页参数（page、pageSize、status），其中userId由Controller从登录token中填充
     * @return 分页结果
     */
    public PageResult userHistoryOrders(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageHelper.startPage(ordersPageQueryDTO.getPage(), ordersPageQueryDTO.getPageSize());
        Page<Orders> page = orderMapper.userHistoryOrders(ordersPageQueryDTO);

        List<OrderVO> orderVOList = new ArrayList<>();
        for (Orders orders : page.getResult()) {
            OrderVO orderVO = new OrderVO();
            BeanUtils.copyProperties(orders, orderVO);
            orderVO.setOrderDetailList(orderDetailMapper.getByOrderId(orders.getId()));
            orderVOList.add(orderVO);
        }
        return new PageResult(page.getTotal(), orderVOList);
    }
    public OrderVO userOrderDetail(Long id) {
        Orders orders = orderMapper.getById(id);
        OrderVO orderVO = new OrderVO();
        BeanUtils.copyProperties(orders, orderVO);
        orderVO.setOrderDetailList(orderDetailMapper.getByOrderId(id));
        return orderVO;
    }
    /**
     * 用户端取消订单：待付款(1)、待接单(2) -> 已取消(6)
     *
     * @param id 订单id
     */
    public void userCancel(Long id) {
        //校验订单是否存在
        Orders ordersDB = orderMapper.getById(id);
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //只有待付款、待接单的订单才能取消，商家接单后需由管理端处理
        if (!Orders.PENDING_PAYMENT.equals(ordersDB.getStatus())
                && !Orders.TO_BE_CONFIRMED.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = Orders.builder()
                .id(id)
                .status(Orders.CANCELLED)
                .cancelTime(LocalDateTime.now())
                .build();
        //已支付的订单取消后置为退款状态，后续接入微信支付商户号可改为调用真实退款接口
        if (Orders.PAID.equals(ordersDB.getPayStatus())) {
            orders.setPayStatus(Orders.REFUND);
        }
        orderMapper.update(orders);
    }
    /**
     * 用户再来一单：把原订单中的菜品明细重新加入当前用户的购物车
     *
     * @param id 订单id
     */
    public void userRepetition(Long id) {
        //先查询订单，校验订单是否存在
        Orders orders = orderMapper.getById(id);
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //购物车的数据来源于订单明细而不是订单主表，根据订单id查询明细
        List<OrderDetail> orderDetailList = orderDetailMapper.getByOrderId(id);
        if (orderDetailList == null || orderDetailList.isEmpty()) {
            throw new OrderBusinessException(MessageConstant.ORDER_DETAIL_IS_NULL);
        }
        //逐条把订单明细转换为购物车记录（id、orderId不拷贝，避免带入原订单明细的主键）
        Long userId = BaseContext.getCurrentId();
        for (OrderDetail orderDetail : orderDetailList) {
            ShoppingCart shoppingCart = new ShoppingCart();
            BeanUtils.copyProperties(orderDetail, shoppingCart, "id", "orderId");
            shoppingCart.setUserId(userId);
            shoppingCart.setCreateTime(LocalDateTime.now());
            shoppingCartMapper.insert(shoppingCart);
        }
    }




    /**
     * 管理端取消订单：把订单状态置为已取消，已支付的订单同时标记为退款
     *
     * @param ordersCancelDTO 订单id、取消原因
     */
    public void cancel(OrdersCancelDTO ordersCancelDTO) {
        //校验订单是否存在
        Orders ordersDB = orderMapper.getById(ordersCancelDTO.getId());
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //已完成(5)的订单也允许取消（用于售后），只有已取消(6)的订单不能重复取消
        if (Orders.CANCELLED.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = Orders.builder()
                .id(ordersCancelDTO.getId())
                .status(Orders.CANCELLED)
                .cancelReason(ordersCancelDTO.getCancelReason())
                .cancelTime(LocalDateTime.now())
                .build();
        //项目暂未接入微信支付商户号，退款只更新支付状态，后续接入后可改为调用微信退款接口
        if (Orders.PAID.equals(ordersDB.getPayStatus())) {
            orders.setPayStatus(Orders.REFUND);
        }
        orderMapper.update(orders);
    }
    /**
     * 管理端订单搜索
     *
     * @param ordersPageQueryDTO 查询条件（订单号、手机号、下单时间区间、订单状态）
     * @return 分页结果
     */
    public PageResult page(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageHelper.startPage(ordersPageQueryDTO.getPage(), ordersPageQueryDTO.getPageSize());
        Page<Orders> page = orderMapper.page(ordersPageQueryDTO);
        return new PageResult(page.getTotal(), page.getResult());
    }
    /**
     * 各个状态的订单数量统计
     *
     * @return 待接单、待派送、派送中的订单数量
     */
    public OrderStatisticsVO statistics() {
        OrderStatisticsVO orderStatisticsVO = new OrderStatisticsVO();
        orderStatisticsVO.setToBeConfirmed(orderMapper.countByStatus(Orders.TO_BE_CONFIRMED));
        orderStatisticsVO.setConfirmed(orderMapper.countByStatus(Orders.CONFIRMED));
        orderStatisticsVO.setDeliveryInProgress(orderMapper.countByStatus(Orders.DELIVERY_IN_PROGRESS));
        return orderStatisticsVO;
    }
    /**
     * 管理端查询订单详情：订单主表信息 + 订单明细 + 菜品摘要
     *
     * @param id 订单id
     * @return 订单信息
     */
    public OrderVO getOrderDetails(Long id) {
        //校验订单是否存在
        Orders orders = orderMapper.getById(id);
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //查询订单明细
        List<OrderDetail> orderDetailList = orderDetailMapper.getByOrderId(id);
        OrderVO orderVO = new OrderVO();
        BeanUtils.copyProperties(orders, orderVO);
        orderVO.setOrderDetailList(orderDetailList);
        //管理端订单详情需要展示菜品摘要，如：宫保鸡丁*2;米饭*1;
        orderVO.setOrderDishes(getOrderDishesStr(orderDetailList));
        return orderVO;
    }
    
    /**
     * 把订单明细拼接成菜品摘要字符串
     *
     * @param orderDetailList 订单明细
     * @return 如：宫保鸡丁*2;米饭*1;
     */
    private String getOrderDishesStr(List<OrderDetail> orderDetailList) {
        StringBuilder orderDishes = new StringBuilder();
        if (orderDetailList != null) {
            for (OrderDetail orderDetail : orderDetailList) {
                orderDishes.append(orderDetail.getName())
                        .append("*")
                        .append(orderDetail.getNumber())
                        .append(";");
            }
        }
        return orderDishes.toString();
    }
    /**
     * 管理端接单：待接单(2) -> 已接单(3)
     *
     * @param ordersConfirmDTO 订单id
     */
    public void confirm(OrdersConfirmDTO ordersConfirmDTO) {
        //校验订单是否存在
        Orders ordersDB = orderMapper.getById(ordersConfirmDTO.getId());
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //只有待接单的订单才能接单
        if (!Orders.TO_BE_CONFIRMED.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = Orders.builder()
                .id(ordersConfirmDTO.getId())
                .status(Orders.CONFIRMED)
                .build();
        orderMapper.update(orders);
    }
    /**
     * 管理端拒单：待接单(2) -> 已取消(6)
     *
     * @param ordersRejectionDTO 订单id、拒单原因
     */
    public void rejection(OrdersRejectionDTO ordersRejectionDTO) {
        //校验订单是否存在
        Orders ordersDB = orderMapper.getById(ordersRejectionDTO.getId());
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //只有待接单的订单才能拒单
        if (!Orders.TO_BE_CONFIRMED.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = Orders.builder()
                .id(ordersRejectionDTO.getId())
                .status(Orders.CANCELLED)
                .cancelReason(ordersRejectionDTO.getRejectionReason())
                .cancelTime(LocalDateTime.now())
                .build();
        //项目暂未接入微信支付商户号，退款只更新支付状态，后续接入后可改为调用微信退款接口
        if (Orders.PAID.equals(ordersDB.getPayStatus())) {
            orders.setPayStatus(Orders.REFUND);
        }
        orderMapper.update(orders);
    }
    /**
     * 管理端派送订单：已接单(3) -> 派送中(4)
     *
     * @param id 订单id
     */
    public void delivery(Long id) {
        //校验订单是否存在
        Orders ordersDB = orderMapper.getById(id);
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //只有已接单的订单才能派送
        if (!Orders.CONFIRMED.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = Orders.builder()
                .id(id)
                .status(Orders.DELIVERY_IN_PROGRESS)
                .build();
        orderMapper.update(orders);
    }

    /**
     * 管理端完成订单：派送中(4) -> 已完成(5)
     *
     * @param id 订单id
     */
    public void complete(Long id) {
        //校验订单是否存在
        Orders ordersDB = orderMapper.getById(id);
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        //只有派送中的订单才能完成
        if (!Orders.DELIVERY_IN_PROGRESS.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = Orders.builder()
                .id(id)
                .status(Orders.COMPLETED)
                .deliveryTime(LocalDateTime.now())
                .build();
        orderMapper.update(orders);

    }
    public void userReminder(Long id) {
        Orders ordersDB = orderMapper.getById(id);
        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        Map<String, Object> map = new HashMap<>();
        map.put("type", 2);
        map.put("orderId", ordersDB.getId());
        map.put("content", "订单号：" + ordersDB.getNumber());
        String json = JSON.toJSONString(map);
        webSocketServer.sendToAllClient(json);
    }
}
