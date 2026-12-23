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
    private static final String PHONE = "/member/user/phone";
    private static final String COUNT = "/member/reservation/cancelled-count";
    private static final String ROOMS = "/member/roomTypes";
    private static final String BODY = "{\"code\":\"wx-code\"}";
    private static final String PHONE_BODY = "{\"phoneCode\":\"phone-code\",\"memberId\":31,"
        + "\"openId\":\"other\",\"phone\":\"00000000002\"}";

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
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        member.setName("原昵称");
        when(members.findByOpenId("identity")).thenReturn(member);
        when(members.cancelledToday(21L)).thenReturn(2);
        byte[] response = mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data.nickName").value("原昵称"))
            .andExpect(jsonPath("$.data.phone").doesNotExist()).andExpect(jsonPath("$.data.openId").doesNotExist())
            .andReturn().getResponse().getContentAsByteArray();
        verify(wechat).getOpenId("wx-code");
        verifyNoMoreInteractions(wechat);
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
    void missingOrRejectedLoginCodeDoesNotWriteMember() throws Exception
    {
        mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value("请重新进行微信登录。"));
        verifyNoInteractions(wechat);
        when(wechat.getOpenId("wx-code")).thenThrow(new ServiceException("请重新登录"));
        mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.data").doesNotExist());
        verifyNoInteractions(members);
    }

    @Test
    void legacyFieldsNeverTriggerPhoneBindingOrChangeTheNickname() throws Exception
    {
        when(wechat.getOpenId("wx-code")).thenReturn("identity");
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        member.setName("原昵称");
        when(members.findByOpenId("identity")).thenReturn(member);
        String legacy = "{\"code\":\"wx-code\",\"phoneCode\":\"unused\",\"nickName\":\"微信用户\"}";
        mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content(legacy))
            .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data.nickName").value("原昵称"));
        verify(wechat).getOpenId("wx-code");
        verifyNoMoreInteractions(wechat);
    }

    @Test
    void phoneEndpointsRequireLoginAndRejectMissingPhoneCode(@Autowired MemberTokenService tokens) throws Exception
    {
        mvc.perform(get(PHONE).servletPath(PHONE)).andExpect(status().isUnauthorized());
        mvc.perform(post(PHONE).servletPath(PHONE)).andExpect(status().isUnauthorized());
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        mvc.perform(post(PHONE).servletPath(PHONE).header("Authorization", tokens.issue(member))
                .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"00000000001\"}"))
            .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value("请重新授权手机号。"));
        verifyNoInteractions(wechat, members);
    }

    @Test
    void onlyBindTheVerifiedNumberToTheAuthenticatedMember(@Autowired MemberTokenService tokens) throws Exception
    {
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        String token = tokens.issue(member);
        when(members.findOpenId(21L)).thenReturn("identity");
        when(wechat.getPhone("phone-code", "identity")).thenReturn("00000000001");
        when(members.updatePhone(21L, "00000000001")).thenReturn(1);
        mvc.perform(get(PHONE).servletPath(PHONE).header("Authorization", token).param("memberId", "31"))
            .andExpect(jsonPath("$.data").value(false));
        verify(members).hasPhone(21L);
        mvc.perform(post(PHONE).servletPath(PHONE).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(PHONE_BODY))
            .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data").value(true));
        verify(members).updatePhone(21L, "00000000001");
        verify(wechat).getPhone("phone-code", "identity");
    }

    @Test
    void invalidAuthorizationsNeverWritePhone(@Autowired MemberTokenService tokens) throws Exception
    {
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        String token = tokens.issue(member);
        mvc.perform(post(PHONE).servletPath(PHONE).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(PHONE_BODY))
            .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(wechat);
        when(members.findOpenId(21L)).thenReturn("identity");
        when(wechat.getPhone("phone-code", "identity")).thenThrow(new ServiceException("请重新授权"));
        mvc.perform(post(PHONE).servletPath(PHONE).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(PHONE_BODY))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.data").doesNotExist());
        verify(members, never()).updatePhone(any(), any());
    }

    @Test
    void hideUnexpectedFailuresFromTheMember(@Autowired MemberTokenService tokens) throws Exception
    {
        String message = "服务暂时不可用，请稍后重试。若问题持续，请联系管理员。";
        when(wechat.getOpenId("wx-code")).thenThrow(new IllegalStateException("内部错误详情"));
        mvc.perform(post(LOGIN).servletPath(LOGIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.msg").value(message));
        FamilyMember member = new FamilyMember();
        member.setId(21L);
        when(members.findOpenId(21L)).thenThrow(new IllegalStateException("内部错误详情"));
        mvc.perform(post(PHONE).servletPath(PHONE).header("Authorization", tokens.issue(member))
                .contentType(MediaType.APPLICATION_JSON).content(PHONE_BODY))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.msg").value(message));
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
