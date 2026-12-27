package com.zzyl.nursing.stay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageInterceptor;
import com.zzyl.nursing.booking.BookingPage;
import com.zzyl.nursing.iot.MemberHealthService;
import com.zzyl.nursing.iot.mapper.MemberHealthMapper;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.member.MemberContractController;
import java.time.LocalDateTime;
import java.util.Properties;
import org.apache.ibatis.mapping.ResultSetType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** 用独立内存库验证合同的授权范围、分页及最终序列化结果。 */
public class MemberContractTest extends StayFixture
{
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private MemberContractController controller;

    public static LocalDateTime midnight()
    {
        return LocalDateTime.of(2027, 1, 12, 0, 0);
    }

    @BeforeEach
    void prepare()
    {
        var paging = new PageInterceptor();
        var config = new Properties();
        config.setProperty("helperDialect", "mysql");
        paging.setProperties(config);
        sql.getConfiguration().addInterceptor(paging);
        // 先核对 Connector/J 的流式读取条件。H2 不接受负数，仅在本用例的内存库取消该提示。
        var statement = sql.getConfiguration().getMappedStatement(MemberHealthMapper.class.getName() + ".contracts");
        assertEquals(ResultSetType.FORWARD_ONLY, statement.getResultSetType());
        assertEquals(Integer.MIN_VALUE, statement.getFetchSize());
        sql.getConfiguration().newMetaObject(statement).setValue("fetchSize", null);
        controller = new MemberContractController(new MemberHealthService(health, mock(FamilyMemberMapper.class)));
        db.execute("drop alias now");
        db.execute("create alias now for \"" + MemberContractTest.class.getName() + ".midnight\"");
        db.execute("drop table device");
        db.execute("alter table contract add (contract_number varchar, sign_date timestamp, "
            + "agreement_path varchar default '内部附件', third_party_name varchar default '合成家属')");
        db.update("update check_in set create_time=?, start_date=?, end_date=?",
            midnight(), midnight(), midnight().plusDays(2));
        db.update("update contract set contract_number='SYNTHETIC-0123', status=0, sign_date=?, start_date=?, end_date=?",
            midnight().minusSeconds(1), midnight(), midnight().plusDays(1).minusSeconds(1));
    }

    private JsonNode page(long member, int number, int size)
    {
        BookingPage query = new BookingPage();
        query.setPageNum(number);
        query.setPageSize(size);
        return json.valueToTree(controller.list(member, query, null)).get("data");
    }

    @Test
    void returnsOnlyMaskedCurrentSummaryAtShanghaiDateBoundaryWithoutAWatch()
    {
        JsonNode result = page(1, 1, 10);
        assertEquals(4, result.size());
        assertTrue(result.path("revision").isTextual());
        assertTrue(result.get("revision").asText().matches("[A-Za-z0-9_-]{43}"));
        assertEquals(1, result.get("total").asInt());
        JsonNode row = result.at("/records/0");
        assertEquals(6, row.size());
        assertEquals("****0123", row.get("contractNo").asText());
        assertEquals("合成甲", row.get("elderName").asText());
        assertEquals("2027-01-11", row.get("signDate").asText());
        assertEquals("2027-01-12", row.get("startTime").asText());
        assertEquals("2027-01-12", row.get("endTime").asText());
        assertEquals("生效中", row.get("status").asText());
        db.update("update contract set contract_number='1234', status=1, end_date=?", midnight());
        assertEquals("****", page(1, 1, 10).at("/records/0/contractNo").asText());
    }

    @Test
    void rechecksBindingPhoneStayContractAndBedBeforeEveryQuery()
    {
        db.update("insert into family_member values(2,'合成电话')");
        JsonNode other = page(2, 1, 10);
        JsonNode before = page(1, 1, 10);
        assertEquals(0, other.get("total").asInt());
        assertEquals(1, before.get("total").asInt());
        for (String change : new String[] {
            "delete from family_watch_link", "update family_watch_link set check_in_id = 99",
            "update family_member set phone=null", "update family_member set phone='新电话'",
            "update contract set third_party_phone='其他家属'", "update contract set elder_id=4",
            "update contract set status=2", "update contract set status=3",
            "update contract set start_date='2027-01-12 00:00:01'",
            "update contract set status=1,start_date='2027-01-11',end_date='2027-01-11 23:59:59'",
            "update check_in set create_time='2027-01-12 00:00:01'",
            "update check_in set start_date='2027-01-12 00:00:01'",
            "update check_in set create_time='2027-01-11',start_date='2027-01-11',end_date='2027-01-11 23:59:59'",
            "update check_in set status=1", "update elder set status=0", "update elder set bed_id=7",
            "update bed set bed_status=0"})
        {
            tx.executeWithoutResult(t -> {
                db.update(change);
                JsonNode result = page(1, 1, 10);
                assertEquals(0, result.get("total").asInt(), change);
                assertEquals(0, result.get("pages").asInt(), change);
                assertTrue(result.get("records").isEmpty(), change);
                assertNotEquals(before.path("revision"), result.path("revision"), change);
                assertNotEquals(other.path("revision"), result.path("revision"), change);
                assertEquals(result.path("revision"), page(1, 2, 1).path("revision"), change);
                t.setRollbackOnly();
            });
        }
    }

