package com.zzyl.common.utils.sign;

import java.util.Arrays;

/**
 * Base64工具类
 * 
 * @author ruoyi
 */
public final class Base64
{
    private static final int ASCII_TABLE_SIZE = 128;
    private static final int DECODED_BYTES_PER_GROUP = 3;
    private static final int BITS_PER_GROUP = DECODED_BYTES_PER_GROUP * Byte.SIZE;
    private static final int ENCODED_CHARS_PER_GROUP = 4;
    private static final int SIGN_BIT = -128;
    private static final char PAD = '=';
    private static final int LOW_FOUR_BITS = 0x0f;
    private static final int LOW_TWO_BITS = 0x03;
    private static final char[] ENCODE_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    private static final byte[] DECODE_ALPHABET = new byte[ASCII_TABLE_SIZE];

    static
    {
        // 由同一张编码表反推字符对应的六位数值，未收录的字符保留为 -1。
        Arrays.fill(DECODE_ALPHABET, (byte) -1);
        for (int i = 0; i < ENCODE_ALPHABET.length; i++)
        {
            DECODE_ALPHABET[ENCODE_ALPHABET[i]] = (byte) i;
        }
    }

    private static boolean isWhiteSpace(char octect)
    {
        return (octect == 0x20 || octect == 0xd || octect == 0xa || octect == 0x9);
    }

    private static boolean isPad(char octect)
    {
        return (octect == PAD);
    }

    private static boolean isData(char octect)
    {
        return (octect < ASCII_TABLE_SIZE && DECODE_ALPHABET[octect] != -1);
    }

    /**
     * Encodes hex octects into Base64
     *
     * @param binaryData Array containing binaryData
     * @return Encoded Base64 array
     */
    public static String encode(byte[] binaryData)
    {
        if (binaryData == null)
        {
            return null;
        }

        int lengthDataBits = binaryData.length * Byte.SIZE;
        if (lengthDataBits == 0)
        {
            return "";
        }

        int fewerThan24bits = lengthDataBits % BITS_PER_GROUP;
        int numberTriplets = lengthDataBits / BITS_PER_GROUP;
        int numberQuartet = fewerThan24bits != 0 ? numberTriplets + 1 : numberTriplets;
        char[] encodedData = new char[numberQuartet * ENCODED_CHARS_PER_GROUP];

        byte k = 0, l = 0, b1 = 0, b2 = 0, b3 = 0;

        int encodedIndex = 0;
        int dataIndex = 0;

        for (int i = 0; i < numberTriplets; i++)
        {
            b1 = binaryData[dataIndex++];
            b2 = binaryData[dataIndex++];
            b3 = binaryData[dataIndex++];

            l = (byte) (b2 & LOW_FOUR_BITS);
            k = (byte) (b1 & LOW_TWO_BITS);

            byte val1 = ((b1 & SIGN_BIT) == 0) ? (byte) (b1 >> 2) : (byte) ((b1) >> 2 ^ 0xc0);
            byte val2 = ((b2 & SIGN_BIT) == 0) ? (byte) (b2 >> 4) : (byte) ((b2) >> 4 ^ 0xf0);
            byte val3 = ((b3 & SIGN_BIT) == 0) ? (byte) (b3 >> 6) : (byte) ((b3) >> 6 ^ 0xfc);

            encodedData[encodedIndex++] = ENCODE_ALPHABET[val1];
            encodedData[encodedIndex++] = ENCODE_ALPHABET[val2 | (k << 4)];
            encodedData[encodedIndex++] = ENCODE_ALPHABET[(l << 2) | val3];
            encodedData[encodedIndex++] = ENCODE_ALPHABET[b3 & 0x3f];
        }

        // form integral number of 6-bit groups
        if (fewerThan24bits == Byte.SIZE)
        {
            b1 = binaryData[dataIndex];
            k = (byte) (b1 & LOW_TWO_BITS);
            byte val1 = ((b1 & SIGN_BIT) == 0) ? (byte) (b1 >> 2) : (byte) ((b1) >> 2 ^ 0xc0);
            encodedData[encodedIndex++] = ENCODE_ALPHABET[val1];
            encodedData[encodedIndex++] = ENCODE_ALPHABET[k << 4];
            encodedData[encodedIndex++] = PAD;
            encodedData[encodedIndex++] = PAD;
        }
        else if (fewerThan24bits == Short.SIZE)
        {
            b1 = binaryData[dataIndex];
            b2 = binaryData[dataIndex + 1];
            l = (byte) (b2 & LOW_FOUR_BITS);
            k = (byte) (b1 & LOW_TWO_BITS);

            byte val1 = ((b1 & SIGN_BIT) == 0) ? (byte) (b1 >> 2) : (byte) ((b1) >> 2 ^ 0xc0);
            byte val2 = ((b2 & SIGN_BIT) == 0) ? (byte) (b2 >> 4) : (byte) ((b2) >> 4 ^ 0xf0);

            encodedData[encodedIndex++] = ENCODE_ALPHABET[val1];
            encodedData[encodedIndex++] = ENCODE_ALPHABET[val2 | (k << 4)];
            encodedData[encodedIndex++] = ENCODE_ALPHABET[l << 2];
            encodedData[encodedIndex++] = PAD;
        }
        return new String(encodedData);
    }

