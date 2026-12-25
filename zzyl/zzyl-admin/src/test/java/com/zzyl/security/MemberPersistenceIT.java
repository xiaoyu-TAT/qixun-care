package com.zzyl.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.domain.FamilyMember;
import com.zzyl.nursing.dto.UserLoginRequestDto;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.service.FamilyMemberService;
import com.zzyl.nursing.service.MemberTokenService;
import com.zzyl.nursing.vo.LoginVo;
import com.zzyl.nursing.wechat.WechatService;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 显式指定此测试才连接本机测试库。所有测试记录均在同一事务内回滚。 */
class MemberPersistenceIT
{
    @Test
    void repeatedLoginKeepsNameAndCountsOnlyThisMembersCancellationsToday() throws Exception
    {
        String port = System.getenv().getOrDefault("ZZYL_DB_PORT", "13307");
        DriverManagerDataSource db = new DriverManagerDataSource(
            "jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", System.getenv("ZZYL_DB_PASSWORD"));
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(db);
        factory.setTransactionFactory(new JdbcTransactionFactory());
        factory.setTypeAliases(FamilyMember.class);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/FamilyMemberMapper.xml"));
        try (SqlSession session = factory.getObject().openSession(false))
        {
            assertFalse(session.getConnection().getAutoCommit(), "测试必须运行在可回滚的事务中");
            try
            {
                verifyLogin(session);
            }
            finally
            {
                session.rollback(true);
            }
        }
    }

    private void verifyLogin(SqlSession session) throws Exception
    {
        FamilyMemberMapper mapper = session.getMapper(FamilyMemberMapper.class);
        WechatService wechat = mock(WechatService.class);
        String openId = "demo-" + UUID.randomUUID();
        when(wechat.getOpenId("first")).thenReturn(openId);
        when(wechat.getOpenId("second")).thenReturn(openId);
        when(wechat.getPhone("phone1", openId)).thenReturn("00000000001");
        when(wechat.getPhone("rejected", openId)).thenThrow(new ServiceException("请重新授权"));
        MemberTokenService tokens = new MemberTokenService(UUID.randomUUID().toString(), 30);
        FamilyMemberService service = new FamilyMemberService(wechat, mapper, tokens);
        UserLoginRequestDto request = new UserLoginRequestDto();
        request.setCode("first");
        LoginVo first = service.login(request);
        Long id = tokens.readUserId(first.getToken());
        assertFalse(service.hasPhone(id));
        assertNull(readPhone(session, id));
        assertFalse(first.getNickName().isBlank());
        service.bindPhone(id, "phone1");
        assertTrue(service.hasPhone(id));
        assertEquals("00000000001", readPhone(session, id));
        assertThrows(ServiceException.class, () -> service.bindPhone(id, "rejected"));
        assertEquals("00000000001", readPhone(session, id));
        request.setCode("second");
        LoginVo second = service.login(request);
        assertEquals(id, tokens.readUserId(second.getToken()));
        assertEquals(first.getNickName(), second.getNickName());
        assertEquals("00000000001", readPhone(session, id));

        String other = "demo-" + UUID.randomUUID();
        mapper.registerIfAbsent(other, "其他会员");
        try (var statement = session.getConnection().prepareStatement(
                "insert into reservation(member_id, cancel_time) values "
                    + "(?, now()), (?, current_date() - interval 1 day), (?, null), (?, now())"))
        {
            statement.setLong(1, id);
            statement.setLong(2, id);
            statement.setLong(3, id);
            statement.setLong(4, mapper.findByOpenId(other).getId());
            statement.executeUpdate();
        }
        assertEquals(1, service.cancelledToday(id));
    }

    private String readPhone(SqlSession session, Long id) throws Exception
    {
        try (var statement = session.getConnection().prepareStatement("select phone from family_member where id = ?"))
        {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery())
            {
                assertTrue(rows.next());
                return rows.getString(1);
            }
        }
    }
}
