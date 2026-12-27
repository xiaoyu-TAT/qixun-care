package com.zzyl.common.utils;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import com.zzyl.common.core.page.PageDomain;
import com.zzyl.common.utils.html.EscapeUtil;
import com.zzyl.common.utils.sign.Base64;
import com.zzyl.common.utils.uuid.IdUtils;
import com.zzyl.common.utils.uuid.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 公共工具在请求处理、图片编码和标识生成中的兼容性。
 *
 * @author zzyl
 */
class CommonUtilsTest
{
    @Test
    void matchesBase64ForAllByteValuesAndPaddingLengths()
    {
        byte[] data = new byte[256];
        for (int i = 0; i < data.length; i++)
        {
            data[i] = (byte) i;
        }
        for (int size : new int[] {0, 1, 2, 3, 254, 255, 256})
        {
            byte[] bytes = Arrays.copyOf(data, size);
            String encoded = java.util.Base64.getEncoder().encodeToString(bytes);
            assertEquals(encoded, Base64.encode(bytes));
            assertArrayEquals(bytes, Base64.decode(encoded));
        }
        assertArrayEquals(new byte[] {65}, Base64.decode(" Q\r\nQ\t== "));
    }

    @Test
    void rejectsIncompleteBase64GroupsAndNonZeroPaddingBits()
    {
        assertNull(Base64.encode(null));
        assertNull(Base64.decode(null));
        for (String invalid : new String[] {"QQ", "Q=Q=", "QR==", "QUJ=", "QQ==QUJD", "QUJD!AAA"})
        {
            assertNull(Base64.decode(invalid), invalid);
        }
    }

    @Test
    void keepsAllowedMarkupWithEscapedQuotesAndOriginalAttributeOrder()
    {
        assertEquals("<a href=\\\"/docs\\\" target=\\\"_self\\\">资料</a>",
                EscapeUtil.clean("<A target=_self href='/docs' title='说明'>资料</A>"));
        assertEquals("<img alt=\\\"图片\\\" width=\\\"30\\\" />", EscapeUtil.clean("<img width=30 alt='图片'>"));
        assertEquals("<strong>提醒</strong>", EscapeUtil.clean("<!--说明--><i></i><strong>提醒"));
        assertEquals("<a href=\\\"#docs\\\">资料</a>", EscapeUtil.clean("<a href='ftp://docs'>资料</a>"));
    }

    @Test
    void preservesUuidVersionVariantAndTextForms()
    {
        byte[] name = "合成标识".getBytes(StandardCharsets.UTF_8);
        UUID named = UUID.nameUuidFromBytes(name);
        assertEquals(java.util.UUID.nameUUIDFromBytes(name).toString(), named.toString());
        assertEquals(named, UUID.fromString(named.toString()));
        assertEquals(0, named.compareTo(UUID.fromString(named.toString())));
        assertTrue(new UUID(-1, 1).compareTo(new UUID(0, 0)) < 0);
        assertTrue(new UUID(0, 1).compareTo(new UUID(0, -1)) > 0);
        for (String value : new String[] {IdUtils.randomUuid(), IdUtils.fastUuid()})
        {
            UUID id = UUID.fromString(value);
            assertEquals(4, id.version());
            assertEquals(2, id.variant());
            assertEquals(value, id.toString());
        }
        assertTrue(IdUtils.simpleUuid().matches("[0-9a-f]{32}"));
        assertTrue(IdUtils.fastSimpleUuid().matches("[0-9a-f]{32}"));
        assertThrows(IllegalArgumentException.class, () -> UUID.fromString("123-456"));
    }

    @Test
    void mapsTableSortDirectionsAndCamelCaseColumns()
    {
        PageDomain page = new PageDomain();
        page.setOrderByColumn("httpServerURL");
        page.setIsAsc("ascending");
        assertEquals("http_server_url asc", page.getOrderBy());
        page.setIsAsc("descending");
        assertEquals("http_server_url desc", page.getOrderBy());
        assertEquals("HttpServerUrl", StringUtils.convertToCamelCase("HTTP_SERVER_URL"));
    }
}
