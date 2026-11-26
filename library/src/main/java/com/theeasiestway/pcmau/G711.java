package com.theeasiestway.pcmau;

import java.nio.ByteBuffer;

/**
 * Pure-Java ITU-T G.711 A-law / u-law codec (MIT License).
 * Drop-in replacement for native libeasypcmau.so with zero native dependencies,
 * full Android 16 KB page-size compatibility, and bounds validation.
 */
public class G711 {

    private static final int SIGN_BIT = 0x80;
    private static final int QUANT_MASK = 0x0F;
    private static final int SEG_SHIFT = 4;
    private static final int SEG_MASK = 0x70;
    private static final int BIAS = 0x84;
    private static final int CLIP = 32635;

    private static final short[] ALAW_TO_LINEAR = new short[256];
    private static final short[] ULAW_TO_LINEAR = new short[256];

    static {
        for (int i = 0; i < 256; i++) {
            ALAW_TO_LINEAR[i] = decodeAlawSample((byte) i);
            ULAW_TO_LINEAR[i] = decodeUlawSample((byte) i);
        }
    }

    private static byte encodeAlawSample(int pcm) {
        int sign;
        if (pcm >= 0) {
            sign = SIGN_BIT;
        } else {
            sign = 0;
            pcm = ~pcm; // Bit-exact ITU-T G.711 / WebRTC g711.h symmetry (-1 -> 0, -32768 -> 32767)
        }
        int comp;
        if (pcm >= 256) {
            int exponent = 7;
            for (int expMask = 0x4000; (pcm & expMask) == 0 && exponent > 0; exponent--, expMask >>= 1) {
                // find highest bit
            }
            int mantissa = (pcm >> ((exponent == 0) ? 4 : (exponent + 3))) & QUANT_MASK;
            comp = (exponent << SEG_SHIFT) | mantissa;
        } else {
            comp = pcm >> 4;
        }
        return (byte) ((comp | sign) ^ 0x55);
    }

    private static short decodeAlawSample(byte alaw) {
        int val = (alaw ^ 0x55) & 0xFF;
        int t = (val & QUANT_MASK) << 4;
        int seg = (val & SEG_MASK) >> SEG_SHIFT;
        if (seg == 0) {
            t += 8;
        } else if (seg == 1) {
            t += 0x108;
        } else {
            t += 0x108;
            t <<= (seg - 1);
        }
        return (short) ((val & SIGN_BIT) != 0 ? t : -t);
    }

    private static byte encodeUlawSample(int pcm) {
        int sign;
        if (pcm < 0) {
            sign = SIGN_BIT;
            pcm = ~pcm; // Bit-exact ITU-T G.711 / WebRTC g711.h symmetry (-1 -> 0, -32768 -> 32767)
        } else {
            sign = 0;
        }
        if (pcm > CLIP) {
            pcm = CLIP;
        }
        pcm += BIAS;
        int exponent = 7;
        for (int expMask = 0x4000; (pcm & expMask) == 0 && exponent > 0; exponent--, expMask >>= 1) {
            // find highest bit
        }
        int mantissa = (pcm >> (exponent + 3)) & QUANT_MASK;
        return (byte) ~(sign | (exponent << SEG_SHIFT) | mantissa);
    }

    private static short decodeUlawSample(byte ulaw) {
        int val = (~ulaw) & 0xFF;
        int t = ((val & QUANT_MASK) << 3) + BIAS;
        t <<= (val & SEG_MASK) >> SEG_SHIFT;
        return (short) ((val & SIGN_BIT) != 0 ? (BIAS - t) : (t - BIAS));
    }

    //
    // Encoding
    //

    public static byte[] encodeA(byte[] bytes) {
        if (bytes == null || bytes.length < 2) return new byte[0];
        byte[] out = new byte[bytes.length / 2];
        encodeA(bytes, 0, bytes.length, out, 0);
        return out;
    }

    public static void encodeA(byte[] pcm, int offset, int length, byte[] g711a, int g711a_offset) {
        if (pcm == null || g711a == null || offset < 0 || length < 2 || g711a_offset < 0) return;
        int maxLen = Math.min(length, pcm.length - offset);
        int samples = Math.min(maxLen / 2, g711a.length - g711a_offset);
        for (int i = 0; i < samples; i++) {
            int p = offset + i * 2;
            short sample = (short) ((pcm[p] & 0xFF) | (pcm[p + 1] << 8));
            g711a[g711a_offset + i] = encodeAlawSample(sample);
        }
    }

