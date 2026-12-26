package com.zzyl.nursing.health;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.oss.AttachmentStorage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HealthReportStoreTest
{
    private final AttachmentStorage storage = mock(AttachmentStorage.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final HealthReportStore reports = new HealthReportStore(storage, redis);
    private static final String CARD = "000000195901010010";

    @Test
    void extractsTextAndCachesOnlyForTheUploader() throws Exception
    {
        MockMultipartFile file = pdf("Demo report");
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(storage.save("health-report", file)).thenReturn("generated.pdf");
        assertEquals("generated.pdf", reports.upload(file, 7L, CARD));
        var stored = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(values).set(eq("zzyl:healthReport:7:generated.pdf"), stored.capture(), eq(Duration.ofMinutes(15)));
        assertFalse(stored.getValue().contains(CARD));
        assertTrue(stored.getValue().endsWith("Demo report"));
    }

    @Test
    void rejectsInvalidAndUnreadableFilesBeforeSaving() throws Exception
    {
        for (MockMultipartFile file : new MockMultipartFile[] {
                new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]),
                new MockMultipartFile("file", "fake.pdf", "application/pdf", new byte[32]),
                new MockMultipartFile("file", "wrong.txt", "text/plain", pdf("Demo").getBytes()),
                pdf(null), pdf("a".repeat(32001)) })
        {
            assertThrows(ServiceException.class, () -> reports.upload(file, 7L, CARD));
        }
        verifyNoInteractions(redis, storage);
    }

    private MockMultipartFile pdf(String text) throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);
            if (text != null)
            {
                try (PDPageContentStream stream = new PDPageContentStream(document, page))
                {
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                    stream.newLineAtOffset(25, 600);
                    stream.showText(text);
                    stream.endText();
                }
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            document.save(bytes);
            return new MockMultipartFile("file", "report.pdf", "application/pdf", bytes.toByteArray());
        }
    }
}