    @Test
    void renewalMovesLastContractAcrossTheHundredRowBoundaryWithoutChangingTotal()
    {
        String range = " from system_range(1001,1100)";
        db.update("insert into bed(id,bed_status) select x,1" + range);
        db.update("insert into elder(id,bed_id,name,status) select x,x,concat('合成',x),1" + range);
        db.update("insert into check_in(id,elder_id,bed_id,status,start_date,end_date,create_time)"
            + " select x,x,x,0,start_date,end_date,create_time" + range + ", check_in where id=100");
        db.update("insert into contract(id,check_in_id,elder_id,status,contract_number,sign_date,start_date,end_date,"
            + "third_party_phone) select x,x,x,1,concat('SYNTHETIC-',x),sign_date,start_date,end_date,third_party_phone"
            + range + ", contract where id=4");
        db.update("insert into family_watch_link select x,1,x" + range);

        JsonNode first = page(1, 1, 100);
        JsonNode last = page(1, 2, 100);
        assertEquals(101, first.get("total").asInt());
        assertEquals(2, first.get("pages").asInt());
        assertEquals(100, first.get("records").size());
        assertEquals(1, last.get("records").size());
        assertEquals("合成甲", last.at("/records/0/elderName").asText());
        assertEquals(first.path("revision"), last.path("revision"));
        assertEquals(first.path("revision"), page(1, 5, 10).path("revision"));
        assertEquals(first.path("revision"), page(1, 1000000, 100).path("revision"));

        db.update("update contract set sign_date=?, end_date=? where id=4", midnight(), midnight().plusDays(2));
        JsonNode after = page(1, 2, 100);
        assertEquals(first.get("total"), after.get("total"));
        // 旧首批的末条已被挤到第二批，若只比较总数，拼接就会重复这条且漏掉续签合同。
        assertEquals(first.at("/records/99"), after.at("/records/0"));
        assertNotEquals(first.path("revision"), after.path("revision"));
        JsonNode refreshed = page(1, 1, 100);
        assertEquals(after.get("revision"), refreshed.get("revision"));
        assertEquals("合成甲", refreshed.at("/records/0/elderName").asText());
    }

    @Test
    void revisionCoversIdentityAndFullTimesEvenWhenDisplayedFieldsAreIdentical()
    {
        JsonNode before = page(1, 1, 1);
        for (String change : new String[] {
            "update contract set id=5",
            "update contract set sign_date='2027-01-11 23:59:58'",
            "update contract set end_date='2027-01-12 23:59:58'"})
        {
            tx.executeWithoutResult(t -> {
                db.update(change);
                JsonNode after = page(1, 1, 1);
                assertEquals(before.get("records"), after.get("records"), change);
                assertNotEquals(before.path("revision"), after.path("revision"), change);
                t.setRollbackOnly();
            });
        }
    }

    @Test
    void sameSigningTimeUsesStableOrderAndCountsOnlyAuthorizedRows()
    {
        db.update("update bed set bed_status=1 where id=7");
        db.update("insert into elder(id,bed_id,name,status) values(4,7,'合成乙',1)");
        db.update("insert into check_in(id,elder_id,bed_id,status,start_date,end_date,create_time)"
            + " select 101,4,7,0,start_date,end_date,create_time from check_in where id=100");
        db.update("insert into contract(id,check_in_id,elder_id,status,contract_number,sign_date,start_date,end_date,"
            + "third_party_phone) select 5,101,4,1,'SYNTHETIC-0456',sign_date,start_date,end_date,third_party_phone"
            + " from contract where id=4");
        assertEquals(1, page(1, 1, 1).get("total").asInt());
        db.update("insert into family_watch_link values(10,1,101)");
        JsonNode first = page(1, 1, 1);
        assertEquals(2, first.get("total").asInt());
        assertEquals(2, first.get("pages").asInt());
        assertEquals(1, first.get("records").size());
        assertEquals("合成乙", first.at("/records/0/elderName").asText());
        assertEquals("合成甲", page(1, 2, 1).at("/records/0/elderName").asText());
        assertTrue(page(1, 3, 1).get("records").isEmpty());

        db.update("update elder set name='合成乙' where id=3");
        JsonNode renamed = page(1, 1, 1);
        assertEquals(first.get("records"), renamed.get("records"));
        assertNotEquals(first.path("revision"), renamed.path("revision"));
        db.update("update contract set contract_number='OTHER-0456' where id=4");
        JsonNode sameTail = page(1, 1, 2);
        assertNotEquals(renamed.path("revision"), sameTail.path("revision"));
        assertEquals(2, sameTail.get("records").size());
        assertEquals(sameTail.at("/records/0"), sameTail.at("/records/1"));
    }
}