    public static short[] encodeA(short[] shorts) {
        if (shorts == null) return new short[0];
        short[] out = new short[shorts.length];
        for (int i = 0; i < shorts.length; i++) {
            out[i] = (short) (encodeAlawSample(shorts[i]) & 0xFF);
        }
        return out;
    }

    public static byte[] encodeU(byte[] bytes) {
        if (bytes == null || bytes.length < 2) return new byte[0];
        byte[] out = new byte[bytes.length / 2];
        encodeU(bytes, 0, bytes.length, out, 0);
        return out;
    }

    public static void encodeU(byte[] pcm, int offset, int length, byte[] g711u, int g711u_offset) {
        if (pcm == null || g711u == null || offset < 0 || length < 2 || g711u_offset < 0) return;
        int maxLen = Math.min(length, pcm.length - offset);
        int samples = Math.min(maxLen / 2, g711u.length - g711u_offset);
        for (int i = 0; i < samples; i++) {
            int p = offset + i * 2;
            short sample = (short) ((pcm[p] & 0xFF) | (pcm[p + 1] << 8));
            g711u[g711u_offset + i] = encodeUlawSample(sample);
        }
    }

    public static void encodeADirect(ByteBuffer pcm, ByteBuffer g711a) {
        if (pcm == null || g711a == null) return;
        int samples = Math.min(pcm.remaining() / 2, g711a.remaining());
        int inPos = pcm.position();
        int outPos = g711a.position();
        for (int i = 0; i < samples; i++) {
            int p = inPos + i * 2;
            short sample = (short) ((pcm.get(p) & 0xFF) | (pcm.get(p + 1) << 8));
            g711a.put(outPos + i, encodeAlawSample(sample));
        }
    }

    public static void encodeUDirect(ByteBuffer pcm, ByteBuffer g711u) {
        if (pcm == null || g711u == null) return;
        int samples = Math.min(pcm.remaining() / 2, g711u.remaining());
        int inPos = pcm.position();
        int outPos = g711u.position();
        for (int i = 0; i < samples; i++) {
            int p = inPos + i * 2;
            short sample = (short) ((pcm.get(p) & 0xFF) | (pcm.get(p + 1) << 8));
            g711u.put(outPos + i, encodeUlawSample(sample));
        }
    }

    public static short[] encodeU(short[] shorts) {
        if (shorts == null) return new short[0];
        short[] out = new short[shorts.length];
        for (int i = 0; i < shorts.length; i++) {
            out[i] = (short) (encodeUlawSample(shorts[i]) & 0xFF);
        }
        return out;
    }

    //
    // Decoding
    //

    public static byte[] decodeA(byte[] bytes) {
        if (bytes == null) return new byte[0];
        byte[] out = new byte[bytes.length * 2];
        decodeA(bytes, 0, bytes.length, out, 0);
        return out;
    }

    public static void decodeA(byte[] g711a, int offset, int length, byte[] pcm, int pcm_offset) {
        if (g711a == null || pcm == null || offset < 0 || length <= 0 || pcm_offset < 0) return;
        int maxLen = Math.min(length, g711a.length - offset);
        int samples = Math.min(maxLen, (pcm.length - pcm_offset) / 2);
        for (int i = 0; i < samples; i++) {
            short s = ALAW_TO_LINEAR[g711a[offset + i] & 0xFF];
            int p = pcm_offset + i * 2;
            pcm[p] = (byte) (s & 0xFF);
            pcm[p + 1] = (byte) ((s >> 8) & 0xFF);
        }
    }

    public static short[] decodeA(short[] shorts) {
        if (shorts == null) return new short[0];
        short[] out = new short[shorts.length];
        for (int i = 0; i < shorts.length; i++) {
            out[i] = ALAW_TO_LINEAR[shorts[i] & 0xFF];
        }
        return out;
    }

    public static byte[] decodeU(byte[] bytes) {
        if (bytes == null) return new byte[0];
        byte[] out = new byte[bytes.length * 2];
        decodeU(bytes, 0, bytes.length, out, 0);
        return out;
    }

