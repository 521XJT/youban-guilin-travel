package com.guilin.tourism.domain.mapper.route;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.domain.row.DistributionRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** 用户路线方案 Mapper（路线与算法域）。 */
@Mapper
public interface UserRouteMapper extends BaseMapper<UserRoute> {

    /** 热门路线排行：按被生成 / 收藏的次数统计 */
    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT route_name AS label, COUNT(*) AS cnt FROM user_route "
            + "WHERE is_deleted = 0 GROUP BY route_name ORDER BY cnt DESC LIMIT 8")
    List<DistributionRow> topRoutes();
}