package com.aeonlab.toolkit.hooks.api.message;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** 消息 LVBuffer 的前缀布局：String、int、msgsource String（8.0.49 字节码核验）。 */
public final class WeChatMessageSource {
    private WeChatMessageSource() {}

    public static String resolve(String explicit, Object lvbuffer) {
        if (explicit != null && !explicit.trim().isEmpty()) return explicit;
        if (!(lvbuffer instanceof byte[]) || ((byte[]) lvbuffer).length == 0) return "";
        byte[] bytes = (byte[]) lvbuffer;
        if (bytes.length < 2 || bytes[0] != 123 || bytes[bytes.length - 1] != 125) {
            throw new IllegalArgumentException("消息 LVBuffer 边界无效");
        }
        ByteBuffer data = ByteBuffer.wrap(bytes, 1, bytes.length - 2).slice();
        if (!data.hasRemaining()) return "";
        readString(data);
        if (!data.hasRemaining()) return "";
        if (data.remaining() < 4) throw new IllegalArgumentException("消息 LVBuffer 整数不完整");
        data.getInt();
        if (!data.hasRemaining()) return "";
        return readString(data);
    }

    private static String readString(ByteBuffer data) {
        if (data.remaining() < 2) throw new IllegalArgumentException("消息 LVBuffer 字符串长度不完整");
        int length = data.getShort();
        if (length < 0 || length > 3072 || length > data.remaining()) {
            throw new IllegalArgumentException("消息 LVBuffer 字符串长度无效");
        }
        byte[] text = new byte[length];
        data.get(text);
        return new String(text, StandardCharsets.UTF_8);
    }
}
