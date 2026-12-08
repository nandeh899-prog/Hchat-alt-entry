package com.aeonlab.toolkit.hooks.api.message;
import com.aeonlab.toolkit.hooks.api.model.WeChatMessage;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
public final class MessageSourceRegression {
    static int checks;
    static void check(boolean ok) { checks++; if (!ok) throw new AssertionError("check="+checks); }
    static byte[] record(String source) {
        byte[] first="来源备注".getBytes(StandardCharsets.UTF_8);
        byte[] xml=source.getBytes(StandardCharsets.UTF_8);
        ByteBuffer b=ByteBuffer.allocate(1+2+first.length+4+2+xml.length+4+1);
        b.put((byte)123).putShort((short)first.length).put(first).putInt(7);
        b.putShort((short)xml.length).put(xml).putInt(19).put((byte)125);
        return b.array();
    }
    static void invalid(byte[] b) {
        boolean failed=false;
        try { WeChatMessageSource.resolve("",b); } catch (IllegalArgumentException e) { failed=true; }
        check(failed);
    }
    public static void main(String[] args) {
        String xml="<msgsource><atuserlist><![CDATA[wxid_self,wxid_other]]></atuserlist></msgsource>";
        byte[] b=record(xml);
        check(WeChatMessageSource.resolve("",b).equals(xml));
        // 旧数据库读取没有独立 msgSource 列时会误判，解码后的真实公共模型必须通过。
        check(!WeChatMessage.isAtMeMessage("","@昵称\u2005你好","wxid_self"));
        check(WeChatMessage.isAtMeMessage(WeChatMessageSource.resolve("",b),"@昵称\u2005你好","wxid_self"));
        check(!WeChatMessage.isAtMeMessage(WeChatMessageSource.resolve("",b),"@昵称\u2005你好","wxid_unmentioned"));
        check(WeChatMessage.isNotifyAllMessage(WeChatMessageSource.resolve("",record("<msgsource><atuserlist>notify@all</atuserlist></msgsource>")),"@所有人\u2005你好","wxid_self"));
        check(WeChatMessageSource.resolve("explicit",new byte[]{0}).equals("explicit"));
        check(WeChatMessageSource.resolve(null,null).isEmpty());
        check(WeChatMessageSource.resolve("",new byte[0]).isEmpty());
        check(WeChatMessageSource.resolve("",new byte[]{123,125}).isEmpty());
        check(WeChatMessageSource.resolve("",new byte[]{123,0,0,125}).isEmpty());
        check(WeChatMessageSource.resolve("",new byte[]{123,0,0,0,0,0,0,125}).isEmpty());
        check(WeChatMessageSource.resolve("",record("")).isEmpty());
        invalid(new byte[]{0,125}); invalid(new byte[]{123,0});
        invalid(new byte[]{123,0,125}); invalid(new byte[]{123,-1,-1,125});
        invalid(new byte[]{123,12,1,125}); invalid(new byte[]{123,0,8,125});
        invalid(new byte[]{123,0,0,0,125});
        invalid(new byte[]{123,0,0,0,0,0,0,0,125});
        for (int i=1;i<b.length-1;i++) {
            byte[] shortRecord=Arrays.copyOf(b,i+1); shortRecord[i]=125;
            try { String s=WeChatMessageSource.resolve("",shortRecord); check(s.isEmpty() || s.equals(xml)); }
            catch (IllegalArgumentException expected) { checks++; }
        }
        System.out.println("Message source LVBuffer / actual @ model: "+checks+" checks passed");
    }
}
