package com.zzyl.web;

import com.zzyl.common.exception.user.CaptchaException;
import com.zzyl.common.exception.user.CaptchaExpireException;
import com.zzyl.common.exception.user.UserPasswordNotMatchException;
import com.zzyl.framework.web.exception.GlobalExceptionHandler;
import com.zzyl.framework.web.service.SysLoginService;
import com.zzyl.web.controller.system.SysLoginController;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class ErrorResponseTest
{
    @RestController
    static class OversizedUpload
    {
        @PostMapping("/upload")
        public void upload()
        {
            throw new MaxUploadSizeExceededException(10, new IllegalStateException("合成容器异常"));
        }
    }

    @Test
    void multipartFailureDoesNotExposeContainerMessage() throws Exception
    {
        var mvc = MockMvcBuilders.standaloneSetup(new OversizedUpload())
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/upload").accept(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("上传内容过大，请压缩文件或分批上传。"));
    }

    @Test
    void loginDistinguishesKnownInputErrorsFromUnexpectedFailures() throws Exception
    {
        var controller = new SysLoginController();
        var service = mock(SysLoginService.class);
        ReflectionTestUtils.setField(controller, "loginService", service);
        when(service.login(null, null, null, null)).thenThrow(new CaptchaException(), new CaptchaExpireException(),
            new UserPasswordNotMatchException(), new IllegalStateException("合成异常原文"));
        var mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();

        for (String msg : new String[] {"验证码错误，请重新输入。", "验证码已失效，请刷新验证码后重试。",
                "账号或密码错误，请核对后重试。", "服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"})
        {
            mvc.perform(post("/login").accept(MediaType.APPLICATION_JSON).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value(msg))
                .andExpect(jsonPath("$.token").doesNotExist());
        }
    }
}
