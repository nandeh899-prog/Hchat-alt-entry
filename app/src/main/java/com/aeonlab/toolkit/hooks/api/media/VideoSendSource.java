package com.aeonlab.toolkit.hooks.api.media;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

/** 微信异步视频任务独占的源文件；仅在任务完成后释放。 */
final class VideoSendSource implements AutoCloseable {
    final File directory;
    final File video;
    final File thumbnail;

    private VideoSendSource(File directory) {
        this.directory = directory;
        this.video = new File(directory, "video.mp4");
        this.thumbnail = new File(directory, "thumbnail.jpg");
    }

    static VideoSendSource copy(File cacheRoot, File original) throws IOException {
        File root = new File(cacheRoot, "AeonLab_video_send");
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("无法创建视频发送目录");
        VideoSendSource source = new VideoSendSource(Files.createTempDirectory(root.toPath(), "send_").toFile());
        try (FileInputStream input = new FileInputStream(original);
             FileOutputStream output = new FileOutputStream(source.video)) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("视频复制已取消");
                output.write(buffer, 0, count);
            }
            if (source.video.length() == 0L) throw new IOException("视频源文件为空");
            return source;
        } catch (IOException | RuntimeException e) {
            source.close();
            throw e;
        }
    }

    @Override public void close() {
        video.delete();
        thumbnail.delete();
        directory.delete();
    }
}