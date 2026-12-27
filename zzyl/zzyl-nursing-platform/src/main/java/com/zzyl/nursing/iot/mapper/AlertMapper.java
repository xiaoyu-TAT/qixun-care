package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertQuery;
import com.zzyl.nursing.iot.AlertRecord;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

/**
 * 查询监测证据，保存报警与收件关系，并按当前状态执行接单和办结。
 *
 * @author zzyl
 */
public interface AlertMapper
{
    /** 设备当前绑定及有效入住共同限定的监测时段和老人归属。 */
    @Getter
    @Setter
    class Scope
    {
        private LocalDateTime since;
        private LocalDateTime until;
        private Long elderId;
    }

    /**
     * 按本次入住和设备绑定筛选长期未上报有效读数的手表或睡眠带。
     *
     * @param deviceId 指定设备时复核单台并补齐快照，为空时批量筛选
     * @param now 检查时刻
     * @param minutes 无有效读数的超时分钟数
     * @return 达到超时条件且本轮仍需报警的设备
     */
    List<AlertRecord> reportTimeouts(@Param("deviceId") Long deviceId, @Param("now") LocalDateTime now,
                                     @Param("minutes") int minutes);

    /**
     * 筛选判定窗口内有上报且绑定版本仍有效的设备指标。
     *
     * @param start 窗口起点，包含该时刻
     * @param end 窗口终点，不含该时刻
     * @return 按设备、绑定版本、服务和指标去重的判定来源
     */
    List<AlertRecord> sources(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 核实设备绑定版本并加锁，老人异常或随身设备还需核实当前入住。
     *
     * @param source 待判定的设备与绑定快照
     * @param type 判断是否需要入住信息的报警类型
     * @return 锁定后的有效监测范围，绑定或入住失效时为空
     */
    Scope lockSource(@Param("source") AlertRecord source, @Param("type") int type);

    /**
     * 按上报时刻取每分钟最后一条读数，供连续阈值判定。
     *
     * @param source 指定设备、绑定版本、服务和指标的快照
     * @param start 取样起点，包含该时刻
     * @param end 取样终点，不含该时刻
     * @return 按上报时间升序排列的分钟读数
     */
    List<AlertRecord> minutes(@Param("source") AlertRecord source, @Param("start") LocalDateTime start,
                              @Param("end") LocalDateTime end);

    /**
     * 核查同一规则版本、设备绑定和老人名下的报警，避免重复使用持续周期。
     *
     * @param source 含候选报警分钟和归属的快照
     * @param start 查重起点，包含该时刻
     * @param end 查重终点，不含该时刻
     * @param since 本次有效监测起点，同一分钟的报警始终计入查重
     * @return 是否已有与候选报警冲突的记录
     */
    boolean overlaps(@Param("source") AlertRecord source, @Param("start") LocalDateTime start,
                     @Param("end") LocalDateTime end, @Param("since") LocalDateTime since);

    /**
     * 保存触发报警的规则、设备和读数快照。
     *
     * @param record 待保存的报警，写入后回填报警编号
     */
    void insert(AlertRecord record);

    /**
     * 按报警类型确定管理员及负责护理员或维修人员，固定本次收件范围。
     *
     * @param record 已生成编号且包含报警类型和老人归属的记录
     */
    void addRecipients(AlertRecord record);

    /**
     * 读取报警生成时确定的收件关系。
     *
     * @param id 报警编号
     * @return 原收件人的用户编号列表
     */
    List<Long> recipients(@Param("id") Long id);

    /**
     * 仅在当前用户收到的报警中筛选记录并计算本人负责和待接班状态。
     *
     * @param query 收件箱筛选条件
     * @param user 当前收件人的用户编号
     * @return 按报警编号倒序排列的收件记录
     */
    List<AlertRecord> list(@Param("query") AlertQuery query, @Param("user") Long user);

    /**
     * 在当前用户的收件箱中查找指定报警的处理状态和归属。
     *
     * @param id 报警编号
     * @param user 当前用户编号
     * @return 本人收到的报警，未收到时为空
     */
    AlertRecord find(@Param("id") Long id, @Param("user") Long user);

    /**
     * 依据当前账号和有效角色复核报警权限。
     *
     * @param user 申请处理报警的用户编号
     * @return 当前用户是否仍具备查看和处理资格
     */
    boolean canHandle(@Param("user") Long user);

    /**
     * 仅允许原收件人接手待接单报警，原子写入接单人、负责人和接单时间。
     *
     * @param id 报警编号
     * @param user 发起接单的用户编号
     * @return 接单成功为 1，未取得该报警时为 0
     */
    int claim(@Param("id") Long id, @Param("user") Long user);

    /**
     * 仅允许仍在收件范围内的当前负责人办结报警，同时清除待确认交班。
     *
     * @param id 报警编号
     * @param user 当前负责人编号
     * @param name 办结时记录的处理人名称
     * @param result 已去除首尾空白的处理结果
     * @return 成功办结的报警数
     */
    int resolve(@Param("id") Long id, @Param("user") Long user, @Param("name") String name, @Param("result") String result);
}
