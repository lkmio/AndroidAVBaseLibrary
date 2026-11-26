package com.github.lkmio.androidavbaselibrary.codec;

import android.media.MediaFormat;

import com.github.lkmio.androidavbaselibrary.AVCodec;
import com.github.lkmio.androidavbaselibrary.Packet;

public interface AudioEncoder {
    interface PacketConsumer {
        void onPacket(Packet packet);
    }

    AVCodec codec();

    Packet encode(byte[] pcmData, int offset, int size, long ptsUs);

    /**
     * Encode PCM data and deliver all output packets produced (important when large PCM buffers
     * yield multiple compressed frames, e.g. AAC).
     */
    default void encode(byte[] pcmData, int offset, int size, long ptsUs, PacketConsumer consumer) {
        Packet packet = encode(pcmData, offset, size, ptsUs);
        if (packet != null && consumer != null) {
            consumer.onPacket(packet);
        }
    }

    MediaFormat getMediaFormat();

    byte[] getExtraData();

    boolean start();

    void stop();
}
