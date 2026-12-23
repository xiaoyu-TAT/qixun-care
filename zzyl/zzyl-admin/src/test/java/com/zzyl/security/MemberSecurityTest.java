package com.zzyl.security;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.servlet.Filter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.framework.security.filter.JwtAuthenticationTokenFilter;
import com.zzyl.nursing.member.FamilyMemberController;
import com.zzyl.nursing.member.MemberRoomTypeController;
import com.zzyl.nursing.domain.FamilyMember;
import com.zzyl.nursing.domain.RoomType;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.service.FacilityService;
import com.zzyl.nursing.service.FamilyMemberService;
import com.zzyl.nursing.service.MemberTokenService;
import com.zzyl.nursing.wechat.WechatService;
import com.zzyl.oss.AttachmentStorage;
import com.zzyl.web.core.config.MemberSecurityConfig;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringJUnitWebConfig(MemberSecurityTest.Config.class)
@TestPropertySource(properties = { "token.secret=only-for-member-unit-tests", "token.expireTime=30" })
class MemberSecurityTest
{
    private static final String LOGIN = "/member/user/login";
    private static final String COUNT = "/member/reservation/cancelled-count";
    private static final String ROOMS = "/member/roomTypes";
    private static final String BODY = "{\"code\":\"wx-code\",\"phoneCode\":\"phone-code\",\"nickName\":\"微信用户\"}";

    @TestConfiguration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({ MemberSecurityConfig.class, MemberTokenService.class, FamilyMemberController.class,
        MemberRoomTypeController.class, FamilyMemberService.class })
    @MockBean(JwtAuthenticationTokenFilter.class)
    static class Config
    {
        @Bean
        CorsFilter cors()
        {
            return new CorsFilter(request -> null);
        }
    }

    @MockBean private WechatService wechat;
    @MockBean private FamilyMemberMapper members;
    @MockBean private FacilityService facilities;
    @MockBean private AttachmentStorage storage;
    private MockMvc mvc;

    @BeforeEach
    void init(@Autowired WebApplicationContext context)
    {
        mvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @Test
    void loginAndCountUseVerifiedIdentityAndClearItAfterTheRequest() throws Exception
    {
        when(wechat.getOpenId("wx-code")).thenReturn("identity");
        when(wechat.getPhone("phone-code", "identity")).thenReturn("00000001234");
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        member.setName("原昵称");
        when(members.findByOpenId("identity")).thenReturn(member);
        when(members.cancelledToday(21L)).thenReturn(2);
        byte[] response = mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data.nickName").value("原昵称"))
            .andExpect(jsonPath("$.data.phone").doesNotExist()).andExpect(jsonPath("$.data.openId").doesNotExist())
            .andReturn().getResponse().getContentAsByteArray();
        verify(members).saveOrUpdate(eq("identity"), eq("00000001234"), endsWith("1234"));
        String token = new ObjectMapper().readTree(response).at("/data/token").asText();
        for (String header : List.of(token, "Bearer " + token))
        {
            mvc.perform(get(COUNT).servletPath(COUNT).header("authorization", header).param("memberId", "31"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(2));
            assertNull(SecurityContextHolder.getContext().getAuthentication());
        }
        verify(members, times(2)).cancelledToday(21L);
        mvc.perform(get(COUNT).servletPath(COUNT)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void malformedExpiredAndOtherAudienceTokensCannotReadReservations() throws Exception
    {
        String secret = "only-for-member-unit-tests";
        FamilyMember member = new FamilyMember();
        member.setId(20L);
        String expired = new MemberTokenService(secret, -1).issue(member);
        String other = Jwts.builder().setAudience("admin").claim("userId", 20)
            .setExpiration(new java.util.Date(System.currentTimeMillis() + 60000))
            .signWith(SignatureAlgorithm.HS512, secret.getBytes(StandardCharsets.UTF_8)).compact();
        for (String token : List.of("invalid", expired, other))
        {
            mvc.perform(get(COUNT).servletPath(COUNT).header("Authorization", token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(401));
        }
        verifyNoInteractions(members);
    }

    @Test
    void missingOrRejectedPhoneCodeDoesNotWriteMember() throws Exception
    {
        mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(wechat);
        when(wechat.getOpenId("wx-code")).thenReturn("identity");
        when(wechat.getPhone("phone-code", "identity")).thenThrow(new ServiceException("请重新授权"));
        mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.data").doesNotExist());
        verifyNoInteractions(members);
    }

    @Test
    void onlyEnabledRoomImagesCanBeReadWithoutLogin() throws Exception
    {
        RoomType room = new RoomType();
        room.setId(1L);
        room.setStatus(1);
        room.setName("示例房");
        String file = "2026/01/00000000000000000000000000000000.png";
        room.setPhoto("/common/attachments/local/room-type/" + file);
        when(facilities.types(argThat(q -> q.getStatus() == 1))).thenReturn(List.of(room));
        when(facilities.type(1L)).thenReturn(room);
        String photo = ROOMS + "/1/photo";
        mvc.perform(get(ROOMS).servletPath(ROOMS).param("status", "1"))
            .andExpect(jsonPath("$.data[0].photo").value("http://localhost" + photo))
            .andExpect(jsonPath("$.data[0].createBy").doesNotExist());
        mvc.perform(get(ROOMS).servletPath(ROOMS).param("status", "0")).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(photo).servletPath(photo)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        room.setStatus(0);
        mvc.perform(get(photo).servletPath(photo)).andExpect(status().isNotFound());
        room.setStatus(1);
        room.setPhoto("/common/attachments/local/identity/" + file);
        mvc.perform(get(photo).servletPath(photo)).andExpect(status().isNotFound());
        verify(storage).read(eq("local"), eq("room-type/" + file), any());
        verifyNoMoreInteractions(storage);
    }
}
