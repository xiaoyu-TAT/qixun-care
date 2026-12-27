package com.zzyl.common.utils.ip;

import java.net.InetAddress;
import java.net.UnknownHostException;
import javax.servlet.http.HttpServletRequest;
import com.zzyl.common.utils.ServletUtils;
import com.zzyl.common.utils.StringUtils;

/**
 * 获取IP方法
 * 
 * @author zzyl
 */
public class IpUtils
{
    private static final String UNKNOWN_IP = "unknown";
    private static final String PROXY_IP_SEPARATOR = ",";
    private static final String IP_WILDCARD = "*";
    private static final String LOOPBACK_IPV4 = "127.0.0.1";
    private static final String LOOPBACK_IPV6 = "0:0:0:0:0:0:0:1";
    private static final int MAX_PROXY_IP_LENGTH = 255;
    private static final int IPV4_OCTETS = Integer.BYTES;
    private static final int MAX_IPV4_OCTET = 0xFF;
    private static final int PRIVATE_PREFIX_OCTETS = 2;

    /** 10.x.x.x/8 的首字节 */
    private static final byte PRIVATE_10_PREFIX = 10;
    /** 172.16.x.x/12 的首字节及第二字节范围 */
    private static final byte PRIVATE_172_PREFIX = (byte) 172;
    private static final byte PRIVATE_172_SECOND_MIN = 16;
    private static final byte PRIVATE_172_SECOND_MAX = 31;
    /** 192.168.x.x/16 的前两个字节 */
    private static final byte PRIVATE_192_PREFIX = (byte) 192;
    private static final byte PRIVATE_192_SECOND = (byte) 168;

    public final static String REGX_0_255 = "(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]\\d|\\d)";
    /** 匹配点分十进制 IPv4 地址 */
    public final static String REGX_IP = "((" + REGX_0_255 + "\\.){3}" + REGX_0_255 + ")";
    public final static String REGX_IP_WILDCARD = "(((\\*\\.){3}\\*)|(" + REGX_0_255 + "(\\.\\*){3})|(" + REGX_0_255 + "\\." + REGX_0_255 + ")(\\.\\*){2}" + "|((" + REGX_0_255 + "\\.){3}\\*))";
    /** 匹配以连字符分隔起止 IPv4 地址的网段 */
    public final static String REGX_IP_SEG = "(" + REGX_IP + "\\-" + REGX_IP + ")";

    /**
     * 获取客户端IP
     * 
     * @return IP地址
     */
    public static String getIpAddr()
    {
        return getIpAddr(ServletUtils.getRequest());
    }

