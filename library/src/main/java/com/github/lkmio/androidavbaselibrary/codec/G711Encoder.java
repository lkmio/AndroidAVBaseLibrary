package com.github.lkmio.androidavbaselibrary.codec;

import android.media.MediaFormat;

import com.github.lkmio.androidavbaselibrary.AVCodec;
import com.github.lkmio.androidavbaselibrary.Packet;
import com.theeasiestway.pcmau.G711;

import java.nio.ByteBuffer;

public class G711Encoder implements AudioEncoder {
    private static final String MIME_G711A = "audio/g711-alaw";
    private static final String MIME_G711U = "audio/g711-mlaw";

    AVCodec mCodec;

    private final int mSampleRate;

    private final int mChannelCount;

    private MediaFormat mMediaFormat;

    private final Packet mReusablePacket = new Packet();

    private byte[] mOutputData;

    private ByteBuffer mOutputDataBuffer;

    public G711Encoder(AVCodec codec) {
        this(codec, 8000, 1);
    }

    public G711Encoder(AVCodec codec, int sampleRate, int channelCount) {
        assert AVCodec.G711A == codec || AVCodec.G711U == codec;
        this.mCodec = codec;
        this.mSampleRate = sampleRate > 0 ? sampleRate : 8000;
        this.mChannelCount = channelCount > 0 ? channelCount : 1;
    }

    @Override
    public AVCodec codec() {
        return mCodec;
    }

    @Override
    public Packet encode(byte[] pcmData, int offset, int size, long ptsUs) {
        if (pcmData == null || offset < 0 || size < 2 || offset + size > pcmData.length) {
            return null;
        }
        int outputSize = size / 2;
        ensureOutputBufferCapacity(outputSize);
        if (AVCodec.G711A == mCodec) {
            G711.encodeA(pcmData, offset, size, mOutputData, 0);
        } else if (AVCodec.G711U == mCodec) {
            G711.encodeU(pcmData, offset, size, mOutputData, 0);
        }

        mOutputDataBuffer.clear();
        mOutputDataBuffer.put(mOutputData, 0, outputSize);
        mOutputDataBuffer.position(0);
        mOutputDataBuffer.limit(outputSize);
        mReusablePacket.data = mOutputDataBuffer;
        mReusablePacket.codec = mCodec;
        mReusablePacket.presentationTimeUs = ptsUs;
        double bytesPerMs = (mSampleRate * mChannelCount * 2.0) / 1000.0;
        mReusablePacket.duration = bytesPerMs > 0 ? Math.max(1, (int) Math.round(size / bytesPerMs)) : 20;
        mReusablePacket.flags = 0;
        return mReusablePacket;
    }

    @Override
    public boolean start() {
        String mime = AVCodec.G711A == mCodec ? MIME_G711A : MIME_G711U;
        mMediaFormat = MediaFormat.createAudioFormat(mime, mSampleRate, mChannelCount);
        return true;
    }

    @Override
    public MediaFormat getMediaFormat() {
        return mMediaFormat;
    }

    @Override
    public byte[] getExtraData() {
        return null;
    }

    @Override
    public void stop() {
        mMediaFormat = null;
    }

    private void ensureOutputBufferCapacity(int size) {
        if (mOutputData == null || mOutputData.length < size) {
            mOutputData = new byte[size];
            mOutputDataBuffer = ByteBuffer.allocateDirect(size);
        }
    }
}
