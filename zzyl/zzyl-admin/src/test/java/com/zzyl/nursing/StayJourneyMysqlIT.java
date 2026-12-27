package com.zzyl.nursing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.booking.CareOrderService;
import com.zzyl.nursing.booking.OrderForm;
import com.zzyl.nursing.booking.mapper.BookingMemberMapper;
import com.zzyl.nursing.booking.mapper.BookingOrderMapper;
import com.zzyl.nursing.care.CareFamilyService;
import com.zzyl.nursing.care.CareOperations;
import com.zzyl.nursing.care.CarePlanner;
import com.zzyl.nursing.care.CareRequest;
import com.zzyl.nursing.care.mapper.CareFamilyMapper;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.dto.CheckInConfigDto;
import com.zzyl.nursing.dto.CheckInContractDto;
import com.zzyl.nursing.dto.CheckInElderDto;
import com.zzyl.nursing.dto.ElderFamilyDto;
import com.zzyl.nursing.dto.AbstractStayChange;
import com.zzyl.nursing.iot.AlertRecord;
import com.zzyl.nursing.iot.FamilyBinding;
import com.zzyl.nursing.iot.MemberHealthService;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.MemberHealthMapper;
import com.zzyl.nursing.mapper.CheckInMapper;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.mapper.StayLifecycleMapper;
import com.zzyl.nursing.service.ContractNumberGenerator;
import com.zzyl.nursing.service.StayLifecycleService;
import com.zzyl.nursing.service.impl.CheckInServiceImpl;
import com.zzyl.nursing.vo.StayTimeline;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.LocalCacheScope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 仅在本次 CI 的临时 MySQL 验证同一长者两次入住。所有跨模块读写共用一个回滚事务。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_CI_RUN", matches = "[0-9a-f]{32}")
class StayJourneyMysqlIT
{
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
    private final String phone = "0".repeat(11);
    private JdbcTemplate db;
    private CheckInMapper stays;
    private CheckInServiceImpl admissions;
    private StayLifecycleService lifecycle;
    private CarePlanner planner;
    private CareOperations care;
    private CareFamilyService feedback;
    private MemberHealthService family;
    private CareOrderService orders;
    private AlertMapper alerts;
    private long bed, level, project, member, firstNurse, nextNurse;