    /**
     * 获取客户端IP
     * 
     * @param request 请求对象
     * @return IP地址
     */
    public static String getIpAddr(HttpServletRequest request)
    {
        if (request == null)
        {
            return UNKNOWN_IP;
        }
        String ip = request.getHeader("x-forwarded-for");
        if (isMissingProxyHeader(ip))
        {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (isMissingProxyHeader(ip))
        {
            ip = request.getHeader("X-Forwarded-For");
        }
        if (isMissingProxyHeader(ip))
        {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (isMissingProxyHeader(ip))
        {
            ip = request.getHeader("X-Real-IP");
        }

        if (isMissingProxyHeader(ip))
        {
            ip = request.getRemoteAddr();
        }

        return LOOPBACK_IPV6.equals(ip) ? LOOPBACK_IPV4 : getMultistageReverseProxyIp(ip);
    }

    private static boolean isMissingProxyHeader(String ip)
    {
        return ip == null || ip.isEmpty() || UNKNOWN_IP.equalsIgnoreCase(ip);
    }

    /**
     * 检查是否为内部IP地址
     * 
     * @param ip IP地址
     * @return 结果
     */
    public static boolean internalIp(String ip)
    {
        byte[] addr = textToNumericFormatV4(ip);
        return internalIp(addr) || LOOPBACK_IPV4.equals(ip);
    }

    /**
     * 检查是否为内部IP地址
     * 
     * @param addr byte地址
     * @return 结果
     */
    private static boolean internalIp(byte[] addr)
    {
        if (StringUtils.isNull(addr) || addr.length < PRIVATE_PREFIX_OCTETS)
        {
            return true;
        }
        byte secondOctet = addr[1];
        switch (addr[0])
        {
            case PRIVATE_10_PREFIX:
                return true;
            case PRIVATE_172_PREFIX:
                // 原逻辑未命中 16 至 31 时会继续匹配第二段 168，保留该判定。
                boolean inPrivateRange = secondOctet >= PRIVATE_172_SECOND_MIN && secondOctet <= PRIVATE_172_SECOND_MAX;
                return inPrivateRange || secondOctet == PRIVATE_192_SECOND;
            case PRIVATE_192_PREFIX:
                return secondOctet == PRIVATE_192_SECOND;
            default:
                return false;
        }
    }

    /**
     * 将IPv4地址转换成字节
     * 
     * @param text IPv4地址
     * @return byte 字节
     */
    public static byte[] textToNumericFormatV4(String text)
    {
        if (text.length() == 0)
        {
            return null;
        }

        String[] elements = text.split("\\.", -1);
        if (elements.length > IPV4_OCTETS)
        {
            return null;
        }
        byte[] bytes = new byte[IPV4_OCTETS];
        int lastIndex = elements.length - 1;
        try
        {
            for (int i = 0; i < lastIndex; i++)
            {
                int octet = Integer.parseInt(elements[i]);
                if (octet < 0 || octet > MAX_IPV4_OCTET)
                {
                    return null;
                }
                bytes[i] = (byte) octet;
            }

            // 兼容一至四段写法，最后一段按网络字节序填满剩余的字节。
            long tail = Long.parseLong(elements[lastIndex]);
            int tailBits = (IPV4_OCTETS - lastIndex) * Byte.SIZE;
            if (tail < 0 || tail >= (1L << tailBits))
            {
                return null;
            }
            for (int i = IPV4_OCTETS - 1; i >= lastIndex; i--)
            {
                bytes[i] = (byte) tail;
                tail >>>= Byte.SIZE;
            }
        }
        catch (NumberFormatException e)
        {
            return null;
        }
        return bytes;
    }

    /**
     * 获取IP地址
     * 
     * @return 本地IP地址
     */
    public static String getHostIp()
    {
        try
        {
            return InetAddress.getLocalHost().getHostAddress();
        }
        catch (UnknownHostException e)
        {
        }
        return LOOPBACK_IPV4;
    }

    /**
     * 获取主机名
     * 
     * @return 本地主机名
     */
    public static String getHostName()
    {
        try
        {
            return InetAddress.getLocalHost().getHostName();
        }
        catch (UnknownHostException e)
        {
        }
        return "未知";
    }

    /**
     * 从多级反向代理中获得第一个非unknown IP地址
     *
     * @param ip 获得的IP地址
     * @return 第一个非unknown IP地址
     */
    public static String getMultistageReverseProxyIp(String ip)
    {
        // 多级反向代理检测
        if (ip != null && ip.indexOf(PROXY_IP_SEPARATOR) > 0)
        {
            final String[] ips = ip.trim().split(PROXY_IP_SEPARATOR);
            for (String subIp : ips)
            {
                if (!isUnknown(subIp))
                {
                    ip = subIp;
                    break;
                }
            }
        }
        return StringUtils.substring(ip, 0, MAX_PROXY_IP_LENGTH);
    }

    /**
     * 检测给定字符串是否为未知，多用于检测HTTP请求相关
     *
     * @param checkString 被检测的字符串
     * @return 是否未知
     */
    public static boolean isUnknown(String checkString)
    {
        return StringUtils.isBlank(checkString) || UNKNOWN_IP.equalsIgnoreCase(checkString);
    }

    /**
     * 是否为IP
     */
    public static boolean isIp(String ip)
    {
        return StringUtils.isNotBlank(ip) && ip.matches(REGX_IP);
    }

    /**
     * 是否为IP，或 *为间隔的通配符地址
     */
    public static boolean isIpWildCard(String ip)
    {
        return StringUtils.isNotBlank(ip) && ip.matches(REGX_IP_WILDCARD);
    }

    /**
     * 检测参数是否在ip通配符里
     */
    public static boolean ipIsInWildCardNoCheck(String ipWildCard, String ip)
    {
        String[] s1 = ipWildCard.split("\\.");
        String[] s2 = ip.split("\\.");
        boolean isMatchedSeg = true;
        for (int i = 0; i < s1.length && !IP_WILDCARD.equals(s1[i]); i++)
        {
            if (!s1[i].equals(s2[i]))
            {
                isMatchedSeg = false;
                break;
            }
        }
        return isMatchedSeg;
    }

    /**
     * 是否为特定格式如:“10.10.10.1-10.10.10.99”的ip段字符串
     */
    public static boolean isIpSegment(String ipSeg)
    {
        return StringUtils.isNotBlank(ipSeg) && ipSeg.matches(REGX_IP_SEG);
    }

    /**
     * 判断ip是否在指定网段中
     */
    public static boolean ipIsInNetNoCheck(String iparea, String ip)
    {
        int idx = iparea.indexOf('-');
        String[] sips = iparea.substring(0, idx).split("\\.");
        String[] sipe = iparea.substring(idx + 1).split("\\.");
        String[] sipt = ip.split("\\.");
        long ips = 0L, ipe = 0L, ipt = 0L;
        for (int i = 0; i < IPV4_OCTETS; ++i)
        {
            ips = ips << Byte.SIZE | Integer.parseInt(sips[i]);
            ipe = ipe << Byte.SIZE | Integer.parseInt(sipe[i]);
            ipt = ipt << Byte.SIZE | Integer.parseInt(sipt[i]);
        }
        if (ips > ipe)
        {
            long t = ips;
            ips = ipe;
            ipe = t;
        }
        return ips <= ipt && ipt <= ipe;
    }

    /**
     * 校验ip是否符合过滤串规则
     * 
     * @param filter 过滤IP列表,支持后缀'*'通配,支持网段如:`10.10.10.1-10.10.10.99`
     * @param ip 校验IP地址
     * @return boolean 结果
     */
    public static boolean isMatchedIp(String filter, String ip)
    {
        if (StringUtils.isEmpty(filter) || StringUtils.isEmpty(ip))
        {
            return false;
        }
        String[] ips = filter.split(";");
        for (String iStr : ips)
        {
            if (isIp(iStr) && iStr.equals(ip))
            {
                return true;
            }
            else if (isIpWildCard(iStr) && ipIsInWildCardNoCheck(iStr, ip))
            {
                return true;
            }
            else if (isIpSegment(iStr) && ipIsInNetNoCheck(iStr, ip))
            {
                return true;
            }
        }
        return false;
    }
}