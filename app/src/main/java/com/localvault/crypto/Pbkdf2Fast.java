package com.localvault.crypto;

/**
 * 纯 Java 的高性能 PBKDF2-HMAC-SHA256。
 *
 * <p>平台上的 {@code SecretKeyFactory("PBKDF2WithHmacSHA256")} 由 BouncyCastle 提供，
 * 每次迭代都会重新构造 HMAC 对象，600000 次迭代在中端机上需要约 5 秒。
 * 这里手工实现 SHA-256 压缩函数，并预计算 HMAC 的 ipad/opad 中间状态，
 * 每次迭代只需两次压缩，耗时降到 1 秒量级，且迭代次数与盐值保持完全不变，
 * 与既有加密结果兼容。
 *
 * <p>仅用于内部调用，参数超出单块范围时返回 null，由调用方回退到平台实现。
 */
final class Pbkdf2Fast {

    private static final int[] INIT = {
            0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
            0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
    };

    private static final int[] K = {
            0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
            0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
            0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
            0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
    };

    private final int[] w = new int[64];
    private final byte[] block = new byte[64];
    private final byte[] inner = new byte[32];
    private final int[] stateBuf = new int[8];

    private Pbkdf2Fast() {
    }

    /**
     * 计算 PBKDF2-HMAC-SHA256。
     *
     * @return 派生结果；参数超出本实现覆盖范围（密钥长度 &gt; 32 字节或盐 &gt; 48 字节）时返回 null
     */
    static byte[] derive(char[] password, byte[] salt, int iterations, int keyLength) {
        if (password == null || salt == null || iterations < 1 || keyLength < 1
                || keyLength > 32 || salt.length > 48) {
            return null;
        }
        byte[] passwordBytes;
        try {
            java.nio.charset.CharsetEncoder encoder = java.nio.charset.Charset.forName("UTF-8").newEncoder();
            java.nio.ByteBuffer buffer = encoder.encode(java.nio.CharBuffer.wrap(password));
            passwordBytes = new byte[buffer.remaining()];
            buffer.get(passwordBytes);
        } catch (java.nio.charset.CharacterCodingException e) {
            return null;
        }

        Pbkdf2Fast impl = new Pbkdf2Fast();
        try {
            return impl.pbkdf2(passwordBytes, salt, iterations, keyLength);
        } finally {
            java.util.Arrays.fill(passwordBytes, (byte) 0);
        }
    }

    private byte[] pbkdf2(byte[] password, byte[] salt, int iterations, int keyLength) {
        byte[] key = password.length > 64 ? sha256(password) : password;
        byte[] ipad = new byte[64];
        byte[] opad = new byte[64];
        for (int i = 0; i < 64; i++) {
            byte b = i < key.length ? key[i] : 0;
            ipad[i] = (byte) (b ^ 0x36);
            opad[i] = (byte) (b ^ 0x5c);
        }
        int[] ipadState = INIT.clone();
        compress(ipadState, ipad, 0);
        int[] opadState = INIT.clone();
        compress(opadState, opad, 0);

        byte[] firstInput = new byte[salt.length + 4];
        System.arraycopy(salt, 0, firstInput, 0, salt.length);
        firstInput[salt.length + 3] = 1;

        byte[] u = new byte[32];
        byte[] t = new byte[32];
        if (!hmac(ipadState, opadState, firstInput, firstInput.length, u)) {
            return null;
        }
        System.arraycopy(u, 0, t, 0, 32);
        for (int i = 1; i < iterations; i++) {
            if (!hmac(ipadState, opadState, u, 32, u)) {
                return null;
            }
            for (int k = 0; k < 32; k++) {
                t[k] ^= u[k];
            }
        }
        byte[] result = new byte[keyLength];
        System.arraycopy(t, 0, result, 0, keyLength);
        java.util.Arrays.fill(u, (byte) 0);
        java.util.Arrays.fill(t, (byte) 0);
        if (key != password) {
            java.util.Arrays.fill(key, (byte) 0);
        }
        return result;
    }

