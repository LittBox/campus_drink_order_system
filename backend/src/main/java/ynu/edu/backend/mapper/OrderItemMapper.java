package ynu.edu.backend.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import ynu.edu.backend.entity.OrderItem;




@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItem>{
    
}