    /**
     * Decodes Base64 data into octects
     *
     * @param encoded string containing Base64 data
     * @return Array containind decoded data.
     */
    public static byte[] decode(String encoded)
    {
        if (encoded == null)
        {
            return null;
        }

        char[] base64Data = encoded.toCharArray();
        // remove white spaces
        int len = removeWhiteSpace(base64Data);

        // 去除空白后，每组必须有四个字符。
        if (len % ENCODED_CHARS_PER_GROUP != 0)
        {
            return null;
        }
        if (len == 0)
        {
            return new byte[0];
        }

        byte[] decodedData = new byte[len / ENCODED_CHARS_PER_GROUP * DECODED_BYTES_PER_GROUP];
        int outputOffset = 0;
        int lastGroup = len - ENCODED_CHARS_PER_GROUP;
        for (int i = 0; i < lastGroup; i += ENCODED_CHARS_PER_GROUP)
        {
            char d1 = base64Data[i];
            char d2 = base64Data[i + 1];
            char d3 = base64Data[i + 2];
            char d4 = base64Data[i + 3];
            // 非末组不允许填充字符，遇到无效数据直接返回 null。
            if (!isData(d1) || !isData(d2) || !isData(d3) || !isData(d4))
            {
                return null;
            }
            decodeGroup(decodedData, outputOffset, DECODE_ALPHABET[d1], DECODE_ALPHABET[d2],
                    DECODE_ALPHABET[d3], DECODE_ALPHABET[d4]);
            outputOffset += DECODED_BYTES_PER_GROUP;
        }

        return decodeLastGroup(base64Data, lastGroup, decodedData, outputOffset);
    }

    private static void decodeGroup(byte[] output, int offset, byte b1, byte b2, byte b3, byte b4)
    {
        output[offset] = (byte) (b1 << 2 | b2 >> 4);
        output[offset + 1] = (byte) (((b2 & LOW_FOUR_BITS) << 4) | (b3 >> 2));
        output[offset + 2] = (byte) (b3 << 6 | b4);
    }

    private static byte[] decodeLastGroup(char[] data, int start, byte[] output, int offset)
    {
        char d1 = data[start];
        char d2 = data[start + 1];
        char d3 = data[start + 2];
        char d4 = data[start + 3];
        // 末组前两个字符必须是有效数据。
        if (!isData(d1) || !isData(d2))
        {
            return null;
        }

        byte b1 = DECODE_ALPHABET[d1];
        byte b2 = DECODE_ALPHABET[d2];
        // 无填充字符的完整分组，例如 3cQl。
        if (isData(d3) && isData(d4))
        {
            decodeGroup(output, offset, b1, b2, DECODE_ALPHABET[d3], DECODE_ALPHABET[d4]);
            return output;
        }

        // 检查末尾的填充字符。
        if (!isPad(d4))
        {
            return null;
        }
        if (isPad(d3))
        {
            // 两个填充字符时，第二个数值的低四位必须为零。
            if ((b2 & LOW_FOUR_BITS) != 0)
            {
                return null;
            }
            output[offset] = (byte) (b1 << 2 | b2 >> 4);
            return Arrays.copyOf(output, offset + 1);
        }

        // 一个填充字符时，第三个数值的低两位必须为零。
        byte b3 = DECODE_ALPHABET[d3];
        if ((b3 & LOW_TWO_BITS) != 0)
        {
            return null;
        }
        output[offset] = (byte) (b1 << 2 | b2 >> 4);
        output[offset + 1] = (byte) (((b2 & LOW_FOUR_BITS) << 4) | (b3 >> 2));
        return Arrays.copyOf(output, offset + 2);
    }

    /**
     * remove WhiteSpace from MIME containing encoded Base64 data.
     *
     * @param data the byte array of base64 data (with WS)
     * @return the new length
     */
    private static int removeWhiteSpace(char[] data)
    {
        if (data == null)
        {
            return 0;
        }

        // count characters that's not whitespace
        int newSize = 0;
        int len = data.length;
        for (int i = 0; i < len; i++)
        {
            if (!isWhiteSpace(data[i]))
            {
                data[newSize++] = data[i];
            }
        }
        return newSize;
    }
}
