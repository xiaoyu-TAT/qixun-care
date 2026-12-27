package com.zzyl.common.utils;

import com.zzyl.common.utils.ip.IpUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 覆盖地址简写、代理链和登录过滤规则。
 *
 * @author zzyl
 */
class IpUtilsTest
{
    @ParameterizedTest
    @ValueSource(strings = {"4294967295", "255.16777215", "255.255.65535", "255.255.255.255"})
    void lastPartFillsRemainingOctets(String address)
    {
        assertArrayEquals(new byte[] {-1, -1, -1, -1}, IpUtils.textToNumericFormatV4(address));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1", "4294967296", "1.16777216", "1.2.65536", "256.0.0.0",
            "1.2.3.256", "1..3", "1.2.3.", "1.2.3.4.5", "abc"})
    void rejectsInvalidParts(String address)
    {
        assertNull(IpUtils.textToNumericFormatV4(address));
    }

    @Test
    void preservesByteOrderAndInternalAddressClassification()
    {
        byte[] expected = {1, 2, 3, 4};
        assertArrayEquals(expected, IpUtils.textToNumericFormatV4("16909060"));
        assertArrayEquals(expected, IpUtils.textToNumericFormatV4("1.131844"));
        assertArrayEquals(expected, IpUtils.textToNumericFormatV4("1.2.772"));
        assertTrue(IpUtils.internalIp("127.0.0.1"));
        assertTrue(IpUtils.internalIp("10.1"));
        assertTrue(IpUtils.internalIp("192.168.1.2"));
        assertTrue(IpUtils.internalIp("172.16.0.1"));
        assertTrue(IpUtils.internalIp("172.31.255.255"));
        assertFalse(IpUtils.internalIp("172.15.0.1"));
        assertFalse(IpUtils.internalIp("172.32.0.1"));
        // 旧实现的 172 分支会继续匹配第二段为 168 的地址。
        assertTrue(IpUtils.internalIp("172.168.1.2"));
        assertTrue(IpUtils.internalIp("unknown"));
    }

    @Test
    void supportsExactAddressWildcardAndReversedRange()
    {
        String filter = "192.0.2.1;10.2.*.*;192.0.2.20-192.0.2.10";
        assertTrue(IpUtils.isMatchedIp(filter, "192.0.2.1"));
        assertTrue(IpUtils.isMatchedIp(filter, "10.2.3.4"));
        assertTrue(IpUtils.isMatchedIp(filter, "192.0.2.10"));
        assertTrue(IpUtils.isMatchedIp(filter, "192.0.2.20"));
        assertFalse(IpUtils.isMatchedIp(filter, "192.0.2.21"));
    }

    @Test
    void readsProxyHeadersInOrderAndFallsBackToRemoteAddress()
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        assertEquals("127.0.0.1", IpUtils.getIpAddr(request));
        request.addHeader("X-Real-IP", "192.0.2.5");
        request.addHeader("Proxy-Client-IP", "192.0.2.4");
        request.addHeader("X-Forwarded-For", "UnKnOwN");
        assertEquals("192.0.2.4", IpUtils.getIpAddr(request));
        assertEquals("192.0.2.8", IpUtils.getMultistageReverseProxyIp("unknown,192.0.2.8,192.0.2.9"));
    }
}