    public static void decodeU(byte[] g711u, int offset, int length, byte[] pcm, int pcm_offset) {
        if (g711u == null || pcm == null || offset < 0 || length <= 0 || pcm_offset < 0) return;
        int maxLen = Math.min(length, g711u.length - offset);
        int samples = Math.min(maxLen, (pcm.length - pcm_offset) / 2);
        for (int i = 0; i < samples; i++) {
            short s = ULAW_TO_LINEAR[g711u[offset + i] & 0xFF];
            int p = pcm_offset + i * 2;
            pcm[p] = (byte) (s & 0xFF);
            pcm[p + 1] = (byte) ((s >> 8) & 0xFF);
        }
    }

    public static void decodeADirect(ByteBuffer g711a, ByteBuffer pcm) {
        if (g711a == null || pcm == null) return;
        int samples = Math.min(g711a.remaining(), pcm.remaining() / 2);
        int inPos = g711a.position();
        int outPos = pcm.position();
        for (int i = 0; i < samples; i++) {
            short s = ALAW_TO_LINEAR[g711a.get(inPos + i) & 0xFF];
            int p = outPos + i * 2;
            pcm.put(p, (byte) (s & 0xFF));
            pcm.put(p + 1, (byte) ((s >> 8) & 0xFF));
        }
    }

    public static void decodeUDirect(ByteBuffer g711u, ByteBuffer pcm) {
        if (g711u == null || pcm == null) return;
        int samples = Math.min(g711u.remaining(), pcm.remaining() / 2);
        int inPos = g711u.position();
        int outPos = pcm.position();
        for (int i = 0; i < samples; i++) {
            short s = ULAW_TO_LINEAR[g711u.get(inPos + i) & 0xFF];
            int p = outPos + i * 2;
            pcm.put(p, (byte) (s & 0xFF));
            pcm.put(p + 1, (byte) ((s >> 8) & 0xFF));
        }
    }

    public static short[] decodeU(short[] shorts) {
        if (shorts == null) return new short[0];
        short[] out = new short[shorts.length];
        for (int i = 0; i < shorts.length; i++) {
            out[i] = ULAW_TO_LINEAR[shorts[i] & 0xFF];
        }
        return out;
    }

    //
    // Converting
    //

    public static byte[] convertAtoU(byte[] bytes) {
        if (bytes == null) return new byte[0];
        byte[] out = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            out[i] = encodeUlawSample(ALAW_TO_LINEAR[bytes[i] & 0xFF]);
        }
        return out;
    }

    public static short[] convertAtoU(short[] shorts) {
        if (shorts == null) return new short[0];
        short[] out = new short[shorts.length];
        for (int i = 0; i < shorts.length; i++) {
            out[i] = (short) (encodeUlawSample(ALAW_TO_LINEAR[shorts[i] & 0xFF]) & 0xFF);
        }
        return out;
    }

    public static byte[] convertUtoA(byte[] bytes) {
        if (bytes == null) return new byte[0];
        byte[] out = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            out[i] = encodeAlawSample(ULAW_TO_LINEAR[bytes[i] & 0xFF]);
        }
        return out;
    }

    public static short[] convertUtoA(short[] shorts) {
        if (shorts == null) return new short[0];
        short[] out = new short[shorts.length];
        for (int i = 0; i < shorts.length; i++) {
            out[i] = (short) (encodeAlawSample(ULAW_TO_LINEAR[shorts[i] & 0xFF]) & 0xFF);
        }
        return out;
    }

    public static short[] convert(byte[] bytes) {
        if (bytes == null || bytes.length < 2) return new short[0];
        short[] out = new short[bytes.length / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) ((bytes[i * 2] & 0xFF) | (bytes[i * 2 + 1] << 8));
        }
        return out;
    }

    public static byte[] convert(short[] shorts) {
        if (shorts == null) return new byte[0];
        byte[] out = new byte[shorts.length * 2];
        for (int i = 0; i < shorts.length; i++) {
            out[i * 2] = (byte) (shorts[i] & 0xFF);
            out[i * 2 + 1] = (byte) ((shorts[i] >> 8) & 0xFF);
        }
        return out;
    }
}
