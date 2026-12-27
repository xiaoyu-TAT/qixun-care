package com.zzyl.web.controller.common;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import javax.imageio.ImageIO;
import javax.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FastByteArrayOutputStream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.google.code.kaptcha.Producer;
import com.zzyl.common.config.RuoYiConfig;
import com.zzyl.common.constant.CacheConstants;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.utils.sign.Base64;
import com.zzyl.common.utils.uuid.IdUtils;
import com.zzyl.system.service.ISysConfigService;

/**
 * 验证码操作处理
 * 
 * @author ruoyi
 */
@RestController
public class CaptchaController
{
    private static final Logger log = LoggerFactory.getLogger(CaptchaController.class);
    private static final String JPEG_FORMAT = "jpg";
    private static final String MATH_CAPTCHA = "math";
    private static final String CHAR_CAPTCHA = "char";
    private static final String CAPTCHA_FAILED = "验证码生成失败，请刷新页面重试。";

    @Resource(name = "captchaProducer")
    private Producer captchaProducer;

    @Resource(name = "captchaProducerMath")
    private Producer captchaProducerMath;

    @Autowired
    private RedisCache redisCache;
    
    @Autowired
    private ISysConfigService configService;
    /**
     * 生成验证码
     */
    @GetMapping("/captchaImage")
    public AjaxResult getCode(HttpServletResponse response) throws IOException
    {
        AjaxResult ajax = AjaxResult.success();
        boolean captchaEnabled = configService.selectCaptchaEnabled();
        ajax.put("captchaEnabled", captchaEnabled);
        if (!captchaEnabled)
        {
            return ajax;
        }

        String capStr = null, code = null;
        BufferedImage image = null;

        // 生成验证码
        String captchaType = RuoYiConfig.getCaptchaType();
        if (MATH_CAPTCHA.equals(captchaType))
        {
            String capText = captchaProducerMath.createText();
            capStr = capText.substring(0, capText.lastIndexOf("@"));
            code = capText.substring(capText.lastIndexOf("@") + 1);
            image = captchaProducerMath.createImage(capStr);
        }
        else if (CHAR_CAPTCHA.equals(captchaType))
        {
            capStr = code = captchaProducer.createText();
            image = captchaProducer.createImage(capStr);
        }

        FastByteArrayOutputStream os = new FastByteArrayOutputStream();
        try
        {
            if (!ImageIO.write(image, JPEG_FORMAT, os))
            {
                log.warn("S 验证码图片编码失败，未找到可用的 JPEG 编码器");
                return AjaxResult.error(CAPTCHA_FAILED);
            }
        }
        catch (IOException e)
        {
            log.warn("S 验证码图片编码失败，异常类型={}", e.getClass().getSimpleName());
            return AjaxResult.error(CAPTCHA_FAILED);
        }

        // 图片编码成功后再缓存，避免生成无法使用的验证码。
        String uuid = IdUtils.simpleUuid();
        ajax.put("uuid", uuid);
        ajax.put("img", Base64.encode(os.toByteArray()));
        redisCache.setCacheObject(CacheConstants.CAPTCHA_CODE_KEY + uuid, code,
                Constants.CAPTCHA_EXPIRATION, TimeUnit.MINUTES);
        return ajax;
    }
}
