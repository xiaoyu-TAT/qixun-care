package com.zzyl.web.controller.common;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import com.google.code.kaptcha.Producer;
import com.zzyl.common.config.RuoYiConfig;
import com.zzyl.common.constant.CacheConstants;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.system.service.ISysConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CaptchaControllerTest
{
    private final String originalType = RuoYiConfig.getCaptchaType();
    @InjectMocks private CaptchaController controller;
    @Mock private ISysConfigService configService;
    @Mock private RedisCache redisCache;
    @Mock private Producer captchaProducer;
    @Mock private Producer captchaProducerMath;

    @AfterEach
    void restoreCaptchaType()
    {
        new RuoYiConfig().setCaptchaType(originalType);
    }

    @Test
    void disabledCaptchaSkipsGenerationAndCaching() throws IOException
    {
        assertEquals(AjaxResult.success().put("captchaEnabled", false), controller.getCode(null));
        verifyNoInteractions(captchaProducer, captchaProducerMath, redisCache);
    }

    @Test
    void jpegWriteFailureDoesNotExposeExceptionOrCacheCode() throws IOException
    {
        // 图片宽度超过 JPEG 的 16 位上限，JDK 编码器会抛出 IIOException。
        assertEncodingFailure(new BufferedImage(65536, 1, BufferedImage.TYPE_INT_RGB));
    }

    @Test
    void unavailableJpegWriterDoesNotReturnEmptyImageOrCacheCode() throws IOException
    {
        // JDK 的 JPEG 编码器不支持透明通道，ImageIO.write 返回 false。
        assertEncodingFailure(new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB));
    }

    private void assertEncodingFailure(BufferedImage image) throws IOException
    {
        new RuoYiConfig().setCaptchaType("char");
        when(configService.selectCaptchaEnabled()).thenReturn(true);
        when(captchaProducer.createText()).thenReturn("ABCD");
        when(captchaProducer.createImage("ABCD")).thenReturn(image);

        AjaxResult result = controller.getCode(null);
        assertAll(
                () -> assertEquals(AjaxResult.error("验证码生成失败，请刷新页面重试。"), result),
                () -> verifyNoInteractions(redisCache));
    }

    @Test
    void mathCaptchaReturnsImageAndCachesOnlyItsAnswer() throws IOException
    {
        new RuoYiConfig().setCaptchaType("math");
        when(configService.selectCaptchaEnabled()).thenReturn(true);
        when(captchaProducerMath.createText()).thenReturn("2+3=?@5");
        when(captchaProducerMath.createImage("2+3=?")).thenReturn(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB));

        AjaxResult result = controller.getCode(null);
        assertEquals(HttpStatus.SUCCESS, result.get(AjaxResult.CODE_TAG));
        assertEquals(Boolean.TRUE, result.get("captchaEnabled"));
        assertNotNull(result.get("uuid"));
        byte[] image = Base64.getDecoder().decode((String) result.get("img"));
        assertNotNull(ImageIO.read(new ByteArrayInputStream(image)));
        verify(redisCache).setCacheObject(CacheConstants.CAPTCHA_CODE_KEY + result.get("uuid"),
                "5", Constants.CAPTCHA_EXPIRATION, TimeUnit.MINUTES);
    }
}
