package com.zzyl.nursing.health;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.oss.AttachmentStorage;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * 只允许同一操作员使用本次上传的体检报告，证件号不出现在 Redis 键中。
 *
 * @author zzyl
 */
@Component
public class HealthReportStore
{
    private static final Duration TTL = Duration.ofMinutes(15);
    private static final int MAX_CHARS = 32000;
    private static final String PDF_EXTENSION = ".pdf";
    private static final String PDF_HEADER = "%PDF-";
    private static final int MAX_PDF_BYTES = 10 * 1024 * 1024;
    private static final int MAX_PDF_PAGES = 50;
    private static final String REPORT_TEXT_TOO_LONG = "报告文字过长，请精简后上传";
    private static final String REPORT_TEXT_MISSING = "未读取到文字，请将扫描件转为可复制文字的 PDF";

    /** 读取和占用必须原子完成，避免重复调用模型。保留原有效期，失败重试不续期。 */
    private static final RedisScript<String> CLAIM = RedisScript.of(
        "local data = redis.call('GET',KEYS[1]); if not data then return nil end; "
        + "local prefix = ARGV[1]; if string.sub(data,1,3) ~= 'v2:' then prefix = ARGV[2] end; "
        + "if string.sub(data,1,#prefix) ~= prefix then return nil end; "
        + "redis.call('SET',KEYS[1],'processing','KEEPTTL'); return string.sub(data,#prefix+1)", String.class);
    private static final RedisScript<Long> RESTORE = RedisScript.of(
        "if redis.call('GET',KEYS[1]) == 'processing' then "
        + "redis.call('SET',KEYS[1],ARGV[1],'KEEPTTL'); return 1 end; return 0", Long.class);

    private final AttachmentStorage storage;
    private final StringRedisTemplate redis;

    public HealthReportStore(AttachmentStorage storage, StringRedisTemplate redis)
    {
        this.storage = storage;
        this.redis = redis;
    }

    public String upload(MultipartFile file, Long userId, String idCard)
    {
        String text = extract(file);
        String url;
        try
        {
            url = storage.save("health-report", file);
        }
        catch (Exception e)
        {
            throw new ServiceException("体检报告保存失败，请检查附件存储配置");
        }
        redis.opsForValue().set(key(userId, url), cached(url, idCard, text), TTL);
        return url;
    }

    public String claim(Long userId, String url, String idCard)
    {
        String text = redis.execute(CLAIM, List.of(key(userId, url)), binding(url, idCard), idCard);
        if (text == null)
        {
            throw new ServiceException("报告已过期、正在评估或与当前身份不符，请核对后重新上传");
        }
        return text;
    }

    public void finish(Long userId, String url, String idCard, String text, boolean saved)
    {
        String key = key(userId, url);
        try
        {
            if (saved)
            {
                redis.delete(key);
            }
            else
            {
                redis.execute(RESTORE, List.of(key), cached(url, idCard, text));
            }
        }
        catch (DataAccessException ignored)
        {
            // 占用标记不含原文且保留过期时间，清理失败不改变数据库写入结果。
        }
    }

    private String cached(String url, String idCard, String text)
    {
        return binding(url, idCard) + ReportPrivacy.beforeCache(text, idCard);
    }

    private String binding(String url, String idCard)
    {
        // 绑定每次上传的随机路径，临时缓存不再把完整证件号拼在报告前。
        try
        {
            byte[] content = (url + "\n" + idCard).getBytes(StandardCharsets.UTF_8);
            return "v2:" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(content));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("无法核对报告与上传记录。");
        }
    }

    private String key(Long userId, String url)
    {
        return "zzyl:healthReport:" + userId + ":" + url;
    }

    static String extract(MultipartFile file)
    {
        String name = file == null ? null : file.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(PDF_EXTENSION)
                || file.isEmpty() || file.getSize() > MAX_PDF_BYTES)
        {
            throw new ServiceException("请上传不超过10MB的 PDF 体检报告");
        }
        try
        {
            byte[] data = file.getBytes();
            if (data.length < PDF_HEADER.length()
                    || !PDF_HEADER.equals(new String(data, 0, PDF_HEADER.length(), StandardCharsets.US_ASCII)))
            {
                throw new ServiceException("文件内容不是有效的 PDF");
            }
            try (PDDocument pdf = Loader.loadPDF(data))
            {
                if (pdf.isEncrypted() || pdf.getNumberOfPages() > MAX_PDF_PAGES)
                {
                    throw new ServiceException("请上传未加密且不超过50页的 PDF");
                }
                StringBuilder content = new StringBuilder();
                new PDFTextStripper().writeText(pdf, new Writer()
                {
                    @Override
                    public void write(char[] buffer, int offset, int count)
                    {
                        if (content.length() + count > MAX_CHARS)
                        {
                            throw new ServiceException(REPORT_TEXT_TOO_LONG);
                        }
                        content.append(buffer, offset, count);
                    }

                    @Override public void flush() {}
                    @Override public void close() {}
                });
                String text = content.toString().strip();
                if (text.isEmpty())
                {
                    throw new ServiceException(REPORT_TEXT_MISSING);
                }
                return text;
            }
        }
        catch (ServiceException e)
        {
            throw e;
        }
        catch (IOException | RuntimeException e)
        {
            throw new ServiceException("无法读取体检报告，请上传完整、未加密的 PDF");
        }
    }
}
