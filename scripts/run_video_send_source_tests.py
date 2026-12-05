#!/usr/bin/env python3
"""实际编译并执行视频异步源文件隔离回归，不依赖 Android/Gradle。"""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
source = root / 'app/src/main/java/com/aeonlab/toolkit/hooks/api/media/VideoSendSource.java'
regression = r'''package com.aeonlab.toolkit.hooks.api.media;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class VideoSourceRegression {
    static int count;
    static void verify(boolean value) { if (!value) throw new AssertionError("assertion " + (count + 1)); count++; }
    public static void main(String[] args) throws Exception {
        File cache = new File(args[0]);
        File original = new File(cache, "download.media");
        byte[] bytes = new byte[65537];
        new Random(19).nextBytes(bytes);
        Files.write(original.toPath(), bytes);
        VideoSendSource first = VideoSendSource.copy(cache, original);
        VideoSendSource second = VideoSendSource.copy(cache, original);
        verify(!first.directory.equals(second.directory));
        CountDownLatch ready = new CountDownLatch(1), allowRead = new CountDownLatch(1), done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try { ready.countDown(); allowRead.await(); if (!Arrays.equals(bytes, Files.readAllBytes(first.video.toPath()))) throw new AssertionError("源文件删除后副本损坏"); }
            catch (Throwable e) { failure.set(e); }
            finally { done.countDown(); }
        });
        worker.start();
        verify(ready.await(5, TimeUnit.SECONDS));
        verify(original.delete());
        allowRead.countDown();
        verify(done.await(5, TimeUnit.SECONDS) && failure.get() == null);
        Files.write(first.thumbnail.toPath(), new byte[]{1,2});
        first.close();
        verify(!first.directory.exists() && !first.thumbnail.exists());
        verify(Arrays.equals(bytes, Files.readAllBytes(second.video.toPath())));
        first.close();
        second.close();
        verify(!second.directory.exists());
        File empty = new File(cache, "empty"); empty.createNewFile();
        boolean rejected = false;
        try { VideoSendSource.copy(cache, empty); } catch (IOException e) { rejected = true; }
        verify(rejected && Objects.requireNonNull(new File(cache, "AeonLab_video_send").list()).length == 0);
        Files.write(original.toPath(), bytes);
        Thread.currentThread().interrupt();
        rejected = false;
        try { VideoSendSource.copy(cache, original); } catch (InterruptedIOException e) { rejected = true; }
        finally { Thread.interrupted(); }
        verify(rejected && Objects.requireNonNull(new File(cache, "AeonLab_video_send").list()).length == 0);
        System.out.println("Video send sources: " + count + " assertions passed");
    }
}
'''
with tempfile.TemporaryDirectory(prefix='video-source-tests-') as directory:
    tmp = Path(directory)
    test = tmp / 'VideoSourceRegression.java'
    test.write_text(regression)
    subprocess.run(['javac', '-encoding', 'UTF-8', '-d', str(tmp), str(source), str(test)], check=True)
    (tmp / 'cache').mkdir()
    subprocess.run(['java', '-cp', str(tmp), 'com.aeonlab.toolkit.hooks.api.media.VideoSourceRegression', str(tmp / 'cache')], check=True)
