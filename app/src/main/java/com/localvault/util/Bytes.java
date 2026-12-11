package com.localvault.util;

import java.nio.charset.Charset;

/**
 * 字节工具：Base64、Hex、清零、常量时间比较。
 *
 * <p>不使用 {@code java.util.Base64}（Android API 26+），也不使用
 * {@code android.util.Base64}（无法在 JVM 单元测试中运行），
 * 因此提供与安全无关的标准 Base64 编解码实现。</p>
 */
public final class Bytes {

    public static final Charset UTF8 = Charset.forName("UTF-8");

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    private static final int[] B64_INDEX = new int[128];

    static {
        for (int i = 0; i < B64_INDEX.length; i++) {
            B64_INDEX[i] = -1;
        }
        for (int i = 0; i < B64.length; i++) {
            B64_INDEX[B64[i]] = i;
        }
        B64_INDEX['-'] = 62;
        B64_INDEX['_'] = 63;
    }

    private Bytes() {
    }

    public static byte[] utf8(String s) {
        return s.getBytes(UTF8);
    }

    public static String base64(byte[] data) {
        if (data == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(((data.length + 2) / 3) * 4);
        int i = 0;
        while (i + 2 < data.length) {
            int n = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8) | (data[i + 2] & 0xFF);
            sb.append(B64[(n >>> 18) & 0x3F]).append(B64[(n >>> 12) & 0x3F])
                    .append(B64[(n >>> 6) & 0x3F]).append(B64[n & 0x3F]);
            i += 3;
        }
        int rest = data.length - i;
        if (rest == 1) {
            int n = (data[i] & 0xFF) << 16;
            sb.append(B64[(n >>> 18) & 0x3F]).append(B64[(n >>> 12) & 0x3F]).append("==");
        } else if (rest == 2) {
            int n = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8);
            sb.append(B64[(n >>> 18) & 0x3F]).append(B64[(n >>> 12) & 0x3F])
                    .append(B64[(n >>> 6) & 0x3F]).append('=');
        }
        return sb.toString();
    }

    /**
     * 解码标准 Base64（容忍换行、空格、URL 安全字符与缺失的 '='）。
     *
     * @throws IllegalArgumentException 输入不是合法 Base64
     */
    public static byte[] base64Decode(String s) {
        if (s == null) {
            return null;
        }
        int len = s.length();
        byte[] tmp = new byte[len];
        int count = 0;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c == '=' || c == '\n' || c == '\r' || c == ' ' || c == '\t') {
                continue;
            }
            int v = c < 128 ? B64_INDEX[c] : -1;
            if (v < 0) {
                throw new IllegalArgumentException("Invalid base64 character");
            }
            tmp[count++] = (byte) v;
        }
        if (count % 4 == 1) {
            throw new IllegalArgumentException("Invalid base64 length");
        }
        int outLen = count / 4 * 3;
        int rem = count % 4;
        if (rem == 2) {
            outLen += 1;
        } else if (rem == 3) {
            outLen += 2;
        }
        byte[] out = new byte[outLen];
        int o = 0;
        int i = 0;
        while (i + 4 <= count) {
            int n = (tmp[i] << 18) | (tmp[i + 1] << 12) | (tmp[i + 2] << 6) | tmp[i + 3];
            out[o++] = (byte) (n >>> 16);
            out[o++] = (byte) (n >>> 8);
            out[o++] = (byte) n;
            i += 4;
        }
        if (rem == 2) {
            int n = (tmp[i] << 18) | (tmp[i + 1] << 12);
            out[o] = (byte) (n >>> 16);
        } else if (rem == 3) {
            int n = (tmp[i] << 18) | (tmp[i + 1] << 12) | (tmp[i + 2] << 6);
            out[o++] = (byte) (n >>> 16);
            out[o] = (byte) (n >>> 8);
        }
        zero(tmp);
        return out;
    }

    public static String hex(byte[] data) {
        if (data == null) {
            return null;
        }
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            out[i * 2] = digits[(data[i] >>> 4) & 0x0F];
            out[i * 2 + 1] = digits[data[i] & 0x0F];
        }
        return new String(out);
    }

    /** 主动清零敏感字节数组。 */
    public static void zero(byte[] data) {
        if (data != null) {
            for (int i = 0; i < data.length; i++) {
                data[i] = 0;
            }
        }
    }

    public static void zero(char[] data) {
        if (data != null) {
            for (int i = 0; i < data.length; i++) {
                data[i] = 0;
            }
        }
    }

    /** 常量时间比较，避免通过比较耗时泄漏信息。 */
    public static boolean constantTimeEquals(byte[] a, byte[] b) {
        if (a == null || b == null) {
            return a == b;
        }
        if (a.length != b.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length; i++) {
            diff |= a[i] ^ b[i];
        }
        return diff == 0;
    }
}
