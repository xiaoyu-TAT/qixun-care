package com.zzyl.nursing;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.booking.CareOrderService;
import com.zzyl.nursing.booking.OrderForm;
import com.zzyl.nursing.booking.ReservationForm;
import com.zzyl.nursing.booking.ReservationService;
import com.zzyl.nursing.booking.mapper.BookingMemberMapper;
import com.zzyl.nursing.booking.mapper.BookingOrderMapper;
import com.zzyl.nursing.booking.mapper.BookingReservationMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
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

/** 仅在本轮 CI 临时实例上使用真实建表脚本和映射，合成记录随事务回滚。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_CI_RUN", matches = "[0-9a-f]{32}")
class BookingWorkflowMysqlIT
{
    private JdbcTemplate db;

    @Test
    void cancellationReturnsOneSeatAndCompletionBillsTheSnapshot() throws Exception
    {
        String run = System.getenv("ZZYL_CI_RUN");
        String port = System.getenv("ZZYL_DB_PORT");
        String password = System.getenv("ZZYL_DB_PASSWORD");
        assertTrue(port != null && port.matches("[1-9][0-9]{0,4}") && Integer.parseInt(port) <= 65535);
        assertTrue(password != null && !password.isBlank());
        var source = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", password);
        db = new JdbcTemplate(source);
        assertEquals(run, db.queryForObject("select id from ci_instance", String.class));

        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/BookingMemberMapper.xml"),
            new ClassPathResource("mapper/nursing/BookingReservationMapper.xml"),
            new ClassPathResource("mapper/nursing/BookingOrderMapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        var members = session.getMapper(BookingMemberMapper.class);
        var reservations = new ReservationService(members, session.getMapper(BookingReservationMapper.class));
        var orders = new CareOrderService(members, session.getMapper(BookingOrderMapper.class));
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            long member = insert("insert into family_member(open_id,name,phone) values (?,'合成家属','模拟联系')", run);
            var time = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(1).atTime(10, 0);
            long slot = insert("insert into reservation_slot(visit_type,visit_time,capacity,update_by) values(0,?,1,1)", time);
            var tour = new ReservationForm();
            tour.setType(0);
            tour.setTime(time);
            tour.setName("合成访客");
            tour.setVisitor("合成家人");
            tour.setMobile("13" + "0".repeat(9));
            reservations.reserve(member, tour);
            long id = db.queryForObject("select id from reservation where member_id=?", Long.class, member);
            assertEquals(1, db.queryForObject("select booked from reservation_slot where id=?", Integer.class, slot));
            reservations.cancel(member, id);
            assertThrows(ServiceException.class, () -> reservations.cancel(member, id));
            assertEquals(0, db.queryForObject("select booked from reservation_slot where id=?", Integer.class, slot));

            OrderForm.Submit form = serviceOrder(run, member);
            form.setServiceTime(time);
            long order = orders.submit(member, form);
            assertEquals(order, orders.submit(member, form));
            db.update("update nursing_project set price=99 where id=?", form.getProjectId());
            db.update("update care_order set service_time=now()-interval 1 minute where id=?", order);
            assertThrows(ServiceException.class, () -> orders.complete(order, 7L, "未开始"));
            orders.start(order, 7L);
            assertThrows(ServiceException.class, () -> orders.cancelOwn(member, order));
            assertEquals(3, orders.memberOrder(member, order).getStatus());
            assertThrows(ServiceException.class, () -> orders.complete(order, 8L, "代完成"));
            orders.complete(order, 7L, "已完成合成服务");
            assertThrows(ServiceException.class, () -> orders.complete(order, 7L, "重复完成"));
            long bill = db.queryForObject("select id from care_bill where order_id=?", Long.class, order);
            assertEquals(form.getExpectedAmount(), orders.bill(member, bill).getAmount());
            orders.review(member, order, 5, "合成评价");
            assertThrows(ServiceException.class, () -> orders.review(member, order, 3, "重复评价"));
            assertEquals(5, orders.memberOrder(member, order).getRating());
            orders.confirmBill(member, bill);
            assertNotNull(orders.memberOrder(member, order).getConfirmedAt());

            db.update("update nursing_project set price=? where id=?", form.getExpectedAmount(), form.getProjectId());
            form.setRequestId(run + "-abort");
            form.setServiceTime(time.plusMinutes(30));
            long stopped = orders.submit(member, form);
            db.update("update care_order set service_time=now()-interval 1 minute where id=?", stopped);
            orders.start(stopped, 7L);
            orders.abort(stopped, 8L, "合成中止原因");
            assertEquals(4, orders.memberOrder(member, stopped).getStatus());
            assertNull(orders.memberOrder(member, stopped).getBillId());
        });
    }

    private OrderForm.Submit serviceOrder(String run, long member)
    {
        String suffix = run.substring(0, 10);
        long type = insert("insert into room_type(name,bed_count,price) values (?,1,1)", suffix);
        long floor = insert("insert into floor(name) values (?)", suffix);
        long room = insert("insert into room(floor_id,room_type_id,code) values (?,?,?)", floor, type, suffix);
        long bed = insert("insert into bed(room_id,bed_number,bed_status) values (?,?,1)", room, suffix);
        long elder = insert("insert into elder(name,id_card_no,sex,birthday,bed_id) values ('合成长者',?,1,'1950-01-01',?)",
            suffix, bed);
        long stay = insert("insert into check_in(elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,"
            + "bed_id,bed_number) values ('合成长者',?,?,curdate()-interval 2 day,curdate()+interval 2 day,'合成',?,?)",
            elder, suffix, bed, suffix);
        insert("insert into contract(check_in_id,elder_id,elder_name,contract_name,contract_number,agreement_path,"
            + "third_party_name,third_party_phone,sign_date,start_date,end_date,status) values (?,?,'合成长者','合成',?,"
            + "'demo.pdf','合成家属','模拟联系',now(),curdate()-interval 2 day,curdate()+interval 2 day,1)", stay, elder, suffix);
        long link = insert("insert into family_watch_link(member_id,check_in_id,remark) values (?,?,'合成')", member, stay);
        long project = insert("insert into nursing_project(name,unit,price) values (?,'次',12.50)", suffix);
        var form = new OrderForm.Submit();
        form.setElderId(elder);
        form.setLinkId(link);
        form.setProjectId(project);
        form.setRequestId(run);
        form.setExpectedAmount(new BigDecimal("12.50"));
        form.setExpectedName(suffix);
        form.setExpectedUnit("次");
        return form;
    }

    private long insert(String sql, Object... args)
    {
        db.update(sql, args);
        return db.queryForObject("select last_insert_id()", Long.class);
    }
}