    /** 以预计算的 ipad/opad 状态计算一次 HMAC，输入长度需 ≤ 55 字节。复用缓冲区避免高频分配。 */
    private boolean hmac(int[] ipadState, int[] opadState, byte[] data, int dataLen, byte[] out) {
        if (dataLen > 55) {
            return false;
        }
        System.arraycopy(ipadState, 0, stateBuf, 0, 8);
        java.util.Arrays.fill(block, (byte) 0);
        System.arraycopy(data, 0, block, 0, dataLen);
        block[dataLen] = (byte) 0x80;
        writeLength(block, (64L + dataLen) * 8);
        compress(stateBuf, block, 0);
        writeState(stateBuf, inner);

        System.arraycopy(opadState, 0, stateBuf, 0, 8);
        java.util.Arrays.fill(block, (byte) 0);
        System.arraycopy(inner, 0, block, 0, 32);
        block[32] = (byte) 0x80;
        writeLength(block, (64L + 32) * 8);
        compress(stateBuf, block, 0);
        writeState(stateBuf, out);
        return true;
    }

    private static void writeLength(byte[] block, long bits) {
        for (int i = 0; i < 8; i++) {
            block[63 - i] = (byte) (bits >>> (8 * i));
        }
    }

    private static void writeState(int[] state, byte[] out) {
        for (int i = 0; i < 8; i++) {
            out[i * 4] = (byte) (state[i] >>> 24);
            out[i * 4 + 1] = (byte) (state[i] >>> 16);
            out[i * 4 + 2] = (byte) (state[i] >>> 8);
            out[i * 4 + 3] = (byte) state[i];
        }
    }

    private byte[] sha256(byte[] data) {
        int[] state = INIT.clone();
        int full = data.length / 64;
        for (int i = 0; i < full; i++) {
            compress(state, data, i * 64);
        }
        int rest = data.length - full * 64;
        byte[] tail = new byte[128];
        System.arraycopy(data, full * 64, tail, 0, rest);
        tail[rest] = (byte) 0x80;
        int tailLen = rest + 1 + 8 <= 64 ? 64 : 128;
        writeLength(tail, (long) data.length * 8);
        for (int off = 0; off < tailLen; off += 64) {
            compress(state, tail, off);
        }
        byte[] out = new byte[32];
        writeState(state, out);
        return out;
    }

    private void compress(int[] state, byte[] block, int offset) {
        int[] w = this.w;
        for (int i = 0; i < 16; i++) {
            int p = offset + i * 4;
            w[i] = ((block[p] & 0xff) << 24) | ((block[p + 1] & 0xff) << 16)
                    | ((block[p + 2] & 0xff) << 8) | (block[p + 3] & 0xff);
        }
        for (int i = 16; i < 64; i++) {
            int s0 = Integer.rotateRight(w[i - 15], 7) ^ Integer.rotateRight(w[i - 15], 18) ^ (w[i - 15] >>> 3);
            int s1 = Integer.rotateRight(w[i - 2], 17) ^ Integer.rotateRight(w[i - 2], 19) ^ (w[i - 2] >>> 10);
            w[i] = w[i - 16] + s0 + w[i - 7] + s1;
        }
        int a = state[0];
        int b = state[1];
        int c = state[2];
        int d = state[3];
        int e = state[4];
        int f = state[5];
        int g = state[6];
        int h = state[7];
        for (int i = 0; i < 64; i++) {
            int s1 = Integer.rotateRight(e, 6) ^ Integer.rotateRight(e, 11) ^ Integer.rotateRight(e, 25);
            int ch = (e & f) ^ (~e & g);
            int t1 = h + s1 + ch + K[i] + w[i];
            int s0 = Integer.rotateRight(a, 2) ^ Integer.rotateRight(a, 13) ^ Integer.rotateRight(a, 22);
            int maj = (a & b) ^ (a & c) ^ (b & c);
            int t2 = s0 + maj;
            h = g;
            g = f;
            f = e;
            e = d + t1;
            d = c;
            c = b;
            b = a;
            a = t1 + t2;
        }
        state[0] += a;
        state[1] += b;
        state[2] += c;
        state[3] += d;
        state[4] += e;
        state[5] += f;
        state[6] += g;
        state[7] += h;
    }
}