    @Test
    void careAndBillingBelongToTheOriginalStayEvenAfterReadmission() throws Exception
    {
        String run = System.getenv("ZZYL_CI_RUN");
        String port = System.getenv("ZZYL_DB_PORT");
        String password = System.getenv("ZZYL_DB_PASSWORD");
        assertTrue(port != null && port.matches("[1-9][0-9]{0,4}") && Integer.parseInt(port) <= 65535);
        assertTrue(password != null && !password.isBlank());
        var source = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", password);
        db = new JdbcTemplate(source);
        configure(source);
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            assertEquals(run, db.queryForObject("select id from ci_instance where database()='zzyl'", String.class));
            prepare(run);
            long first = admit(today.minusDays(2).atTime(8, 0));
            long elder = stays.contract(first).getElderId();
            long link = bind(elder);
            handOverAndExecute(first, link);
            long order = completeOrder(first, link, elder, run);
            checkout(first);

            long second = admit(today.atStartOfDay());
            assertNotEquals(first, second);
            assertEquals(elder, stays.contract(second).getElderId());
            assertTrue(family.family(member).isEmpty());
            long current = bind(elder);
            assertNotEquals(link, current);
            verifyIsolation(second, elder, link, current, order);
            verifyBedMove(second, run);
        });
    }

    private void configure(DriverManagerDataSource source) throws Exception
    {
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        var config = new Configuration();
        config.setLocalCacheScope(LocalCacheScope.STATEMENT);
        factory.setConfiguration(config);
        factory.setTypeAliasesPackage("com.zzyl.nursing.domain");
        factory.setMapperLocations(Stream.of("CheckIn", "Facility", "StayLifecycle", "CareTask", "CareFamily",
            "FamilyMember", "MemberHealth", "BookingMember", "BookingOrder", "Alert")
            .map(name -> new ClassPathResource("mapper/nursing/" + name + "Mapper.xml"))
            .toArray(ClassPathResource[]::new));
        var sql = new SqlSessionTemplate(factory.getObject());
        stays = sql.getMapper(CheckInMapper.class);
        alerts = sql.getMapper(AlertMapper.class);
        var facilities = sql.getMapper(FacilityMapper.class);
        var numbers = new ContractNumberGenerator();
        var tasks = sql.getMapper(CareTaskMapper.class);
        admissions = new CheckInServiceImpl(stays, facilities, numbers, new ObjectMapper());
        lifecycle = new StayLifecycleService(sql.getMapper(StayLifecycleMapper.class), stays, facilities, numbers, tasks);
        planner = new CarePlanner(tasks, 60);
        care = new CareOperations(tasks);
        feedback = new CareFamilyService(sql.getMapper(CareFamilyMapper.class));
        family = new MemberHealthService(sql.getMapper(MemberHealthMapper.class), sql.getMapper(FamilyMemberMapper.class));
        orders = new CareOrderService(sql.getMapper(BookingMemberMapper.class), sql.getMapper(BookingOrderMapper.class));
    }

    private void prepare(String run)
    {
        String name = "合成旅程" + run.substring(0, 10);
        long floor = insert("insert into floor(name) values(?)", name);
        long type = insert("insert into room_type(name,bed_count,price) values(?,1,100)", name);
        long room = insert("insert into room(floor_id,room_type_id,code) values(?,?,?)", floor, type, name);
        bed = insert("insert into bed(room_id,bed_number) values(?,?)", room, name);
        project = insert("insert into nursing_project(name,unit,price,status) values(?,'次',12.50,1)", name);
        long plan = insert("insert into nursing_plan(plan_name,status) values(?,1)", name);
        level = insert("insert into nursing_level(name,plan_id,fee,status) values(?,?,50,1)", name, plan);
        var created = today.minusDays(3).atStartOfDay();
        db.update("insert into nursing_project_plan(plan_id,project_id,execute_cycle,execute_frequency,execute_time,"
            + "create_time,update_time) values(?,?,0,2,'10:00、20:00',?,?)", plan, project, created, created);
        firstNurse = nurse(name + "甲");
        nextNurse = nurse(name + "乙");
        member = insert("insert into family_member(open_id,name,phone) values(?,'合成家属',?)", "stay-" + run, phone);
    }

    private long nurse(String name)
    {
        long user = insert("insert into sys_user(user_name,nick_name) values(?,?)", name, name);
        assertEquals(1, db.update("insert into sys_user_role(user_id,role_id) select ?,role_id from sys_role "
            + "where role_key='iot_nurse' and status='0' and del_flag='0'", user));
        return user;
    }

    private long insert(String sql, Object... args)
    {
        assertEquals(1, db.update(sql, args));
        return db.queryForObject("select last_insert_id()", Long.class);
    }

    private long admit(LocalDateTime start)
    {
        var elder = new CheckInElderDto();
        elder.setName("合成长者");
        elder.setIdCardNo("000000" + "19500101" + "000X");
        elder.setBirthday(LocalDate.of(1950, 1, 1));
        elder.setSex(0);
        elder.setPhone(phone);
        elder.setAddress("合成住址");
        var contact = new ElderFamilyDto();
        contact.setName("合成家属");
        contact.setKinship("0");
        contact.setPhone(phone);
        var contract = new CheckInContractDto();
        contract.setContractName("合成入住合同");
        contract.setSignDate(start);
        contract.setThirdPartyName(contact.getName());
        contract.setThirdPartyPhone(phone);
        contract.setAgreementPath("/common/attachments/local/contract/2026/01/" + "0".repeat(32) + ".pdf");
        var config = new CheckInConfigDto();
        config.setBedId(bed);
        config.setNursingLevelId(level);
        config.setBedFee(BigDecimal.valueOf(100));
        config.setNursingFee(BigDecimal.valueOf(50));
        config.setStartDate(start);
        config.setEndDate(start.plusDays(10));
        config.setFeeStartDate(start);
        config.setFeeEndDate(config.getEndDate());
        var form = new CheckInApplyDto();
        form.setCheckInElderDto(elder);
        form.setElderFamilyDtoList(List.of(contact));
        form.setCheckInContractDto(contract);
        form.setCheckInConfigDto(config);
        assertEquals(1, admissions.apply(form, "合成办理员"));
        long stay = stays.activeByBed(bed);
        assertEquals(1, stays.contract(stay).getStatus());
        assertEquals("ACTIVE", lifecycle.timeline(stay).getStayState());
        return stay;
    }

    private long bind(long elder)
    {
        var form = new FamilyBinding();
        form.setName("合成长者");
        form.setIdCard("000000" + "19500101" + "000X");
        form.setRemark("合成家属");
        family.bind(member, form);
        var bound = family.family(member);
        assertEquals(1, bound.size());
        assertEquals(elder, bound.get(0).getElderId());
        return bound.get(0).getMid();
    }

    private void handOverAndExecute(long stay, long link)
    {
        // 以昨日固定班次模拟首日之后的护理，避免临近午夜运行时排不到当天任务。
        assertEquals(1, db.update("update check_in set create_time=start_date where id=?", stay));
        var at = today.minusDays(1).atTime(10, 0);
        assertEquals(2, planner.generate(stay, at).getCreated());
        assertEquals(0, planner.generate(stay, at).getCreated());
        long task = db.queryForObject("select id from care_task where check_in_id=? and scheduled_at=?",
            Long.class, stay, at);
        var assign = new CareRequest.Assignment();
        assign.setVersion(0);
        assign.setUserId(firstNurse);
        assign.setSaveDuty(true);
        care.assign(task, firstNurse, assign, at);
        var handover = new CareRequest.Target();
        handover.setVersion(1);
        handover.setUserId(nextNurse);
        care.handover(task, firstNurse, handover, at.plusMinutes(1));
        var confirm = new CareRequest();
        confirm.setVersion(2);
        care.confirm(task, nextNurse, confirm, at.plusMinutes(2));
        var result = new CareRequest.Execution();
        result.setVersion(3);
        result.setAbnormal(false);
        var done = at.plusMinutes(3);
        care.execute(task, nextNurse, result, done);
        assertEquals(nextNurse, db.queryForObject("select executor_id from care_task where id=?", Long.class, task));
        var rows = feedback.feedback(member, link, null, 1, done).getRecords();
        assertEquals(1, rows.size());
        assertEquals(at, rows.get(0).getScheduledAt());
        assertEquals(done, rows.get(0).getExecutedAt());
        assertEquals(1, rows.get(0).getStatus());
    }

    private OrderForm.Submit order(long link, long elder)
    {
        var form = new OrderForm.Submit();
        form.setLinkId(link);
        form.setElderId(elder);
        form.setProjectId(project);
        form.setServiceTime(today.plusDays(1).atTime(11, 0));
        return form;
    }

    private long completeOrder(long stay, long link, long elder, String request)
    {
        var form = order(link, elder);
        var quote = orders.quote(member, form);
        assertEquals(stay, quote.getCheckInId());
        form.setExpectedName(quote.getProjectName());
        form.setExpectedAmount(quote.getAmount());
        form.setExpectedUnit(quote.getUnit());
        form.setRequestId(request);
        long order = orders.submit(member, form);
        // 合成订单移到已到期时点，不等待真实时间，不直接改服务状态或账单。
        assertEquals(1, db.update("update care_order set create_time=?,service_time=? where id=? and status=0",
            today.minusDays(1).atTime(11, 0), today.minusDays(1).atTime(11, 30), order));
        orders.start(order, nextNurse);
        var pending = lifecycle.review(stay).getOrders();
        assertEquals(1, pending.size());
        assertEquals(order, pending.get(0).getId());
        assertEquals(3, pending.get(0).getStatus());
        orders.complete(order, nextNurse, "已完成合成护理");
        var finished = orders.memberOrder(member, order);
        assertEquals(1, finished.getStatus());
        assertNotNull(finished.getBillId());
        assertEquals(new BigDecimal("12.50"), orders.bill(member, finished.getBillId()).getAmount());
        orders.confirmBill(member, finished.getBillId());
        assertNotNull(orders.memberOrder(member, order).getConfirmedAt());
        return order;
    }

    private void verifyBedMove(long stay, String run)
    {
        long room = db.queryForObject("select room_id from bed where id=?", Long.class, bed);
        long target = insert("insert into bed(room_id,bed_number) values(?,?)", room, "替换床" + run.substring(0, 8));
        long device = insert("insert into device (iot_id,node_id,device_name,product_key,product_name,location_type,"
            + "physical_location_type,binding_location,device_description,remark,create_by,binding_time)"
            + " values (?,?,?,'demo','睡眠监测带',1,2,?,'test','test','demo',curdate()-interval 2 day)",
            run, run, "合成设备", target);
        var form = new AbstractStayChange.Move();
        form.setVersion(0);
        form.setBedId(target);
        form.setRoomId(room);
        form.setBedFee(BigDecimal.valueOf(100));
        assertEquals(1, lifecycle.move(stay, form, "合成办理员"));
        var moved = db.queryForObject("select changed_at from stay_change where check_in_id=? and action_type='MOVE'",
            LocalDateTime.class, stay);
        AlertRecord candidate = new AlertRecord();
        candidate.setDeviceId(device);
        candidate.setPhysicalLocationType(2);
        candidate.setBindingVersion(1);
        assertEquals(moved, alerts.lockSource(candidate, 0).getSince());
        assertTrue(alerts.reportTimeouts(device, moved.plusMinutes(14), 15).isEmpty());
        assertEquals(stay, alerts.reportTimeouts(device, moved.plusMinutes(15), 15).get(0).getReportCheckInId());
    }

    private void checkout(long stay)
    {
        var review = lifecycle.review(stay);
        assertTrue(review.getOrders().isEmpty());
        assertEquals(1, review.getTasks().size());
        var form = new AbstractStayChange.Checkout();
        form.setConfirmed(true);
        form.setVersion(review.getVersion());
        form.setTaskVersions(review.getTasks().stream().map(StayTimeline.Pending::getTaskVersion).collect(Collectors.toList()));
        assertEquals(1, lifecycle.checkout(stay, form, "合成办理员"));
        assertEquals("CLOSED", lifecycle.timeline(stay).getStayState());
        assertEquals(3, stays.contract(stay).getStatus());
        assertNull(stays.activeByBed(bed));
        assertEquals(3, db.queryForObject("select status from care_task where id=?", Integer.class, review.getTasks().get(0).getId()));
    }

    private void verifyIsolation(long stay, long elder, long oldLink, long newLink, long order)
    {
        var next = today.plusDays(1).atTime(10, 0);
        assertEquals(2, planner.generate(stay, next).getCreated());
        assertEquals(0, db.queryForObject("select count(assignee_id) from care_task where check_in_id=?", Integer.class, stay));
        assertEquals(403, assertThrows(ServiceException.class,
            () -> feedback.feedback(member, oldLink, null, 1, next)).getCode());
        assertTrue(feedback.feedback(member, newLink, null, 1, next).getRecords().isEmpty());
        assertEquals(403, assertThrows(ServiceException.class, () -> orders.quote(member, order(oldLink, elder))).getCode());
        assertEquals(stay, orders.quote(member, order(newLink, elder)).getCheckInId());
        var history = orders.memberOrder(member, order);
        assertNotNull(history.getConfirmedAt());
        assertNull(history.getServiceNote());
        assertEquals("关联已失效", history.getElderName());
    }
}
