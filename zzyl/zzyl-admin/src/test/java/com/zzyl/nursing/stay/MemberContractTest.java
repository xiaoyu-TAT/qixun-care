package com.zzyl.nursing.stay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageInterceptor;
import com.zzyl.nursing.booking.BookingPage;
import com.zzyl.nursing.iot.MemberHealthService;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.member.MemberContractController;
import java.time.LocalDateTime;
import java.util.Properties;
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
        assertEquals(3, result.size());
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
        assertEquals(0, page(2, 1, 10).get("total").asInt());
        assertEquals(1, page(1, 1, 10).get("total").asInt());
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
    }
}
