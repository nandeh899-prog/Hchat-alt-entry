#!/usr/bin/env python3
"""Execute the production decode loop with deterministic codec backpressure and PCM output."""
from pathlib import Path
import subprocess
import tempfile
root = Path(__file__).resolve().parents[1]
source = (root / 'app/src/main/java/me/yun/silk/AacCodec.java').read_text()
start = source.index('    private static DecodeResult decodeAacFileWithInfo(')
brace = source.index('{', start)
end, depth = brace + 1, 1
while depth:
    depth += (source[end] == '{') - (source[end] == '}')
    end += 1
method = source[start:end]
with tempfile.TemporaryDirectory(prefix='aeonlab-decode-') as directory:
    work = Path(directory)
    (work / 'DecodeLoopRegression.java').write_text(r"""
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class DecodeLoopRegression {
    static final int TIMEOUT_US = 10000, DECODE_POLL_US = 1000;
    static final long DECODE_STALL_TIMEOUT_MS = 30000L;
    static final int DEFAULT_SAMPLE_RATE = 44100, DEFAULT_CHANNEL_COUNT = 1;
    static int checks;
    static void check(boolean b, String m) { checks++; if (!b) throw new AssertionError(m); }
    static class SystemClock {
        static long now;
        static long elapsedRealtime() { now += MediaCodec.stall ? 10001 : 1; return now; }
    }
    interface AacCallback { void onMessage(String text); }
    static class AudioInfo {
        int sampleRate, channelCount;
        AudioInfo(int r, int c) { sampleRate=r; channelCount=c; }
    }
    static class DecodeResult {
        int code; AudioInfo audioInfo;
        DecodeResult(int c, AudioInfo a) { code=c; audioInfo=a; }
    }
    static class MediaFormat {
        static final String KEY_MIME="mime", KEY_SAMPLE_RATE="rate", KEY_CHANNEL_COUNT="channels";
        boolean containsKey(String k) { return true; }
        String getString(String k) { return "audio/opus"; }
        int getInteger(String k) { return k.equals(KEY_SAMPLE_RATE) ? 48000 : MediaCodec.channels; }
    }
    static class MediaExtractor {
        int sample;
        void setDataSource(String p) {}
        int getTrackCount() { return 1; }
        MediaFormat getTrackFormat(int i) { return new MediaFormat(); }
        void selectTrack(int i) {}
        int readSampleData(ByteBuffer b, int offset) {
            if (sample == 3) return -1;
            b.put((byte) sample); return 1;
        }
        long getSampleTime() { return sample*20000L; }
        void advance() { sample++; }
        void release() { MediaCodec.extractorReleased = true; }
    }
    static class MediaCodec {
        static final int BUFFER_FLAG_END_OF_STREAM=4, INFO_OUTPUT_BUFFERS_CHANGED=-3, INFO_OUTPUT_FORMAT_CHANGED=-2;
        static int channels, mode, maxWait;
        static boolean stall, released, stopped, extractorReleased;
        static byte[][] chunks;
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        ByteBuffer[] inputs={ByteBuffer.allocate(16)};
        ByteBuffer[] outputs={ByteBuffer.allocate(128)};
        int info=0, calls=0;
        static class BufferInfo { int flags, offset, size; }
        static MediaCodec createDecoderByType(String m) { return new MediaCodec(); }
        void configure(MediaFormat f, Object a, Object b, int flags) {}
        void start() {}
        ByteBuffer[] getInputBuffers() { return inputs; }
        ByteBuffer[] getOutputBuffers() { return outputs; }
        int dequeueInputBuffer(long timeout) { return pending.size()<2 && !stall ? 0 : -1; }
        void queueInputBuffer(int i, int offset, int size, long pts, int flags) {
            pending.add(flags==4 ? 3 : (int) inputs[0].get(0));
        }
        int dequeueOutputBuffer(BufferInfo b, long timeout) {
            maxWait=Math.max(maxWait,(int)timeout);
            if (mode==1 && ++calls==5) throw new IllegalStateException("injected decode failure");
            if (stall) return -1;
            if (info++==0) return INFO_OUTPUT_FORMAT_CHANGED;
            if (info==2) return INFO_OUTPUT_BUFFERS_CHANGED;
            if (pending.isEmpty()) return -1;
            int n=pending.remove();
            b.offset=4; b.flags=n==3 ? 4 : 0; b.size=n==3 ? 0 : chunks[n].length;
            outputs[0].clear();
            outputs[0].position(4);
            if (n<3) outputs[0].put(chunks[n]);
            return 0;
        }
        MediaFormat getOutputFormat() { return new MediaFormat(); }
        void releaseOutputBuffer(int i, boolean render) {}
        void stop() { stopped=true; }
        void release() { released=true; }
    }
""" + method + r"""
    static byte[] samples(int... samples) {
        ByteBuffer b=ByteBuffer.allocate(samples.length*2).order(ByteOrder.LITTLE_ENDIAN);
        for (int value:samples) b.putShort((short)value);
        return b.array();
    }
    static void setup(int channels, int mode) {
        MediaCodec.channels=channels; MediaCodec.mode=mode; MediaCodec.maxWait=0;
        MediaCodec.stall=mode==2; MediaCodec.released=false; MediaCodec.stopped=false;
        MediaCodec.extractorReleased=false; SystemClock.now=0;
        MediaCodec.chunks=channels==1
            ? new byte[][]{samples(100,-100,32767,-32768),samples(7),samples(9,11)}
            : new byte[][]{samples(100,300,-100,-300,32767,32767,-32768,-32768),samples(6,8),samples(8,10,10,12)};
    }
    public static void main(String[] args) throws Exception {
        Path input=Paths.get(args[0],"input.ogg"), output=Paths.get(args[0],"output.pcm");
        Files.write(input,new byte[]{1});
        byte[] expected=samples(100,-100,32767,-32768,7,9,11);
        for (int channels:new int[]{1,2}) {
            setup(channels,0);
            DecodeResult result=decodeAacFileWithInfo(input.toString(),output.toString(),null);
            check(result.code==0,"decode success");
            byte[] pcm=Files.readAllBytes(output);
            byte[] want=channels==1 ? expected : samples(200,-200,32767,-32768,7,9,11);
            check(Arrays.equals(pcm,want),"variable output sizes, offsets and mono mix preserve exact samples");
            check(result.audioInfo.sampleRate==48000 && result.audioInfo.channelCount==1,"format metadata");
            check(MediaCodec.maxWait<=1000,"bounded decoder wait");
            check(MediaCodec.released && MediaCodec.stopped && MediaCodec.extractorReleased,"success cleanup");
        }
        for (int mode:new int[]{1,2,3}) {
            setup(1,mode); Files.write(output,new byte[]{99});
            if (mode==3) Thread.currentThread().interrupt();
            DecodeResult result=decodeAacFileWithInfo(input.toString(),output.toString(),null);
            Thread.interrupted();
            check(result.code==(mode==3 ? -804 : -803),"failure / stall / interruption error code");
            check(!Files.exists(output),"failed decode deletes partial output");
            check(MediaCodec.released && MediaCodec.stopped && MediaCodec.extractorReleased,"error cleanup");
        }
        setup(1,0);
        DecodeResult absent=decodeAacFileWithInfo(input.toString()+".missing",output.toString(),null);
        check(absent.code==-801 && !Files.exists(output),"missing input");
        System.out.println("PASS: "+checks+" decode-loop checks");
    }
}
""")
    logdir = work / 'com/aeonlab/toolkit/utils'
    logdir.mkdir(parents=True)
    (logdir / 'HLog.java').write_text('package com.aeonlab.toolkit.utils; public class HLog { public static void i(String m) {} }')
    subprocess.run(['javac', '-d', str(work), str(work/'DecodeLoopRegression.java'), str(logdir/'HLog.java')], check=True)
    subprocess.run(['java', '-cp', str(work), 'DecodeLoopRegression', str(work)], check=True)
