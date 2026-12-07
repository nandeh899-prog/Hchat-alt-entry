// diange_engine.java - 多平台点歌 v2.0 引擎（由 /workspace/点歌/多平台点歌_智能替换版/main.java 适配生成）
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import android.widget.CheckBox;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Collections;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.ListView;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.text.TextWatcher;
import android.text.Editable;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.ScrollView;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.content.Context;
import android.view.ViewGroup;

import org.json.JSONObject;
import org.json.JSONArray;
import com.tencent.mm.opensdk.modelmsg.WXMediaMessage;
import com.tencent.mm.opensdk.modelmsg.WXMusicObject;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import java.time.Duration;
import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

private List dgSCachedFriendList = null;
private List dgSCachedGroupList = null;

private final String SELF_ONCLICK_ENABLED_KEY = "self_onclick_music_enabled";
private final String CUSTOM_SINGER_KEY = "custom_singer_name";
private final String NICKNAME_SUFFIX_KEY = "nickname_singer_suffix";
private final String CARD_COMMANDS_KEY = "card_music_commands";
private final String VOICE_COMMANDS_KEY = "voice_music_commands";
private final String QQ_UIN_KEY = "uin";
private final String AUTO_FALLBACK_ENABLED_KEY = "music_auto_fallback_enabled";
private final String DEFAULT_CARD_COMMANDS = "点歌";
private final String DEFAULT_VOICE_COMMANDS = "语音点歌";
private final String DEFAULT_QQ_UIN = "3449496653";
private final String API_URL_KEY_PREFIX = "api_url_";
private final String API_NAME_PATH_KEY_PREFIX = "api_name_path_";
private final String API_SINGER_PATH_KEY_PREFIX = "api_singer_path_";
private final String API_URL_PATH_KEY_PREFIX = "api_url_path_";
private final String API_PIC_PATH_KEY_PREFIX = "api_pic_path_";
private final String API_LYRIC_PATH_KEY_PREFIX = "api_lyric_path_";
private final String API_TYPE_KEY_PREFIX = "api_type_";
private final String API_RESOLVER_SOURCE_KEY_PREFIX = "api_resolver_source_";
private final String API_VOICE_STATE_KEY_PREFIX = "api_voice_state_";
private final String API_ID_PATH_KEY_PREFIX = "api_id_path_";
private final String API_HASH_PATH_KEY_PREFIX = "api_hash_path_";
private final String API_RID_PATH_KEY_PREFIX = "api_rid_path_";
private final String API_CUSTOM_NAME_KEY_PREFIX = "api_custom_name_";
private final String SNIFF_TEST_KEYWORD = "偏爱";
private final String MUSIC_APP_ID = "wx485a97c844086dc9";

private final String[] SOURCES = {"netease", "qq", "kugou", "kuwo", "soda", "migu"};
private final String[] SOURCE_NAMES = {"网易云音乐", "QQ音乐", "酷狗音乐", "酷我音乐", "汽水音乐", "咪咕音乐"};
private final String[] SOURCE_PREFIXES = {"网易点歌", "QQ点歌", "酷狗点歌", "酷我点歌", "汽水点歌", "咪咕点歌"};
private final ThreadLocal sVoiceMode = new ThreadLocal();
private final ThreadLocal sVoiceSent = new ThreadLocal();
private final ThreadLocal sVoiceLastError = new ThreadLocal();
private final ThreadLocal sMusicSent = new ThreadLocal();
private final ThreadLocal sFallbackMode = new ThreadLocal();
private final ThreadLocal sFallbackLastError = new ThreadLocal();

public boolean dgOnClickSendBtn(String text) {
    String group = getTargetTalker();
    String normalizedVoiceText = normalizeVoiceCommand(text);
    String normalizedCardText = normalizeCardCommand(text);

    if (text.startsWith("/设置点歌uin ")) {
        String uin = text.substring(8).trim();
        putString(QQ_UIN_KEY, uin.isEmpty() ? DEFAULT_QQ_UIN : uin);
        insertSystemMsg(group, "成功设置QQ音乐uin " + uin, System.currentTimeMillis());
        return true;
    }

    if (getBoolean(SELF_ONCLICK_ENABLED_KEY, false) && normalizedVoiceText != null) {
        final String searchText = normalizedVoiceText;
        final String talker = group;
        final String myWxid = getLoginWxid();

        new Thread(new Runnable() {
            public void run() {
                processVoiceCommand(searchText, talker, 0, myWxid);
            }
        }).start();
        return true;
    }

    if (getBoolean(SELF_ONCLICK_ENABLED_KEY, false) && (normalizedCardText != null || isMusicCommand(text))) {
        final String searchText = normalizedCardText != null ? normalizedCardText : text;
        final String talker = group;
        final String myWxid = getLoginWxid();

        new Thread(new Runnable() {
            public void run() {
                processMusicCommand(searchText, talker, 0, myWxid);
            }
        }).start();
        return true;
    }

    return false;
}

public void dgOnHandleMsg(Object data) {
    if (data == null || !data.isText()) return;
    final String text = data.getContent();
    final String qun = data.getTalker();
    final String sender = data.getSendTalker();
    final long msgId = data.getMsgId();
    final String normalizedVoiceText = normalizeVoiceCommand(text);
    final String normalizedCardText = normalizeCardCommand(text);

    if (isFiltered(data)) return;
    if (normalizedVoiceText == null && normalizedCardText == null && !isMusicCommand(text)) return;

    new Thread(new Runnable() {
        public void run() {
            if (normalizedVoiceText != null) {
                processVoiceCommand(normalizedVoiceText, qun, msgId, sender);
            } else {
                processMusicCommand(normalizedCardText != null ? normalizedCardText : text, qun, msgId, sender);
            }
        }
    }).start();
}

public void dgOpenSettings(final Runnable onBack) {
    showMusicSettingDialog(onBack);
}

public void processMusicCommand(String text, String qun, long msgId, String senderWxid) {
    sMusicSent.set(Boolean.FALSE);
    sFallbackLastError.set("");
    String title = "";
    String tempSinger = "";

    boolean neteaseOn = getBoolean("netease_switch", true);
    boolean qqOn = getBoolean("qq_switch", true);
    boolean kugouOn = getBoolean("kugou_switch", true);
    boolean kuwoOn = getBoolean("kuwo_switch", true);
    boolean sodaOn = getBoolean("soda_switch", true);
    boolean miguOn = getBoolean("migu_switch", true);

    try {
    if (text.startsWith("点歌")) {
        String rawContent = text.substring(2).trim();
        int ampIndex = rawContent.indexOf('&');
        if (ampIndex != -1) {
            title = rawContent.substring(0, ampIndex).trim();
            tempSinger = rawContent.substring(ampIndex + 1).trim();
        } else {
            title = rawContent;
        }

        if (!title.isEmpty()) {
            dispatchGeneralMusicSearch(qun, title, msgId, senderWxid, tempSinger);
        }
        return;
    }

    for (int i = 0; i < SOURCES.length; i++) {
        String prefix = SOURCE_PREFIXES[i];
        String sourceKey = SOURCES[i];
        boolean sourceOn = getBoolean(sourceKey + "_switch", true);

        if (sourceOn && text.startsWith(prefix)) {
            String rawContent = text.substring(prefix.length()).trim();
            int ampIndex = rawContent.indexOf('&');
            if (ampIndex != -1) {
                title = rawContent.substring(0, ampIndex).trim();
                tempSinger = rawContent.substring(ampIndex + 1).trim();
            } else {
                title = rawContent;
            }

            if (!title.isEmpty()) {
                if (!dispatchSourceWithFallback(qun, title, msgId, senderWxid, sourceKey, tempSinger)) {
                    sendFinalSearchFailure(qun, msgId);
                }
            }
            return;
        }
    }
    } finally {
        sFallbackMode.remove();
        sFallbackLastError.remove();
        sMusicSent.remove();
    }
}

public void processVoiceCommand(String text, String qun, long msgId, String senderWxid) {
    sVoiceMode.set(Boolean.TRUE);
    sVoiceSent.set(Boolean.FALSE);
    sVoiceLastError.set("");
    try {
        sendReplyMsgNow(qun, msgId, "🎼音频制作中…");
        processMusicCommand(text, qun, msgId, senderWxid);
    } finally {
        boolean sent = Boolean.TRUE.equals(sVoiceSent.get());
        String lastError = String.valueOf(sVoiceLastError.get());
        sVoiceMode.remove();
        sVoiceSent.remove();
        sVoiceLastError.remove();
        if (!sent) {
            if (lastError == null || lastError.trim().isEmpty() || "null".equalsIgnoreCase(lastError)) {
                lastError = "未搜到可发送语音的歌曲";
            }
            sendReplyMsgNow(qun, msgId, lastError);
        }
    }
}

private boolean isMusicCommand(String text) {
    return text.startsWith("点歌") ||
           text.startsWith("QQ点歌") ||
           text.startsWith("网易点歌") ||
           text.startsWith("酷狗点歌") ||
           text.startsWith("酷我点歌") ||
           text.startsWith("汽水点歌") ||
           text.startsWith("咪咕点歌");
}

private String normalizeCardCommand(String text) {
    return normalizeConfiguredCommand(text, CARD_COMMANDS_KEY, DEFAULT_CARD_COMMANDS);
}

private String normalizeVoiceCommand(String text) {
    return normalizeConfiguredCommand(text, VOICE_COMMANDS_KEY, DEFAULT_VOICE_COMMANDS);
}

private String normalizeConfiguredCommand(String text, String key, String defValue) {
    if (text == null) return null;
    String config = getString(key, defValue);
    String[] arr = config.split("[,，\n]");
    for (int i = 0; i < arr.length; i++) {
        String prefix = arr[i] == null ? "" : arr[i].trim();
        if (prefix.isEmpty()) continue;
        if (text.startsWith(prefix)) {
            String payload = text.substring(prefix.length()).trim();
            if (!payload.isEmpty()) return "点歌 " + payload;
        }
    }
    return null;
}

private void dg_sendProcessedMusicMsg(String talker, String title, String singer, String url, String lyric, String pic, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    String finalSinger = singer;
    String finalPic = pic;

    if (!TextUtils.isEmpty(tempSinger)) {
        finalSinger = tempSinger;
    }
    else {
        String customSinger = getString(CUSTOM_SINGER_KEY, "");
        if (!TextUtils.isEmpty(customSinger)) {
            finalSinger = customSinger;
        }
        else {
            boolean useNickname = getBoolean("multi_" + sourceKey + "_nickname", false);
            if (useNickname) {
                String nick = getFriendName(senderWxid, talker);
                if (!TextUtils.isEmpty(nick)) {
                    String suffix = getString(NICKNAME_SUFFIX_KEY, "");
                    finalSinger = nick + (TextUtils.isEmpty(suffix) ? "" : suffix);
                }
            }
        }
    }

    boolean useAvatar = getBoolean("multi_" + sourceKey + "_avatar", false);
    if (useAvatar) {
        String avatar = getAvatarUrl(senderWxid, true);
        if (!TextUtils.isEmpty(avatar)) {
            finalPic = avatar;
        }
    }

    if (lyric == null || lyric.isEmpty()) {
        lyric = "[99:99.99]暂无歌词";
    }
    if (Boolean.TRUE.equals(sVoiceMode.get())) {
        if (Boolean.TRUE.equals(sVoiceSent.get())) return;
        if (sendProcessedVoiceMsg(talker, title, finalSinger, url, sourceKey)) {
            sVoiceSent.set(Boolean.TRUE);
            sMusicSent.set(Boolean.TRUE);
        }
        return;
    }
    byte[] thumbData = null;
    if (!TextUtils.isEmpty(finalPic)) {
        try {
            thumbData = getImageBytes(finalPic);
            if (thumbData != null && thumbData.length == 0) thumbData = null;
        } catch (Exception ignored) {}
    }
    try {
        String safeTitle = escapeXml(title);
        String safeSinger = escapeXml(finalSinger);
        String safeUrl = escapeXml(url);
        String safeAlbum = escapeXml(finalPic);
        String safeLyric = escapeXml(lyric);
        String xml = "<msg>" +
            "<appmsg appid=\"" + MUSIC_APP_ID + "\" sdkver=\"\">" +
            "<title>" + safeTitle + "</title>" +
            "<des>" + safeSinger + "</des>" +
            "<action>view</action>" +
            "<type>76</type>" +
            "<url>" + safeUrl + "</url>" +
            "<dataurl>" + safeUrl + "</dataurl>" +
            "<songalbumurl>" + safeAlbum + "</songalbumurl>" +
            "<songlyric>" + safeLyric + "</songlyric>" +
            "<musicShareItem>" +
            "<mvCoverUrl>" + safeAlbum + "</mvCoverUrl>" +
            "<mvSingerName>" + safeSinger + "</mvSingerName>" +
            "<mid>getlinkmid_</mid>" +
            "</musicShareItem>" +
            "</appmsg>" +
            "</msg>";
        sendXmlMsg(talker, xml);
        sMusicSent.set(Boolean.TRUE);
    } catch (Throwable e) {
        dg_sendReplyMsg(talker, msgId, "XML卡片发送失败: " + e.getMessage());
    }
}

private void dg_sendProcessedMusicMsg(String talker, String title, String singer, String url, String lyric, String pic, long msgId, String senderWxid, String sourceKey) {
    dg_sendProcessedMusicMsg(talker, title, singer, url, lyric, pic, msgId, senderWxid, sourceKey, "");
}

private void dg_sendReplyMsg(String talker, long msgId, String content) {
    if (Boolean.TRUE.equals(sFallbackMode.get())) {
        sFallbackLastError.set(content);
        return;
    }
    if (Boolean.TRUE.equals(sVoiceMode.get())) {
        sVoiceLastError.set(content);
        return;
    }
    sendReplyMsgNow(talker, msgId, content);
}

private void sendReplyMsgNow(String talker, long msgId, String content) {
    if (msgId == 0) {
        sendText(talker, content);
    } else {
        sendQuoteMsg(talker, msgId, content);
    }
}

private String escapeXml(String s) {
    if (s == null) return "";
    return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
}

private void dispatchGeneralMusicSearch(String qun, String title, long msgId, String senderWxid, String tempSinger) {
    sFallbackMode.set(Boolean.TRUE);
    try {
        java.util.HashSet<String> tried = new java.util.HashSet<String>();
        for (int i = 0; i < SOURCES.length; i++) {
            String sourceKey = SOURCES[i];
            if (!isSourceEnabledForGeneric(sourceKey)) continue;
            tried.add(sourceKey);
            dispatchSingleSource(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            if (Boolean.TRUE.equals(sMusicSent.get())) return;
        }
        for (int i = 0; i < SOURCES.length; i++) {
            String sourceKey = SOURCES[i];
            if (tried.contains(sourceKey)) continue;
            if (!isSourceEnabledForFallback(sourceKey)) continue;
            dispatchSingleSource(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            if (Boolean.TRUE.equals(sMusicSent.get())) return;
        }
    } finally {
        sFallbackMode.set(Boolean.FALSE);
    }
    if (!Boolean.TRUE.equals(sMusicSent.get())) {
        sendFinalSearchFailure(qun, msgId);
    }
}

private boolean dispatchSourceWithFallback(String qun, String title, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    if (!getBoolean(AUTO_FALLBACK_ENABLED_KEY, true)) {
        return dispatchSingleSource(qun, title, msgId, senderWxid, sourceKey, tempSinger);
    }
    sFallbackMode.set(Boolean.TRUE);
    try {
        if (dispatchSingleSource(qun, title, msgId, senderWxid, sourceKey, tempSinger)) return true;
        for (int i = 0; i < SOURCES.length; i++) {
            String fallbackKey = SOURCES[i];
            if (fallbackKey.equals(sourceKey)) continue;
            if (!isSourceEnabledForFallback(fallbackKey)) continue;
            if (dispatchSingleSource(qun, title, msgId, senderWxid, fallbackKey, tempSinger)) return true;
        }
        return false;
    } finally {
        sFallbackMode.set(Boolean.FALSE);
    }
}

private boolean dispatchSingleSource(String qun, String title, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    if (Boolean.TRUE.equals(sMusicSent.get())) return true;
    switch (sourceKey) {
        case "qq":
            if (!tryConfiguredApi(qun, title, msgId, senderWxid, sourceKey, tempSinger))
                GetQQMusic(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            break;
        case "netease":
            if (!tryConfiguredApi(qun, title, msgId, senderWxid, sourceKey, tempSinger))
                GetNeteaseMusic(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            break;
        case "kugou":
            if (!tryConfiguredApi(qun, title, msgId, senderWxid, sourceKey, tempSinger))
                GetKGMusic(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            break;
        case "kuwo":
            if (!tryConfiguredApi(qun, title, msgId, senderWxid, sourceKey, tempSinger))
                SearchKWMusic(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            break;
        case "soda":
            if (!tryConfiguredApi(qun, title, msgId, senderWxid, sourceKey, tempSinger))
                GetSodaMusic(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            break;
        case "migu":
            if (!tryConfiguredApi(qun, title, msgId, senderWxid, sourceKey, tempSinger))
                GetMGMusic(qun, title, msgId, senderWxid, sourceKey, tempSinger);
            break;
    }
    return Boolean.TRUE.equals(sMusicSent.get()) || Boolean.TRUE.equals(sVoiceSent.get());
}

private boolean isSourceEnabledForGeneric(String sourceKey) {
    return getBoolean(sourceKey + "_switch", true) && getBoolean("multi_" + sourceKey + "_enabled", sourceKey.equals("netease"));
}

private boolean isSourceEnabledForFallback(String sourceKey) {
    return getBoolean(AUTO_FALLBACK_ENABLED_KEY, true) ? true : getBoolean(sourceKey + "_switch", true);
}

private void sendFinalSearchFailure(String qun, long msgId) {
    String lastError = String.valueOf(sFallbackLastError.get());
    if (lastError == null || lastError.trim().isEmpty() || "null".equalsIgnoreCase(lastError)) {
        lastError = Boolean.TRUE.equals(sVoiceMode.get()) ? "未搜到可发送语音的歌曲" : "未搜到";
    }
    if (Boolean.TRUE.equals(sVoiceMode.get())) {
        sVoiceLastError.set(lastError);
        return;
    }
    sendReplyMsgNow(qun, msgId, lastError);
}

private void showMusicSettingDialog(final Runnable onBack) {
    try {
        ScrollView scrollView = new ScrollView(getTopActivity());
        LinearLayout rootLayout = new LinearLayout(getTopActivity());
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding(24, 24, 24, 24);
        rootLayout.setBackgroundColor(Color.parseColor("#FAFBF9"));
        scrollView.addView(rootLayout);

        LinearLayout globalCard = createCardLayout();
        globalCard.addView(createSectionTitle("发送设置"));

        addSwitchToLayout(globalCard, "拦截点歌指令", SELF_ONCLICK_ENABLED_KEY, null);
        addSwitchToLayout(globalCard, "平台失效时自动切换平台", AUTO_FALLBACK_ENABLED_KEY, "当前平台无结果或失效时，后台自动尝试其他平台兜底");

        TextView cardCmdTitle = createSectionTitle("卡片点歌指令");
        cardCmdTitle.setPadding(0, 16, 0, 0);
        globalCard.addView(cardCmdTitle);

        final EditText cardCmdEditText = createStyledEditText("多个指令用逗号分隔", getString(CARD_COMMANDS_KEY, DEFAULT_CARD_COMMANDS));
        cardCmdEditText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                putString(CARD_COMMANDS_KEY, s.toString().trim());
            }
        });
        globalCard.addView(cardCmdEditText);

        TextView voiceCmdTitle = createSectionTitle("语音点歌指令");
        voiceCmdTitle.setPadding(0, 16, 0, 0);
        globalCard.addView(voiceCmdTitle);

        final EditText voiceCmdEditText = createStyledEditText("多个指令用逗号分隔", getString(VOICE_COMMANDS_KEY, DEFAULT_VOICE_COMMANDS));
        voiceCmdEditText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                putString(VOICE_COMMANDS_KEY, s.toString().trim());
            }
        });
        globalCard.addView(voiceCmdEditText);

        TextView singerTitle = createSectionTitle("Singer");
        singerTitle.setPadding(0, 16, 0, 0);
        globalCard.addView(singerTitle);

        String currentSinger = getString(CUSTOM_SINGER_KEY, "");
        final EditText customSingerEditText = createStyledEditText("留空则禁用", currentSinger);

        customSingerEditText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                String value = s.toString().trim();
                putString(CUSTOM_SINGER_KEY, value);
            }
        });
        globalCard.addView(customSingerEditText);

        TextView suffixTitle = createSectionTitle("昵称歌手后缀");
        suffixTitle.setPadding(0, 16, 0, 0);
        globalCard.addView(suffixTitle);

        final EditText nicknameSuffixEditText = createStyledEditText("例如：点的歌 / 推荐", getString(NICKNAME_SUFFIX_KEY, ""));
        nicknameSuffixEditText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                putString(NICKNAME_SUFFIX_KEY, s.toString().trim());
            }
        });
        globalCard.addView(nicknameSuffixEditText);

        TextView qqUinTitle = createSectionTitle("QQ音乐UIN");
        qqUinTitle.setPadding(0, 16, 0, 0);
        globalCard.addView(qqUinTitle);

        globalCard.addView(createPromptText("用于替换 QQ 音乐请求账号，留空时自动恢复默认值。"));

        final EditText qqUinEditText = createStyledEditText("请输入替换用 QQ uin", getQQMusicUin());
        qqUinEditText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                String value = s.toString().trim();
                putString(QQ_UIN_KEY, value.isEmpty() ? DEFAULT_QQ_UIN : value);
            }
        });
        globalCard.addView(qqUinEditText);

        Button resetQqUinButton = new Button(getTopActivity());
        resetQqUinButton.setText("恢复默认QQ音乐UIN");
        styleUtilityButton(resetQqUinButton);
        resetQqUinButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                putString(QQ_UIN_KEY, DEFAULT_QQ_UIN);
                qqUinEditText.setText(DEFAULT_QQ_UIN);
                qqUinEditText.setSelection(DEFAULT_QQ_UIN.length());
            }
        });
        globalCard.addView(resetQqUinButton);

        rootLayout.addView(globalCard);

        LinearLayout sourceConfigCard = createCardLayout();
        sourceConfigCard.addView(createSectionTitle("音源设置"));
        sourceConfigCard.addView(createPromptText("右上角方框为【总开关】，关闭后该音源将完全失效。"));

        for (int i = 0; i < SOURCES.length; i += 2) {
            LinearLayout row = new LinearLayout(getTopActivity());
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowParams.setMargins(0, 0, 0, 16);
            row.setLayoutParams(rowParams);

            View leftItem = createSourceBlock(SOURCES[i], SOURCE_NAMES[i]);
            LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            leftParams.setMargins(0, 0, 8, 0);
            leftItem.setLayoutParams(leftParams);
            row.addView(leftItem);

            if (i + 1 < SOURCES.length) {
                View rightItem = createSourceBlock(SOURCES[i+1], SOURCE_NAMES[i+1]);
                LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                rightParams.setMargins(8, 0, 0, 0);
                rightItem.setLayoutParams(rightParams);
                row.addView(rightItem);
            } else {
                View dummy = new View(getTopActivity());
                LinearLayout.LayoutParams dummyParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                dummy.setLayoutParams(dummyParams);
                row.addView(dummy);
            }

            sourceConfigCard.addView(row);
        }

        rootLayout.addView(sourceConfigCard);

        final AlertDialog dialog = dg_buildCommonAlertDialog(getTopActivity(), "点歌设置", scrollView, null, null, "❌ 关闭", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
            }
        }, null, null);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) {
                if (onBack != null) { try { onBack.run(); } catch (Throwable e) { } }
            }
        });

        dialog.show();

    } catch (Exception e) {
    }
}

private View createSourceBlock(final String sourceKey, final String sourceName) {
    LinearLayout block = new LinearLayout(getTopActivity());
    block.setOrientation(LinearLayout.VERTICAL);
    block.setPadding(16, 12, 16, 16);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.parseColor("#F5F7FA"));
    bg.setCornerRadius(16);
    block.setBackground(bg);

    LinearLayout header = new LinearLayout(getTopActivity());
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(0, 0, 0, 8);

    TextView titleTv = new TextView(getTopActivity());
    titleTv.setText(sourceName);
    titleTv.setTextSize(13);
    titleTv.setTextColor(Color.parseColor("#333333"));
    titleTv.getPaint().setFakeBoldText(true);
    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    titleTv.setLayoutParams(titleParams);
    header.addView(titleTv);

    final String masterKey = sourceKey + "_switch";
    boolean isMasterEnabled = getBoolean(masterKey, true);

    final CheckBox masterSwitch = new CheckBox(getTopActivity());
    masterSwitch.setChecked(isMasterEnabled);
    masterSwitch.setText("");
    masterSwitch.setScaleX(0.9f);
    masterSwitch.setScaleY(0.9f);

    masterSwitch.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            putBoolean(masterKey, masterSwitch.isChecked());
        }
    });

    LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    switchParams.setMargins(0, 0, 4, 0);
    masterSwitch.setLayoutParams(switchParams);

    header.addView(masterSwitch);
    block.addView(header);

    View line = new View(getTopActivity());
    line.setBackgroundColor(Color.parseColor("#E0E0E0"));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1);
    lp.setMargins(0, 4, 0, 8);
    line.setLayoutParams(lp);
    block.addView(line);

    boolean defEnabled = sourceKey.equals("netease");
    addMicroSwitch(block, "并行发送", "multi_" + sourceKey + "_enabled", defEnabled);
    addMicroSwitch(block, "头像封面", "multi_" + sourceKey + "_avatar", false);
    addMicroSwitch(block, "昵称歌手", "multi_" + sourceKey + "_nickname", false);

    final Button apiReplaceBtn = new Button(getTopActivity());
    String customName = getString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, "");
    boolean hasCustomApi = !getString(API_URL_KEY_PREFIX + sourceKey, "").isEmpty();
    apiReplaceBtn.setText(hasCustomApi ? "⚙ " + (customName.isEmpty() ? sourceName : customName) + " (已替换)" : "⚙ 替换" + sourceName + "接口");
    apiReplaceBtn.setTextSize(11);
    apiReplaceBtn.setTextColor(Color.parseColor("#4A90E2"));
    apiReplaceBtn.setPadding(0, 10, 0, 10);
    GradientDrawable btnBg = new GradientDrawable();
    btnBg.setCornerRadius(12);
    btnBg.setStroke(1, Color.parseColor("#BBD7E6"));
    btnBg.setColor(Color.TRANSPARENT);
    apiReplaceBtn.setBackground(btnBg);
    apiReplaceBtn.setAllCaps(false);
    LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    btnParams.setMargins(0, 10, 0, 0);
    apiReplaceBtn.setLayoutParams(btnParams);
    apiReplaceBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            showApiReplaceDialog(sourceKey, sourceName, apiReplaceBtn);
        }
    });
    block.addView(apiReplaceBtn);

    return block;
}

private void addMicroSwitch(LinearLayout parent, String title, final String key, boolean defValue) {
    LinearLayout row = new LinearLayout(getTopActivity());
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(8, 4, 0, 4);

    boolean isCheckedVal = getBoolean(key, defValue); // 修复了与新版本关键字 val 的冲突
    final CheckBox checkBox = new CheckBox(getTopActivity());
    checkBox.setChecked(isCheckedVal);
    checkBox.setScaleX(0.85f);
    checkBox.setScaleY(0.85f);
    LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    checkBox.setLayoutParams(checkParams);

    TextView label = new TextView(getTopActivity());
    label.setText(title);
    label.setTextSize(12);
    label.setTextColor(Color.parseColor("#555555"));

    View.OnClickListener listener = new View.OnClickListener() {
        public void onClick(View v) {
            if (v != checkBox) checkBox.setChecked(!checkBox.isChecked());
            putBoolean(key, checkBox.isChecked());
        }
    };
    row.setOnClickListener(listener);
    checkBox.setOnClickListener(listener);

    row.addView(checkBox);
    row.addView(label);
    parent.addView(row);
}

private void addSwitchToLayout(LinearLayout parent, String title, final String key, String desc) {
    boolean isEnabled = getBoolean(key, false);
    LinearLayout switchRow = createSwitchRow(getTopActivity(), title, isEnabled, null);
    switchRow.setPadding(16, 16, 16, 16);

    final CheckBox checkBox = (CheckBox) switchRow.getChildAt(1);
    View.OnClickListener listener = new View.OnClickListener() {
        public void onClick(View v) {
            if (v != checkBox) {
                checkBox.setChecked(!checkBox.isChecked());
            }
            putBoolean(key, checkBox.isChecked());
        }
    };
    switchRow.setOnClickListener(listener);
    checkBox.setOnClickListener(listener);

    parent.addView(switchRow);
    if (desc != null) {
        TextView tv = createPromptText(desc);
        tv.setPadding(16, 0, 16, 16);
        parent.addView(tv);
    }
}

private void showMusicScopeDialog(final boolean isFriend) {
    String title = isFriend ? "👤 好友点歌开关" : "🏠 群聊点歌开关";
    String loadingMsg = isFriend ? "正在加载好友列表..." : "正在加载群聊列表...";

    dg_showLoadingDialog(title, loadingMsg, new Runnable() {
        public void run() {
            if (isFriend) {
                if (dgSCachedFriendList == null) dgSCachedFriendList = getFriendList();
            } else {
                if (dgSCachedGroupList == null) dgSCachedGroupList = getGroupList();
            }

            new Handler(Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    List rawList = isFriend ? dgSCachedFriendList : dgSCachedGroupList;
                    if (rawList == null || rawList.isEmpty()) return;

                    List names = new ArrayList();
                    List ids = new ArrayList();
                    final Set<String> enabledIds = new HashSet<String>();

                    for (int i = 0; i < rawList.size(); i++) {
                        String name = "";
                        String id = "";
                        if (isFriend) {
                            Object info = rawList.get(i);
                            String nickname = TextUtils.isEmpty(info.getNickname()) ? "未知昵称" : info.getNickname();
                            String remark = info.getRemark();
                            name = !TextUtils.isEmpty(remark) ? remark + " (" + nickname + ")" : nickname;
                            id = info.getWxid();
                        } else {
                            Object info = rawList.get(i);
                            String roomName = safeInvokeText(info, new String[] {"getName", "getNickname", "getNickName"}, "未知群聊");
                            String roomRemark = safeInvokeText(info, new String[] {"getRemark", "getDisplayName", "getRoomRemark"}, "");
                            name = !TextUtils.isEmpty(roomRemark) ? roomRemark + " (" + roomName + ")" : roomName;
                            id = info.getRoomId();
                        }
                        names.add((isFriend ? "👤 " : "🏠 ") + name + "\nID: " + id);
                        ids.add(id);
                        if (dgGetInt(id, "开关", 0) == 1) enabledIds.add(id);
                    }

                    dg_showMultiSelectDialog("✨ " + title + " ✨", names, ids, enabledIds, "🔍 搜索...", new Runnable() {
                        public void run() {
                            for (int i=0; i< ids.size(); i++) {
                                String currentId = (String) ids.get(i);
                                int newState = enabledIds.contains(currentId) ? 1 : 0;
                                int oldState = dgGetInt(currentId, "开关", 0);
                                if (newState != oldState) dgPutInt(currentId, "开关", newState);
                            }
                        }
                    }, null);
                }
            });
        }
    });
}

private LinearLayout createSwitchRow(Context context, String labelText, boolean isChecked, View.OnClickListener listener) {
    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(16, 16, 16, 16);
    TextView label = new TextView(context);
    label.setText(labelText);
    label.setTextSize(14);
    label.setTextColor(Color.parseColor("#333333"));
    LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    label.setLayoutParams(labelParams);
    CheckBox checkBox = new CheckBox(context);
    checkBox.setChecked(isChecked);
    LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    checkParams.setMargins(16, 0, 0, 0);
    checkBox.setLayoutParams(checkParams);
    row.addView(label);
    row.addView(checkBox);
    return row;
}

private String safeInvokeText(Object target, String[] methodNames, String defValue) {
    if (target == null || methodNames == null) return defValue;
    for (int i = 0; i < methodNames.length; i++) {
        try {
            Object value = target.getClass().getMethod(methodNames[i]).invoke(target);
            if (value != null) {
                String text = String.valueOf(value).trim();
                if (!TextUtils.isEmpty(text) && !"null".equalsIgnoreCase(text)) return text;
            }
        } catch (Exception ignored) {}
    }
    return defValue;
}

private LinearLayout createCardLayout() {
    LinearLayout layout = new LinearLayout(getTopActivity());
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(32, 32, 32, 32);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    params.setMargins(0, 16, 0, 16);
    layout.setLayoutParams(params);
    GradientDrawable shape = new GradientDrawable();
    shape.setCornerRadius(32);
    shape.setColor(Color.parseColor("#FFFFFF"));
    layout.setBackground(shape);
    try { layout.setElevation(8); } catch (Exception e) {}
    return layout;
}

private TextView createSectionTitle(String text) {
    TextView textView = new TextView(getTopActivity());
    textView.setText(text);
    textView.setTextSize(16);
    textView.setTextColor(Color.parseColor("#333333"));
    try { textView.getPaint().setFakeBoldText(true); } catch (Exception e) {}
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    params.setMargins(0, 0, 0, 24);
    textView.setLayoutParams(params);
    return textView;
}

private void styleUtilityButton(Button button) {
    button.setTextColor(Color.parseColor("#4A90E2"));
    GradientDrawable shape = new GradientDrawable();
    shape.setCornerRadius(20);
    shape.setStroke(3, Color.parseColor("#BBD7E6"));
    shape.setColor(Color.TRANSPARENT);
    button.setBackground(shape);
    button.setAllCaps(false);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    params.setMargins(0, 16, 0, 8);
    button.setLayoutParams(params);
}

private TextView createPromptText(String text) {
    TextView tv = new TextView(getTopActivity());
    tv.setText(text);
    tv.setTextSize(12);
    tv.setTextColor(Color.parseColor("#666666"));
    tv.setPadding(0, 0, 0, 16);
    return tv;
}

private EditText createStyledEditText(String hint, String initialText) {
    EditText editText = new EditText(getTopActivity());
    editText.setHint(hint);
    editText.setText(initialText);
    editText.setPadding(32, 28, 32, 28);
    editText.setTextSize(14);
    editText.setTextColor(Color.parseColor("#555555"));
    editText.setHintTextColor(Color.parseColor("#999999"));
    GradientDrawable shape = new GradientDrawable();
    shape.setCornerRadius(24);
    shape.setColor(Color.parseColor("#F8F9FA"));
    shape.setStroke(2, Color.parseColor("#E6E9EE"));
    editText.setBackground(shape);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    params.setMargins(0, 8, 0, 16);
    editText.setLayoutParams(params);
    return editText;
}

private String getQQMusicUin() {
    String value = getString(QQ_UIN_KEY, DEFAULT_QQ_UIN);
    if (value == null) return DEFAULT_QQ_UIN;
    value = value.trim();
    return value.isEmpty() ? DEFAULT_QQ_UIN : value;
}

private void dg_styleDialogButtons(AlertDialog dialog) {
    Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
    if (positiveButton != null) {
        positiveButton.setTextColor(Color.WHITE);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(20);
        shape.setColor(Color.parseColor("#70A1B8"));
        positiveButton.setBackground(shape);
        positiveButton.setAllCaps(false);
    }
    Button negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
    if (negativeButton != null) {
        negativeButton.setTextColor(Color.parseColor("#333333"));
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(20);
        shape.setColor(Color.parseColor("#F1F3F5"));
        negativeButton.setBackground(shape);
        negativeButton.setAllCaps(false);
    }
    Button neutralButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
    if (neutralButton != null) {
        neutralButton.setTextColor(Color.parseColor("#4A90E2"));
        neutralButton.setBackgroundColor(Color.TRANSPARENT);
        neutralButton.setAllCaps(false);
    }
}

private AlertDialog dg_buildCommonAlertDialog(Context context, String title, View view, String positiveBtnText, DialogInterface.OnClickListener positiveListener, String negativeBtnText, DialogInterface.OnClickListener negativeListener, String neutralBtnText, DialogInterface.OnClickListener neutralListener) {
    AlertDialog.Builder builder = new AlertDialog.Builder(context);
    builder.setTitle(title);
    builder.setView(view);
    if (positiveBtnText != null) builder.setPositiveButton(positiveBtnText, positiveListener);
    if (negativeBtnText != null) builder.setNegativeButton(negativeBtnText, negativeListener);
    if (neutralBtnText != null) builder.setNeutralButton(neutralBtnText, neutralListener);
    final AlertDialog dialog = builder.create();
    dialog.setOnShowListener(new DialogInterface.OnShowListener() {
        public void onShow(DialogInterface d) {
            dg_setupUnifiedDialog(dialog);
        }
    });
    return dialog;
}

private void dg_setupUnifiedDialog(AlertDialog dialog) {
    GradientDrawable dialogBg = new GradientDrawable();
    dialogBg.setCornerRadius(48);
    dialogBg.setColor(Color.parseColor("#FAFBF9"));
    dialog.getWindow().setBackgroundDrawable(dialogBg);
    dg_styleDialogButtons(dialog);
    try {
        if (dialog.getWindow() != null) {
            int w = getTopActivity().getResources().getDisplayMetrics().widthPixels;
            dialog.getWindow().setLayout((int) (w * 0.85), -2);
        }
    } catch (Throwable e) { }
}

private int dpToPx(int dp) {
    return (int) (getTopActivity().getResources().getDisplayMetrics().density * dp);
}

private void setupListViewTouchForScroll(ListView listView) {
    listView.setOnTouchListener(new View.OnTouchListener() {
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN: v.getParent().requestDisallowInterceptTouchEvent(true); break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: v.getParent().requestDisallowInterceptTouchEvent(false); break;
            }
            return false;
        }
    });
}

private void adjustListViewHeight(ListView listView, int itemCount) {
    if (itemCount <= 0) {
        listView.getLayoutParams().height = dpToPx(50);
    } else {
        int itemHeight = dpToPx(50);
        int calculatedHeight = Math.min(itemCount * itemHeight, dpToPx(300));
        listView.getLayoutParams().height = calculatedHeight;
    }
    listView.requestLayout();
}

private boolean shouldSelectAll(List currentFilteredIds, Set selectedIds) {
    int selectableCount = currentFilteredIds.size();
    int checkedCount = 0;
    for (int i = 0; i < selectableCount; i++) {
        if (selectedIds.contains(currentFilteredIds.get(i))) checkedCount++;
    }
    return selectableCount > 0 && checkedCount < selectableCount;
}

private void updateSelectAllButton(AlertDialog dialog, List currentFilteredIds, Set selectedIds) {
    if (dialog == null) return;
    Button neutralButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
    if (neutralButton != null) {
        if (shouldSelectAll(currentFilteredIds, selectedIds)) neutralButton.setText("全选");
        else neutralButton.setText("取消全选");
    }
}

private void dg_showMultiSelectDialog(String title, List allItems, List idList, Set selectedIds, String searchHint, final Runnable onConfirm, final Runnable updateList) {
    try {
        final Set tempSelected = new HashSet(selectedIds);
        ScrollView scrollView = new ScrollView(getTopActivity());
        LinearLayout mainLayout = new LinearLayout(getTopActivity());
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(24, 24, 24, 24);
        mainLayout.setBackgroundColor(Color.parseColor("#FAFBF9"));
        scrollView.addView(mainLayout);
        final EditText searchEditText = createStyledEditText(searchHint, "");
        searchEditText.setSingleLine(true);
        mainLayout.addView(searchEditText);
        final ListView listView = new ListView(getTopActivity());
        setupListViewTouchForScroll(listView);
        listView.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(50));
        listView.setLayoutParams(listParams);
        mainLayout.addView(listView);
        final List currentFilteredIds = new ArrayList();
        final List currentFilteredNames = new ArrayList();
        final Runnable updateListRunnable = new Runnable() {
            public void run() {
                String searchText = searchEditText.getText().toString().toLowerCase();
                currentFilteredIds.clear();
                currentFilteredNames.clear();
                for (int i = 0; i < allItems.size(); i++) {
                    String id = (String) idList.get(i);
                    String name = (String) allItems.get(i);
                    if (searchText.isEmpty() || name.toLowerCase().contains(searchText) || id.toLowerCase().contains(searchText)) {
                        currentFilteredIds.add(id);
                        currentFilteredNames.add(name);
                    }
                }
                ArrayAdapter adapter = new ArrayAdapter(getTopActivity(), android.R.layout.simple_list_item_multiple_choice, currentFilteredNames);
                listView.setAdapter(adapter);
                listView.clearChoices();
                for (int j = 0; j < currentFilteredIds.size(); j++) {
                    listView.setItemChecked(j, tempSelected.contains(currentFilteredIds.get(j)));
                }
                adjustListViewHeight(listView, currentFilteredIds.size());
                if (updateList != null) updateList.run();
                final AlertDialog currentDialog = (AlertDialog) searchEditText.getTag();
                if (currentDialog != null) updateSelectAllButton(currentDialog, currentFilteredIds, tempSelected);
            }
        };
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                String selected = (String) currentFilteredIds.get(pos);
                if (listView.isItemChecked(pos)) tempSelected.add(selected);
                else tempSelected.remove(selected);
                if (updateList != null) updateList.run();
                final AlertDialog currentDialog = (AlertDialog) searchEditText.getTag();
                if (currentDialog != null) updateSelectAllButton(currentDialog, currentFilteredIds, tempSelected);
            }
        });
        final Handler searchHandler = new Handler(Looper.getMainLooper());
        final Runnable searchRunnable = new Runnable() {
            public void run() { updateListRunnable.run(); }
        };
        searchEditText.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { if (searchRunnable != null) searchHandler.removeCallbacks(searchRunnable); }
            public void afterTextChanged(Editable s) { searchHandler.postDelayed(searchRunnable, 300); }
        });

        final DialogInterface.OnClickListener fullSelectListener = new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                boolean shouldSelectAll = shouldSelectAll(currentFilteredIds, tempSelected);
                for (int i = 0; i < currentFilteredIds.size(); i++) {
                    if (shouldSelectAll) tempSelected.add(currentFilteredIds.get(i));
                    else tempSelected.remove(currentFilteredIds.get(i));
                    listView.setItemChecked(i, shouldSelectAll);
                }
                listView.getAdapter().notifyDataSetChanged();
                listView.requestLayout();
                updateSelectAllButton((AlertDialog) dialog, currentFilteredIds, tempSelected);
            }
        };

        final AlertDialog dialog = dg_buildCommonAlertDialog(getTopActivity(), title, scrollView, "✅ 保存设置", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                selectedIds.clear();
                selectedIds.addAll(tempSelected);
                if (onConfirm != null) onConfirm.run();
                dialog.dismiss();
            }
        }, "❌ 取消", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) { dialog.dismiss(); }
        }, "全选", fullSelectListener);
        searchEditText.setTag(dialog);

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface dialogInterface) {
                dg_setupUnifiedDialog((AlertDialog) dialogInterface);
                Button neutralBtn = ((AlertDialog) dialogInterface).getButton(AlertDialog.BUTTON_NEUTRAL);
                if (neutralBtn != null) {
                    neutralBtn.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { fullSelectListener.onClick(dialog, AlertDialog.BUTTON_NEUTRAL); }
                    });
                }
            }
        });
        dialog.show();
        updateListRunnable.run();
    } catch (Exception e) {}
}

private void dg_showLoadingDialog(String title, String message, final Runnable dataLoadTask) {
    LinearLayout initialLayout = new LinearLayout(getTopActivity());
    initialLayout.setOrientation(LinearLayout.HORIZONTAL);
    initialLayout.setPadding(50, 50, 50, 50);
    initialLayout.setGravity(Gravity.CENTER_VERTICAL);
    ProgressBar progressBar = new ProgressBar(getTopActivity());
    initialLayout.addView(progressBar);
    TextView loadingText = new TextView(getTopActivity());
    loadingText.setText(message);
    loadingText.setPadding(20, 0, 0, 0);
    initialLayout.addView(loadingText);
    final AlertDialog loadingDialog = dg_buildCommonAlertDialog(getTopActivity(), title, initialLayout, null, null, "❌ 取消", new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface d, int w) { d.dismiss(); }
    }, null, null);
    loadingDialog.setCancelable(false);
    loadingDialog.show();
    new Thread(new Runnable() {
        public void run() {
            try { dataLoadTask.run(); }
            finally { new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() { loadingDialog.dismiss(); } }); }
        }
    }).start();
}


public void SearchKWMusic(String qun, String song, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    try {
        Map<String, String> header = new HashMap<String, String>();
        header.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36");
        String searchUrl = "http://www.kuwo.cn/search/searchMusicBykeyWord?vipver=1&client=kt&ft=music&cluster=0&strategy=2012&encoding=utf8&rformat=json&mobi=1&issubtitle=1&show_copyright_off=1&pn=0&rn=1&all=" + URLEncoder.encode(song, "UTF-8");
        String searchResp = get(searchUrl, header);
        if (searchResp == null || searchResp.isEmpty()) {
            dg_sendReplyMsg(qun, msgId, "未搜到");
            return;
        }
        JSONObject searchObj = new JSONObject(searchResp);
        JSONArray abslist = searchObj.optJSONArray("abslist");
        if (abslist == null || abslist.length() == 0) {
            dg_sendReplyMsg(qun, msgId, "未搜到");
            return;
        }
        JSONObject firstSong = abslist.getJSONObject(0);
        String id = firstSong.optString("MUSICRID").replace("MUSIC_", "");
        String name = firstSong.optString("SONGNAME");
        if (name.isEmpty()) name = firstSong.optString("name");
        String singer = firstSong.optString("ARTIST");
        if (singer.isEmpty()) singer = firstSong.optString("artist");
        String pic = firstSong.optString("hts_MVPIC");
        if (pic.isEmpty()) pic = firstSong.optString("albumpic");
        String finalUrl = "";
        String finalLyric = "";
        try {
            String resp = get("http://music.nxinxz.com/kw.php?id=" + id + "&level=standard&type=json", header);
            if (resp != null && !resp.isEmpty()) {
                JSONObject obj = new JSONObject(resp);
                if (obj.has("data")) {
                    JSONObject dataObj = obj.optJSONObject("data");
                    if (dataObj != null) {
                        String u = dataObj.optString("url");
                        if (u != null && u.startsWith("http")) {
                            finalUrl = u;
                            finalLyric = dataObj.optString("lyric");
                        }
                    }
                }
            }
        } catch (Exception e) {}
        if (finalUrl.isEmpty()) {
            try {
                String resp = get("https://musicapi.haitangw.net/music/kw.php?id=" + id + "&level=standard&type=json", header);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    if (obj.has("data")) {
                        JSONObject dataObj = obj.optJSONObject("data");
                        if (dataObj != null) {
                            String u = dataObj.optString("url");
                            if (u != null && u.startsWith("http")) {
                                finalUrl = u;
                                finalLyric = dataObj.optString("lyric");
                            }
                        }
                    }
                }
            } catch (Exception e) {}
        }
        if (finalUrl.isEmpty()) {
            try {
                String resp = get("https://kw-api.cenguigui.cn/?id=" + id + "&type=song&level=standard&format=json", header);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    if (obj.has("data")) {
                        JSONObject dataObj = obj.optJSONObject("data");
                        if (dataObj != null) {
                            String u = dataObj.optString("url");
                            if (u != null && u.startsWith("http")) {
                                finalUrl = u;
                                finalLyric = dataObj.optString("lyric");
                            }
                        }
                    }
                }
            } catch (Exception e) {}
        }
        if (finalLyric == null || finalLyric.isEmpty() || "null".equalsIgnoreCase(finalLyric)) {
            try {
                String lrcUrl = "http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=" + id;
                Map<String, String> lrcHeader = new HashMap<String, String>();
                lrcHeader.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                lrcHeader.put("Referer", "http://m.kuwo.cn/");
                String lrcResp = get(lrcUrl, lrcHeader);
                if (lrcResp != null && !lrcResp.isEmpty()) {
                    JSONObject lrcObj = new JSONObject(lrcResp);
                    if (lrcObj.optInt("status") == 200) {
                        JSONObject dataObj = lrcObj.optJSONObject("data");
                        if (dataObj != null) {
                            JSONArray lrcList = dataObj.optJSONArray("lrclist");
                            if (lrcList != null && lrcList.length() > 0) {
                                StringBuilder sb = new StringBuilder();
                                for (int i = 0; i < lrcList.length(); i++) {
                                    JSONObject line = lrcList.getJSONObject(i);
                                    int timeMs = (int) (line.optDouble("time") * 1000);
                                    int m = timeMs / 60000;
                                    int s = (timeMs % 60000) / 1000;
                                    int ms = (timeMs % 1000) / 10;
                                    sb.append(String.format("[%02d:%02d.%02d]", m, s, ms)).append(line.optString("lineLyric")).append("\n");
                                }
                                finalLyric = sb.toString();
                            }
                        }
                    }
                }
            } catch (Exception e) {}
        }
        if (finalUrl.isEmpty()) {
            dg_sendReplyMsg(qun, msgId, "播放链接获取失败，可能无版权或属于VIP专享歌曲。");
            return;
        }
        dg_sendProcessedMusicMsg(qun, name, singer, finalUrl, finalLyric, pic, msgId, senderWxid, sourceKey, tempSinger);
    } catch (Exception e) {
        dg_sendReplyMsg(qun, msgId, "处理时:" + e);
    }
}

public void GetSodaMusic(String qun, String song, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    try {
        Map<String, String> header = new HashMap<String, String>();
        header.put("User-Agent", "LunaPC/3.0.0(290101097)");
        header.put("X-Helios", "SicAACJWDNiSHEX4DSBVXo3+TNXAHXt9Af6CkPaMTmSX1Jcg");
        header.put("X-Medusa", "GBR+aez8IZPMw6JSzT62GUzbH3GODwMBg7ZESAAAAQk/GduVkAZWRUCTX0SGSLVDDQ/gYOFKM/adGsI29F3FyR/OAoj+AK7fOY1Pe1po0w3w850g3Y0xvZOEl35RaWIynTM+dvmKmsQLoBG2LPT9eoaLqF8pi6MjvRdIJK8PMnnwDYrreh4OQ85zqzZdCFytOf6cXPH4NImgdUgBceuFfUtCN8ZdI3bRTDD28J8OxDK8vsWjdzimSPNTIe6C2EKel/U+PcqXfkbs/ZWCvHyxmqgrLfu5tHAtnXuEbQf6J53G8I6wdY8JQ5wm8+7o37XUiWC8FCB6y+09/aB9q4LTwNEMOlv50fAQg/bT9RgB6+7jF+7RXZyIuNkXAuJb2uZeBSzfJVvw6VITls5AFSOdNu376GqKGm4T6M8V9HzT2L8cW8smYgNG6HJPjd3iVVcv8fjeJeAGolEPMBbBvbAjJCSQAOY6jo/RGbRvOUsDyZgJ6fEp8ncjXIcK6Nw1GSPOv7AXWILqyt5sBpFDvPlpJTqih5TWbmWSEBc52+OPX2DJKknmz4qBPrRdJ7QvtxA5nrLDBjc3doDJa2iv1FE/7nUQoGJ5njCFw2BYfT9LE3kxDVUtWzmYLtxzkFGpuhGdAuRYSSC2LiCgbGcaqIkDrUpa2yaVZNimFJi3s08+OCUllT5aQQIh/mv02EEXGXi1IV7UCWqTNEdzjZrat6P2rNQbG0DYXvj3sbTJX8+7mS/c6LD5sWZ4UjKiVo4PMRknYHv3syjwX4VuvF49u/+fHYWtv72Y+buTO0iuGDxIiOk6kNElV895F40J6WpZ59nPpg7Qum8ndQHko5xqtdAXIB/l//3/v+/3//8AAA==");

        String searchUrl = "https://api.qishui.com/luna/pc/search/track?aid=386088&app_name=luna_pc&device_platform=windows&cursor=0&q=" + URLEncoder.encode(song, "UTF-8");
        String searchResp = get(searchUrl, header);
        if (searchResp == null || searchResp.isEmpty()) { dg_sendReplyMsg(qun, msgId, "未搜到"); return; }
        JSONObject searchJson = new JSONObject(searchResp);
        JSONArray groupArr = searchJson.optJSONArray("result_groups");
        if (groupArr == null || groupArr.length() == 0) { dg_sendReplyMsg(qun, msgId, "未搜到"); return; }
        JSONArray dataArr = groupArr.getJSONObject(0).optJSONArray("data");
        if (dataArr == null || dataArr.length() == 0) { dg_sendReplyMsg(qun, msgId, "未搜到"); return; }

        JSONObject trackWrapper = dataArr.getJSONObject(0);
        JSONObject trackObj = trackWrapper.optJSONObject("entity").optJSONObject("track");
        if (trackObj == null) { dg_sendReplyMsg(qun, msgId, "未搜到"); return; }

        String songId = trackObj.optString("id");
        String name = trackObj.optString("name");

        StringBuilder singerBuilder = new StringBuilder();
        JSONArray artists = trackObj.optJSONArray("artists");
        if (artists != null) {
            for (int i = 0; i < artists.length(); i++) {
                if (i > 0) singerBuilder.append(", ");
                singerBuilder.append(artists.getJSONObject(i).optString("name"));
            }
        }
        String singer = singerBuilder.toString();

        String pic = "";
        try {
            JSONArray urls = trackObj.optJSONObject("album").optJSONObject("url_cover").optJSONArray("urls");
            if (urls != null && urls.length() > 0) {
                pic = urls.optString(0);
            }
        } catch (Exception e) {}

        String url = "";
        String lyric = "";
        try {
            Map<String, String> appHeader = new HashMap<String, String>();
            appHeader.put("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1");
            String detailUrl = "https://music.douyin.com/qishui/share/track?track_id=" + songId;
            String detailResp = get(detailUrl, appHeader);

            java.util.regex.Matcher m = java.util.regex.Pattern.compile("_ROUTER_DATA\\s*=\\s*(\\{.*?\\});", java.util.regex.Pattern.DOTALL).matcher(detailResp);
            if (m.find()) {
                String jsonStr = m.group(1).trim();
                JSONObject routerData = new JSONObject(jsonStr);
                JSONObject audioOpt = routerData.optJSONObject("loaderData")
                        .optJSONObject("track_page")
                        .optJSONObject("audioWithLyricsOption");

                if (audioOpt != null) {
                    url = audioOpt.optString("url");
                    if (url != null) {
                        url = url.replace("\\u002F", "/").replace("%7C", "|").replace("%3D", "=");
                    }

                    JSONObject lyricsObj = audioOpt.optJSONObject("lyrics");
                    if (lyricsObj != null) {
                        JSONArray sentences = lyricsObj.optJSONArray("sentences");
                        if (sentences != null) {
                            StringBuilder lrcBuilder = new StringBuilder();
                            for (int i = 0; i < sentences.length(); i++) {
                                JSONObject sentence = sentences.getJSONObject(i);
                                int startMs = sentence.optInt("startMs", 0);
                                int mins = startMs / 60000;
                                int secs = (startMs % 60000) / 1000;
                                int ms = startMs % 1000;

                                StringBuilder lineText = new StringBuilder();
                                JSONArray words = sentence.optJSONArray("words");
                                if (words != null) {
                                    for (int j = 0; j < words.length(); j++) {
                                        lineText.append(words.getJSONObject(j).optString("text", ""));
                                    }
                                }
                                lrcBuilder.append(String.format("[%02d:%02d.%03d]", mins, secs, ms)).append(lineText.toString()).append("\n");
                            }
                            lyric = lrcBuilder.toString();
                        }
                    }
                }
            }
        } catch (Exception e) {}

        dg_sendProcessedMusicMsg(qun, name, singer, url, lyric, pic, msgId, senderWxid, sourceKey, tempSinger);
    } catch (Exception e) {
        dg_sendReplyMsg(qun, msgId, "处理时:" + e);
    }
}

public void GetMGMusic(String qun, String song, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    try {
        Map<String, String> header = new HashMap<String, String>();
        header.put("accept", "application/json, text/plain, */*");
        header.put("channel", "014X031");
        header.put("user-agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36");

        String searchUrl = "https://c.musicapp.migu.cn/v1.0/content/search_all.do?pageNo=1&pageSize=1&isCopyright=1&searchSwitch=%7B%22song%22%3A1%7D&text=" + URLEncoder.encode(song, "UTF-8");
        String searchResp = get(searchUrl, header);
        if (searchResp == null || searchResp.isEmpty()) { dg_sendReplyMsg(qun, msgId, "未搜到"); return; }
        JSONObject searchJson = new JSONObject(searchResp);
        JSONArray resultArr = searchJson.optJSONObject("songResultData").optJSONArray("result");
        if (resultArr == null || resultArr.length() == 0) { dg_sendReplyMsg(qun, msgId, "未搜到"); return; }

        JSONObject trackObj = resultArr.getJSONObject(0);
        String contentId = trackObj.optString("contentId");
        String copyrightId = trackObj.optString("copyrightId");
        if (copyrightId.isEmpty()) copyrightId = contentId;
        String name = trackObj.optString("name");
        if (name.isEmpty()) name = trackObj.optString("songName");

        StringBuilder singerBuilder = new StringBuilder();
        JSONArray singers = trackObj.optJSONArray("singers");
        if (singers == null) singers = trackObj.optJSONArray("singerList");
        if (singers != null) {
            for (int i = 0; i < singers.length(); i++) {
                if (i > 0) singerBuilder.append(", ");
                singerBuilder.append(singers.getJSONObject(i).optString("name"));
            }
        }
        String singer = singerBuilder.toString();

        String pic = "";
        JSONArray imgItems = trackObj.optJSONArray("imgItems");
        if (imgItems != null && imgItems.length() > 0) {
            pic = imgItems.getJSONObject(imgItems.length() - 1).optString("img");
        }
        if (pic.isEmpty()) pic = trackObj.optString("img3");
        if (pic.isEmpty()) pic = trackObj.optString("img2");
        if (pic.isEmpty()) pic = trackObj.optString("img1");
        if (!pic.isEmpty() && !pic.startsWith("http")) pic = "https://d.musicapp.migu.cn/" + pic;

        String url = "";
        try {
            String listenUrl = "https://c.musicapp.migu.cn/MIGUM3.0/strategy/listen-url/v2.4?resourceType=2&netType=01&scene=&toneFlag=PQ&contentId=" + contentId + "&copyrightId=" + copyrightId + "&lowerQualityContentId=" + contentId;
            String listenResp = get(listenUrl, header);
            if (listenResp != null && !listenResp.isEmpty()) {
                JSONObject listenJson = new JSONObject(listenResp);
                JSONObject dataObj = listenJson.optJSONObject("data");
                if (dataObj != null) url = dataObj.optString("url");
            }
        } catch (Exception e) {}

        if (url == null || url.isEmpty()) {
            url = "https://app.pd.nf.migu.cn/MIGUM3.0/v1.0/content/sub/listenSong.do?channel=mx&copyrightId=" + copyrightId + "&contentId=" + contentId + "&toneFlag=PQ&resourceType=2&userId=15548614588710179085069&netType=00";
        }

        String lyric = "";
        try {
            String lrcUrl = trackObj.optString("lyricUrl");
            if (lrcUrl == null || lrcUrl.isEmpty()) {
                String strategyUrl = "https://app.c.nf.migu.cn/MIGUM3.0/strategy/pc/listen/v1.0?netType=01&resourceType=2&copyrightId=" + copyrightId + "&contentId=" + contentId + "&toneFlag=PQ";
                String strategyResp = get(strategyUrl, header);
                if (strategyResp != null && !strategyResp.isEmpty()) {
                    JSONObject dataObj = new JSONObject(strategyResp).optJSONObject("data");
                    if (dataObj != null) lrcUrl = dataObj.optString("lrcUrl");
                }
            }
            if (lrcUrl != null && !lrcUrl.isEmpty()) {
                Map<String, String> lrcHeader = new HashMap<String, String>();
                lrcHeader.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                lrcHeader.put("Referer", "https://y.migu.cn/");
                lyric = get(lrcUrl, lrcHeader);
            }
        } catch (Exception e) {}

        dg_sendProcessedMusicMsg(qun, name, singer, url, lyric, pic, msgId, senderWxid, sourceKey, tempSinger);
    } catch (Exception e) {
        dg_sendReplyMsg(qun, msgId, "处理时:" + e);
    }
}

public void GetKGMusic(String qun, String song, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    try {
        Map<String, String> header = new HashMap<String, String>();
        header.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        String searchUrl = "http://mobilecdn.kugou.com/api/v3/search/song?format=json&showtype=1&page=1&pagesize=1&keyword=" + URLEncoder.encode(song, "UTF-8");
        String searchResp = get(searchUrl, header);
        JSONObject searchObj = new JSONObject(searchResp);
        JSONArray infoArr = searchObj.optJSONObject("data").optJSONArray("info");
        if (infoArr == null || infoArr.length() == 0) {
            dg_sendReplyMsg(qun, msgId, "未搜到");
            return;
        }
        JSONObject firstSong = infoArr.getJSONObject(0);
        String id = firstSong.optString("hash");
        String name = firstSong.optString("songname");
        String singer = firstSong.optString("singername");
        String pic = "";
        try {
            JSONObject transParam = firstSong.optJSONObject("trans_param");
            if (transParam != null) {
                pic = transParam.optString("union_cover");
                if (pic != null) pic = pic.replace("{size}", "400");
            }
        } catch (Exception ignored) {}
        String finalUrl = "";
        String finalLyric = "";
        try {
            String resp = get("http://175.27.166.236/kgqq/kg.php?type=json&id=" + id + "&level=standard", header);
            if (resp != null && !resp.isEmpty()) {
                JSONObject obj = new JSONObject(resp);
                if (obj.has("data")) {
                    String u = obj.optJSONObject("data").optString("url");
                    if (u != null && u.startsWith("http")) finalUrl = u;
                }
            }
        } catch (Exception e) {}
        if (finalUrl.isEmpty()) {
            try {
                String resp = get("https://music-api2.cenguigui.cn/?kg=&id=" + id + "&type=song&format=json&level=standard", header);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    if (obj.has("data")) {
                        String u = obj.optJSONObject("data").optString("url");
                        if (u != null && u.startsWith("http")) finalUrl = u;
                    }
                }
            } catch (Exception e) {}
        }
        if (finalUrl.isEmpty()) {
            try {
                Map<String, String> jbHeader = new HashMap<String, String>();
                jbHeader.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                jbHeader.put("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                jbHeader.put("X-Requested-With", "XMLHttpRequest");
                jbHeader.put("Origin", "https://www.jbsou.cn");
                jbHeader.put("Referer", "https://www.jbsou.cn/");
                String postData = "input=" + id + "&filter=id&type=kugou&page=1";
                String resp = post("https://www.jbsou.cn/", postData, jbHeader);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    JSONArray dArr = obj.optJSONArray("data");
                    if (dArr != null && dArr.length() > 0) {
                        String u = dArr.getJSONObject(0).optString("url");
                        if (u != null && !u.isEmpty()) {
                            if (!u.startsWith("http")) {
                                if (u.startsWith("/")) u = "https://www.jbsou.cn" + u;
                                else u = "https://www.jbsou.cn/" + u;
                            }
                            finalUrl = u;
                        }
                    }
                }
            } catch (Exception e) {}
        }
        if (finalUrl.isEmpty()) {
            try {
                String md5Hex = md5(id + "kgcloudv2");
                String reqUrl = "https://trackercdn.kugou.com/i/v2/?cdnBackup=1&behavior=download&pid=1&cmd=21&appid=1001&hash=" + id + "&key=" + md5Hex;
                String resp = get(reqUrl, header);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    Object urlObj = obj.opt("url");
                    if (urlObj instanceof JSONArray) {
                        JSONArray urlArray = (JSONArray) urlObj;
                        if (urlArray.length() > 0 && urlArray.optString(0).startsWith("http")) finalUrl = urlArray.optString(0);
                    } else if (urlObj instanceof String) {
                        String u = (String) urlObj;
                        if (u.startsWith("http")) finalUrl = u;
                    }
                    if (finalUrl.isEmpty()) {
                        String[] keys = {"backup_url", "backupUrl", "mp3Url", "backupMp3Url"};
                        for (String key : keys) {
                            String u = obj.optString(key);
                            if (u != null && u.startsWith("http")) { finalUrl = u; break; }
                        }
                    }
                }
            } catch (Exception e) {}
        }
        try {
            String searchUrlLrc = "http://lyrics.kugou.com/search?keyword=" + URLEncoder.encode(name, "UTF-8") + "&duration=99999&hash=" + id;
            String searchResp = get(searchUrlLrc, header);
            if (searchResp != null && !searchResp.isEmpty()) {
                JSONObject sObj = new JSONObject(searchResp);
                JSONArray candidates = sObj.optJSONArray("candidates");
                if (candidates != null && candidates.length() > 0) {
                    JSONObject first = candidates.getJSONObject(0);
                    String lrcId = first.optString("id");
                    String accesskey = first.optString("accesskey");
                    String dlUrl = "http://lyrics.kugou.com/download?ver=1&client=pc&fmt=lrc&charset=utf8&id=" + lrcId + "&accesskey=" + accesskey;
                    String dlResp = get(dlUrl, header);
                    if (dlResp != null && !dlResp.isEmpty()) {
                        JSONObject dlObj = new JSONObject(dlResp);
                        String contentBase64 = dlObj.optString("content");
                        if (contentBase64 != null && !contentBase64.isEmpty()) {
                            byte[] decodedBytes = java.util.Base64.getDecoder().decode(contentBase64);
                            finalLyric = new String(decodedBytes, "UTF-8");
                        }
                    }
                }
            }
        } catch (Exception e) {}
        if (finalUrl.isEmpty()) {
            dg_sendReplyMsg(qun, msgId, "播放链接获取失败，可能无版权或属于VIP专享歌曲。");
            return;
        }
        dg_sendProcessedMusicMsg(qun, name, singer, finalUrl, finalLyric, pic, msgId, senderWxid, sourceKey, tempSinger);
    } catch (Exception e) {
        dg_sendReplyMsg(qun, msgId, "处理时:" + e);
    }
}

public void GetNeteaseMusic(String qun, String song, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    try {
        String jsonData = get("http://music.163.com//api/cloudsearch/pc/?type=1&limit=1&s=" + song, null);
        JSONObject json = new JSONObject(jsonData);
        JSONObject result = json.getJSONObject("result");
        JSONArray songList = result.optJSONArray("songs");
        if (songList == null || songList.length() == 0) {
            dg_sendReplyMsg(qun, msgId, "未搜到");
            return;
        }
        JSONObject musicDetail = songList.getJSONObject(0);
        String singer = musicDetail.getJSONArray("ar").getJSONObject(0).getString("name");
        String name = musicDetail.getString("name");
        JSONObject al = musicDetail.getJSONObject("al");
        String pic = al.getString("picUrl");
        long id = musicDetail.optLong("id");
        String songlyric = get("http://music.163.com/api/song/media?id=" + id, null);
        JSONObject lyricObj = new JSONObject(songlyric);
        String lyric = "";
        if (lyricObj.has("lyric")) {
            lyric = lyricObj.getString("lyric");
        }
        String url = "https://api.qijieya.cn/meting/?server=netease&type=url&id=" + id;
        dg_sendProcessedMusicMsg(qun, name, singer, url, lyric, pic, msgId, senderWxid, sourceKey, tempSinger);
    } catch (Exception e) {
        dg_sendReplyMsg(qun, msgId, "处理时:" + e);
        return;
    }
}

public static String b64Decrypt(String encodedStr) {
    byte[] decodedBytes = Base64.getDecoder().decode(encodedStr);
    String decryptedStr = new String(decodedBytes);
    return decryptedStr;
}

public boolean isFiltered(Object data) {
    try {
        String talker = data.getTalker();
        long createTime = data.getCreateTimeSeconds();
        boolean isSystem = data.isSystem();
        boolean isSend = data.isSend();
        boolean switchFlag = permissionOk(talker, talker != null && talker.endsWith("@chatroom"));
        boolean commonCondition = isHalfMinute(createTime) || isSystem;
        return switchFlag ? commonCondition : commonCondition || !isSend;
    } catch (Exception e) {
        return true;
    }
}

public boolean isHalfMinute(long createTime) {
    long currentTime = System.currentTimeMillis();
    long timeDifference = currentTime - (createTime * 1000);
    return timeDifference >= 30 * 1000;
}

public static byte[] getImageBytes(String imageUrl) {
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    InputStream inputStream = null; // 修复了与新版本关键字 is 的冲突
    try {
        URL url = new URL(imageUrl);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(15000);
        connection.connect();
        if (connection.getResponseCode() == HttpURLConnection.HTTP_OK) {
            inputStream = connection.getInputStream();
            byte[] byteChunk = new byte[4096];
            int n;
            while ((n = inputStream.read(byteChunk)) > 0) {
                baos.write(byteChunk, 0, n);
            }
        } else {}
    } catch (IOException e) {

    } finally {
        if (inputStream != null) {
            try {
                inputStream.close();
            } catch (IOException e) {}
        }
    }
    return baos.toByteArray();
}

public void sendMusicMsg(String talker, String title, String singer, String url, String lyric, String pic) {
    dg_sendProcessedMusicMsg(talker, title, singer, url, lyric, pic, 0, "", "", "");
}

public JSONObject CreateQQSearchRequest(String MusicName) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject commObj = new JSONObject();
    commObj.put("ct", "19");
    commObj.put("cv", "1882");
    commObj.put("uin", getQQMusicUin());
    jsonRequest.put("comm", commObj);
    JSONObject searchObj = new JSONObject();
    searchObj.put("method", "DoSearchForQQMusicDesktop");
    searchObj.put("module", "music.search.SearchCgiService");
    JSONObject paramObj = new JSONObject();
    paramObj.put("grp", "1");
    paramObj.put("num_per_page", "1");
    paramObj.put("page_num", "1");
    paramObj.put("query", MusicName);
    paramObj.put("search_type", "0");
    searchObj.put("param", paramObj);
    jsonRequest.put("searchMusic", searchObj);
    return jsonRequest;
}

public JSONObject CreateQQPpurlRequest(String id) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject commObj = new JSONObject();
    commObj.put("ct", "11");
    commObj.put("cv", "22060004");
    commObj.put("tmeAppID", "ztelite");
    commObj.put("OpenUDID", "nouid");
    commObj.put("uid", getQQMusicUin());
    jsonRequest.put("comm", commObj);
    JSONObject requestObj = new JSONObject();
    requestObj.put("module", "music.qqmusiclite.MtLimitFreeSvr");
    requestObj.put("method", "Obtain");
    JSONObject paramObj = new JSONObject();
    JSONArray songIdArray = new JSONArray();
    songIdArray.put(Integer.parseInt(id));
    paramObj.put("songid", songIdArray);
    paramObj.put("need_ppurl", true);
    requestObj.put("param", paramObj);
    jsonRequest.put("request", requestObj);
    return jsonRequest;
}

public JSONObject CreateGetVkeyRequest(String filename, String songmid) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject commObj = new JSONObject();
    commObj.put("ct", "11");
    commObj.put("cv", "22060004");
    commObj.put("tmeAppID", "ztelite");
    commObj.put("OpenUDID", "nouid");
    commObj.put("uid", getQQMusicUin());
    jsonRequest.put("comm", commObj);
    JSONObject requestObj = new JSONObject();
    requestObj.put("module", "music.vkey.GetVkey");
    requestObj.put("method", "UrlGetVkey");
    JSONObject paramObj = new JSONObject();
    paramObj.put("guid", "Yun");
    JSONArray songmidArray = new JSONArray();
    songmidArray.put(songmid);
    paramObj.put("songmid", songmidArray);
    JSONArray filenameArray = new JSONArray();
    filenameArray.put("M500" + filename + ".mp3");
    paramObj.put("filename", filenameArray);
    requestObj.put("param", paramObj);
    jsonRequest.put("request", requestObj);
    return jsonRequest;
}

public JSONObject CreateQQVkeyRequest(String mid, String ppurl) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject requestObj = new JSONObject();
    requestObj.put("module", "music.vkey.GetVkey");
    requestObj.put("method", "CgiGetTempVkey");
    JSONObject paramObj = new JSONObject();
    paramObj.put("guid", "Yun");
    JSONArray songIdArray = new JSONArray();
    JSONObject songlistObj = new JSONObject();
    songlistObj.put("mediamid", "Yun");
    songlistObj.put("tempVkey", ppurl);
    songlistObj.put("songMID", mid);
    songIdArray.put(songlistObj);
    paramObj.put("songlist", songIdArray);
    requestObj.put("param", paramObj);
    jsonRequest.put("request", requestObj);
    return jsonRequest;
}

public void GetQQMusic(String qun, String song, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    try {
        JSONObject searchRequest = CreateQQSearchRequest(song);
        String searchResponse = get("http://u.y.qq.com/cgi-bin/musicu.fcg?data=" + searchRequest.toString(), null);
        JSONObject searchResult = new JSONObject(searchResponse);
        JSONObject songList = searchResult.getJSONObject("searchMusic").getJSONObject("data").getJSONObject("body").getJSONObject("song");
        if (songList == null || !songList.has("list") || songList.getJSONArray("list").length() == 0) {
            dg_sendReplyMsg(qun, msgId, "未搜到");
            return;
        }
        JSONObject musicDetail = songList.getJSONArray("list").getJSONObject(0);
        String pmid = musicDetail.getJSONObject("album").optString("pmid");
        String mediamid = musicDetail.getJSONObject("file").optString("media_mid");
        String singer = musicDetail.getJSONArray("singer").getJSONObject(0).optString("name");
        String name = musicDetail.optString("name");
        String mid = musicDetail.optString("mid");
        String id = musicDetail.optString("id");
        JSONObject ppurlRequest = CreateQQPpurlRequest(id);
        String ppurlResponse = post("http://u.y.qq.com/cgi-bin/musicu.fcg", ppurlRequest.toString(), null);
        JSONObject ppurlResult = new JSONObject(ppurlResponse);
        String ppurl = ppurlResult.getJSONObject("request").getJSONObject("data").getJSONArray("tracks").getJSONObject(0).getJSONObject("control").optString("ppurl");
        String pic = "http://y.gtimg.cn/music/photo_new/T002R500x500M000" + pmid + ".jpg";
        Map header = new HashMap();
        header.put("user-agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/92.0.4515.105 Safari/537.36");
        header.put("referer", "https://y.qq.com/");
        String Getlyric = get("http://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?format=json&nobase64=1&songmid=" + mid, header);
        JSONObject lyricObj = new JSONObject(Getlyric);
        String lyric = "";
        if (lyricObj.has("lyric")) {
            lyric = lyricObj.getString("lyric");
        }
        if (!ppurl.equals("")) {
            JSONObject vkeyRequest = CreateQQVkeyRequest(mid, ppurl);
            String vkeyResponse = post("http://u.y.qq.com/cgi-bin/musicu.fcg", vkeyRequest.toString(), null);
            JSONObject vkeyResult = new JSONObject(vkeyResponse);
            JSONObject YunObject = vkeyResult.getJSONObject("request").getJSONObject("data").getJSONObject("data").getJSONObject("Yun");
            String url = YunObject.getString("purl");
            dg_sendProcessedMusicMsg(qun, name, singer, url, lyric, pic, msgId, senderWxid, sourceKey, tempSinger);
        } else {
            JSONObject GetVkeyObj = CreateGetVkeyRequest(mediamid, mid);
            String UrlGetVkey = post("http://u.y.qq.com/cgi-bin/musicu.fcg", GetVkeyObj.toString(), null);
            JSONObject UrlGetVkeyObj = new JSONObject(UrlGetVkey);
            String url = UrlGetVkeyObj.getJSONObject("request").getJSONObject("data").getJSONArray("midurlinfo").getJSONObject(0).getString("flowurl");
            if (!url.equals("")) {
                dg_sendProcessedMusicMsg(qun, name, singer, "http://sjy.stream.qqmusic.qq.com/" + url, lyric, pic, msgId, senderWxid, sourceKey, tempSinger);
            } else {
                dg_sendReplyMsg(qun, msgId, "获取失败,可能是数字专辑");
            }
        }
    } catch (Exception e) {
        dg_sendReplyMsg(qun, msgId, "处理时:" + e);
    }
}

private boolean sendProcessedVoiceMsg(String talker, String title, String singer, String url, String sourceKey) {
    if (url == null || url.trim().isEmpty()) {
        sVoiceLastError.set("播放链接为空");
        return false;
    }
    String workDir = getVoiceWorkDir();
    final String audioBasePath = workDir + "/voice_" + System.currentTimeMillis();
    final String silkPath = workDir + "/voice_" + System.currentTimeMillis() + ".silk";
    String audioPath = null;
    try {
        audioPath = downloadVoiceFile(url, audioBasePath);
        if (audioPath == null) {
            sVoiceLastError.set(sourceKey + " 音频下载失败");
            return false;
        }
        java.io.File audioFile = new java.io.File(audioPath);
        if (!audioFile.exists() || audioFile.length() < 1024) {
            sVoiceLastError.set(sourceKey + " 音频文件无效");
            return false;
        }
        boolean converted = convertAudioToSilk(audioPath, silkPath);
        if (converted) {
            int duration = 0;
            try { duration = getDuration(silkPath); } catch (Throwable ignored) {}
            if (duration > 0) sendVoice(talker, silkPath, duration);
            else sendVoice(talker, silkPath);
        } else {
            sendVoice(talker, audioPath);
        }
        cleanupVoiceFilesLater(audioPath, silkPath);
        return true;
    } catch (Throwable e) {
        sVoiceLastError.set(sourceKey + " 语音发送失败: " + e.getMessage());
        try { if (audioPath != null) new java.io.File(audioPath).delete(); } catch (Throwable ignored) {}
        try { new java.io.File(silkPath).delete(); } catch (Throwable ignored) {}
        return false;
    }
}

private String guessAudioExt(String url, String contentType) {
    String lower = url == null ? "" : url.toLowerCase();
    String type = contentType == null ? "" : contentType.toLowerCase();
    if (lower.contains(".m4a") || type.contains("audio/mp4") || type.contains("audio/x-m4a") || type.contains("audio/m4a")) return ".m4a";
    if (lower.contains(".aac") || type.contains("audio/aac")) return ".aac";
    if (lower.contains(".ogg") || type.contains("audio/ogg")) return ".ogg";
    if (lower.contains(".flac") || type.contains("audio/flac")) return ".flac";
    if (lower.contains(".wav") || type.contains("audio/wav") || type.contains("audio/x-wav")) return ".wav";
    if (lower.contains(".mp3") || type.contains("audio/mpeg") || type.contains("audio/mp3")) return ".mp3";
    return ".mp3";
}

private String getVoiceWorkDir() {
    try {
        android.app.Activity act = getTopActivity();
        if (act != null) {
            java.io.File dir = new java.io.File(act.getCacheDir(), "music_voice_cache");
            if (!dir.exists()) dir.mkdirs();
            return dir.getAbsolutePath();
        }
    } catch (Throwable ignored) {}
    java.io.File dir = new java.io.File("/sdcard/music_voice_cache");
    if (!dir.exists()) dir.mkdirs();
    return dir.getAbsolutePath();
}

private String downloadVoiceFile(String urlStr, String saveBasePath) {
    java.io.FileOutputStream output = null;
    Response response = null;
    InputStream input = null;
    String actualPath = null;
    try {
        Request request = new Request.Builder()
            .url(urlStr)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .header("Accept", "*/*")
            .get()
            .build();
        response = dgClient.newCall(request).execute();
        if (!response.isSuccessful() || response.body() == null) return null;
        String contentType = response.header("Content-Type");
        actualPath = saveBasePath + guessAudioExt(urlStr, contentType);
        input = response.body().byteStream();
        output = new java.io.FileOutputStream(actualPath);
        byte[] buffer = new byte[8192];
        int len;
        while ((len = input.read(buffer)) != -1) {
            output.write(buffer, 0, len);
        }
        output.flush();
        return actualPath;
    } catch (Throwable e) {
        try { if (actualPath != null) new java.io.File(actualPath).delete(); } catch (Throwable ignored) {}
        return null;
    } finally {
        try { if (input != null) input.close(); } catch (Throwable ignored) {}
        try { if (output != null) output.close(); } catch (Throwable ignored) {}
        try { if (response != null) response.close(); } catch (Throwable ignored) {}
    }
}

private boolean convertAudioToSilk(String audioPath, String silkPath) {
    int[] sampleRates = new int[] {24000, 16000, 44100};
    for (int i = 0; i < sampleRates.length; i++) {
        if (convertAudioToSilkAtRate(audioPath, silkPath, sampleRates[i])) return true;
    }
    return false;
}

private boolean convertAudioToSilkAtRate(String audioPath, String silkPath, int sampleRate) {
    Object result = null;
    String lower = audioPath == null ? "" : audioPath.toLowerCase();
    try {
        if (lower.endsWith(".mp3")) result = mp3ToSilk(audioPath, silkPath, sampleRate);
        else if (lower.endsWith(".ogg")) result = oggToSilk(audioPath, silkPath, sampleRate);
        else if (lower.endsWith(".m4a")) result = m4aToSilk(audioPath, silkPath, sampleRate);
        else if (lower.endsWith(".aac")) result = aacToSilk(audioPath, silkPath, sampleRate);
        else if (lower.endsWith(".wav")) result = wavToSilk(audioPath, silkPath, sampleRate);
        else if (lower.endsWith(".flac")) result = flacToSilk(audioPath, silkPath, sampleRate);
        else result = autoToSilk(audioPath, silkPath, sampleRate);
        if (isSilkConvertSuccess(result, silkPath)) return true;
    } catch (Throwable ignored) {}

    try {
        result = autoToSilk(audioPath, silkPath, sampleRate);
        if (isSilkConvertSuccess(result, silkPath)) return true;
    } catch (Throwable ignored) {}
    return false;
}

private boolean isSilkConvertSuccess(Object result, String silkPath) {
    java.io.File silkFile = new java.io.File(silkPath);
    boolean fileOk = silkFile.exists() && silkFile.length() > 0;
    if (result instanceof Boolean) {
        return ((Boolean) result).booleanValue() || fileOk;
    }
    if (result instanceof Number) {
        return ((Number) result).intValue() == 0 || fileOk;
    }
    return fileOk;
}

private void cleanupVoiceFilesLater(final String audioPath, final String silkPath) {
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
        public void run() {
            try { new java.io.File(audioPath).delete(); } catch (Throwable ignored) {}
            try { new java.io.File(silkPath).delete(); } catch (Throwable ignored) {}
        }
    }, 180000);
}

private Object safeParseJson(String text) {
    if (text == null) return null;
    text = text.trim();
    try { return new JSONObject(text); } catch (Throwable ignored) {}
    try { return new JSONArray(text); } catch (Throwable ignored) {}
    return null;
}

private boolean tryConfiguredApi(String qun, String title, long msgId, String senderWxid, String sourceKey, String tempSinger) {
    String customUrl = getString(API_URL_KEY_PREFIX + sourceKey, "");
    if (customUrl.isEmpty()) return false;
    if (Boolean.TRUE.equals(sVoiceMode.get()) && shouldSkipConfiguredApiForVoice(sourceKey)) {
        sVoiceLastError.set(getApiDisplayName(sourceKey, sourceKey) + " 接口仅支持卡片点歌，正在尝试可发送语音的平台");
        return false;
    }
    String namePath = getString(API_NAME_PATH_KEY_PREFIX + sourceKey, "");
    String urlPath = getString(API_URL_PATH_KEY_PREFIX + sourceKey, "");
    String apiType = getString(API_TYPE_KEY_PREFIX + sourceKey, "");
    if (namePath.isEmpty()) return false;
    try {
        String url = customUrl.replace("{keyword}", URLEncoder.encode(title, "UTF-8"));
        String resp = get(url, null);
        if (resp == null || resp.isEmpty()) return false;
        Object root = safeParseJson(resp);
        String songName = optByPathStr(root, namePath);
        String songUrl = optByPathStr(root, urlPath);
        String singer = optByPathStr(root, getString(API_SINGER_PATH_KEY_PREFIX + sourceKey, ""));
        String pic = optByPathStr(root, getString(API_PIC_PATH_KEY_PREFIX + sourceKey, ""));
        String lyric = optByPathStr(root, getString(API_LYRIC_PATH_KEY_PREFIX + sourceKey, ""));
        if ((songUrl == null || songUrl.isEmpty()) && "二段式聚合详情型".equals(apiType)) {
            String resolverSource = getString(API_RESOLVER_SOURCE_KEY_PREFIX + sourceKey, sourceKey);
            Map<String, String> resolved = resolveConfiguredTwoStepTrack(sourceKey, resolverSource, root, songName);
            songUrl = resolved.get("url");
            if ((lyric == null || lyric.isEmpty()) && resolved.containsKey("lyric")) lyric = resolved.get("lyric");
        }
        if (songName == null || songName.isEmpty() || songUrl == null || songUrl.isEmpty()) return false;
        songName = normalizeConfiguredSongName(songName, title);
        if (singer == null) singer = "";
        if (lyric == null) lyric = "";
        if (pic == null) pic = "";
        dg_sendProcessedMusicMsg(qun, songName, singer, songUrl, lyric, pic, msgId, senderWxid, sourceKey, tempSinger);
        return Boolean.TRUE.equals(sMusicSent.get()) || Boolean.TRUE.equals(sVoiceSent.get());
    } catch (Throwable e) {
        return false;
    }
}

private Object optByPath(Object root, String path) {
    if (path == null || path.isEmpty()) return null;
    String[] parts = path.split("\\.");
    Object current = root;
    for (int i = 0; i < parts.length; i++) {
        String part = parts[i];
        if (part.isEmpty()) continue;
        int bracketIdx = part.indexOf('[');
        if (bracketIdx > 0) {
            String key = part.substring(0, bracketIdx);
            int idx = Integer.parseInt(part.substring(bracketIdx + 1, part.indexOf(']')));
            if (current instanceof JSONObject) current = ((JSONObject) current).opt(key);
            if (current instanceof JSONArray) current = ((JSONArray) current).opt(idx);
        } else if (part.matches("\\d+")) {
            if (current instanceof JSONArray) current = ((JSONArray) current).opt(Integer.parseInt(part));
        } else {
            if (current instanceof JSONObject) current = ((JSONObject) current).opt(part);
        }
        if (current == null || current == JSONObject.NULL) return null;
    }
    return current;
}

private String optByPathStr(Object root, String path) {
    if (path == null || path.isEmpty()) return null;
    Object val = optByPath(root, path);
    if (val == null || val == JSONObject.NULL) return null;
    return val.toString();
}

private String normalizeConfiguredSongName(String rawSongName, String requestTitle) {
    if (rawSongName == null) return requestTitle == null ? "" : requestTitle;
    String name = rawSongName.replace("\r", "\n").trim();
    if (name.isEmpty()) return requestTitle == null ? "" : requestTitle;
    if (looksLikeSongListText(name)) {
        return requestTitle == null || requestTitle.trim().isEmpty() ? firstUsefulLine(name) : requestTitle.trim();
    }
    if (looksLikeMultiSongTitle(name)) {
        return requestTitle == null || requestTitle.trim().isEmpty() ? name : requestTitle.trim();
    }
    if (shouldFallbackToRequestTitle(name, requestTitle)) {
        return requestTitle.trim();
    }
    if (name.length() > 40 && requestTitle != null && !requestTitle.trim().isEmpty()) {
        return requestTitle.trim();
    }
    return name;
}

private boolean looksLikeSongListText(String text) {
    if (text == null) return false;
    if (text.indexOf('\n') >= 0) return true;
    if (text.matches("(?s).*\\b1\\s*[.、].*\\b2\\s*[.、].*")) return true;
    if (text.matches("(?s).*\\d+\\..*---.*\\d+\\..*")) return true;
    return false;
}

private boolean looksLikeMultiSongTitle(String text) {
    if (text == null) return false;
    int hit = 0;
    if (text.indexOf(" / ") >= 0 || text.indexOf("/") >= 0) hit++;
    if (text.indexOf(" | ") >= 0 || text.indexOf("|") >= 0) hit++;
    if (text.indexOf("；") >= 0 || text.indexOf(";") >= 0) hit++;
    if (text.indexOf("、") >= 0) hit++;
    if (text.indexOf("---") >= 0 && text.indexOf("&") >= 0) hit++;
    return hit >= 2;
}

private boolean shouldFallbackToRequestTitle(String extractedName, String requestTitle) {
    if (requestTitle == null || requestTitle.trim().isEmpty()) return false;
    String req = normalizeLooseText(requestTitle);
    String got = normalizeLooseText(extractedName);
    if (req.isEmpty() || got.isEmpty()) return false;
    if (got.indexOf(req) >= 0 || req.indexOf(got) >= 0) return false;
    return true;
}

private String normalizeLooseText(String text) {
    if (text == null) return "";
    text = text.toLowerCase();
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < text.length(); i++) {
        char c = text.charAt(i);
        if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || (c >= '\u4e00' && c <= '\u9fa5')) {
            sb.append(c);
        }
    }
    return sb.toString();
}

private String firstUsefulLine(String text) {
    if (text == null) return "";
    String[] lines = text.split("\\n+");
    for (int i = 0; i < lines.length; i++) {
        String line = lines[i] == null ? "" : lines[i].trim();
        if (!line.isEmpty()) {
            return line;
        }
    }
    return text.trim();
}

private Map<String, String> flattenJson(Object obj, String prefix) {
    Map<String, String> result = new LinkedHashMap<String, String>();
    if (obj instanceof JSONObject) {
        JSONObject jsonObj = (JSONObject) obj;
        java.util.Iterator<String> keys = jsonObj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = jsonObj.opt(key);
            String newPrefix = prefix.isEmpty() ? key : prefix + "." + key;
            if (value instanceof JSONObject || value instanceof JSONArray) {
                result.putAll(flattenJson(value, newPrefix));
            } else {
                result.put(newPrefix, value == null || value == JSONObject.NULL ? "" : value.toString());
            }
        }
    } else if (obj instanceof JSONArray) {
        JSONArray arr = (JSONArray) obj;
        for (int i = 0; i < arr.length(); i++) {
            Object item = arr.opt(i);
            String newPrefix = prefix + "[" + i + "]";
            if (item instanceof JSONObject || item instanceof JSONArray) {
                result.putAll(flattenJson(item, newPrefix));
            } else {
                result.put(newPrefix, item == null || item == JSONObject.NULL ? "" : item.toString());
            }
        }
    }
    return result;
}

private Map<String, String> sniffApiResponse(String jsonStr, String keyword) {
    Map<String, String> result = new LinkedHashMap<String, String>();
    try {
        Object root = safeParseJson(jsonStr);
        Map<String, String> allPaths = flattenJson(root, "");
        String songPath = pickBestSongPath(allPaths, keyword);
        String songParent = getParentPath(songPath);
        String sourceKey = inferSourceKeyFromJson(allPaths, songPath);
        if (songPath != null) {
            result.put("name", songPath);
            String singerPath = pickBestSingerPath(allPaths, songPath, songParent, keyword, sourceKey);
            if (singerPath != null) result.put("singer", singerPath);
            String urlPath = pickBestAudioUrlPath(allPaths, songPath);
            if (urlPath != null) result.put("url", urlPath);
            String picPath = pickBestPicPath(allPaths, urlPath);
            if (picPath != null) result.put("pic", picPath);
            String lyricPath = pickBestLyricPath(allPaths, songPath, singerPath, urlPath, picPath);
            if (lyricPath != null) result.put("lyric", lyricPath);
            String hashPath = pickBestIdentifierPath(allPaths, songParent, sourceKey, "hash", new String[] {"hash"});
            if (hashPath != null) result.put("hash", hashPath);
            String ridPath = pickBestIdentifierPath(allPaths, songParent, sourceKey, "rid", new String[] {"rid", "musicrid"});
            if (ridPath != null && !"kugou".equals(sourceKey)) result.put("rid", ridPath);
            String idPath = pickBestIdentifierPath(allPaths, songParent, sourceKey, "id", new String[] {"songid", "musicid", ".id", " id"});
            if (idPath != null) result.put("id", idPath);
        }
    } catch (Throwable ignored) {}
    return result;
}

private String getParentPath(String path) {
    if (path == null || path.isEmpty()) return null;
    int lastDot = path.lastIndexOf('.');
    int lastBracket = path.lastIndexOf('[');
    if (lastDot > lastBracket) return path.substring(0, lastDot);
    if (lastBracket > 0) return path.substring(0, lastBracket);
    return null;
}

private String pickBestSongPath(Map<String, String> allPaths, String keyword) {
    String bestPath = null;
    int bestScore = -999999;
    String keywordNorm = normalizeLooseText(keyword);
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String path = e.getKey();
        String val = e.getValue();
        if (val == null || val.isEmpty() || val.startsWith("http")) continue;
        String pathLower = path.toLowerCase();
        String valNorm = normalizeLooseText(val);
        int score = 0;
        if (!keywordNorm.isEmpty() && valNorm.indexOf(keywordNorm) >= 0) score += 120;
        if (pathLower.contains("name") || pathLower.contains("title") || pathLower.contains("song") || pathLower.contains("music")) score += 40;
        if (pathLower.contains("list") || pathLower.contains("lyric") || pathLower.contains("lrc")) score -= 60;
        if (looksLikeSongListText(val) || looksLikeMultiSongTitle(val)) score -= 80;
        if (val.length() <= 30) score += 20;
        if (val.length() > 80) score -= 40;
        if (score > bestScore) {
            bestScore = score;
            bestPath = path;
        }
    }
    return bestScore >= 20 ? bestPath : null;
}

private String pickBestSingerPath(Map<String, String> allPaths, String songPath, String songParent, String keyword, String sourceKey) {
    String bestPath = null;
    int bestScore = -999999;
    String keywordNorm = normalizeLooseText(keyword);
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String path = e.getKey();
        String val = e.getValue();
        if (path.equals(songPath) || val == null || val.isEmpty() || val.startsWith("http")) continue;
        String pathLower = path.toLowerCase();
        String leaf = getPathLeaf(pathLower);
        String valNorm = normalizeLooseText(val);
        int score = 0;
        if (songParent != null && path.startsWith(songParent)) score += 40;
        if (pathLower.contains("singer") || pathLower.contains("artist") || pathLower.contains("author") || pathLower.contains("nickname") || pathLower.contains("creator")) score += 80;
        if (pathLower.contains("name") || pathLower.contains("title")) score += 10;
        if ("kuwo".equals(sourceKey)) {
            if ("artist".equals(leaf) || "fartist".equals(leaf)) score += 80;
            if ("aartist".equals(leaf)) score += 10;
        }
        if (!keywordNorm.isEmpty() && valNorm.indexOf(keywordNorm) >= 0) score -= 50;
        if (val.length() >= 1 && val.length() <= 30) score += 20;
        if (looksLikeSongListText(val) || looksLikeMultiSongTitle(val)) score -= 60;
        if (score > bestScore) {
            bestScore = score;
            bestPath = path;
        }
    }
    return bestScore >= 30 ? bestPath : null;
}

private String pickBestAudioUrlPath(Map<String, String> allPaths, String songPath) {
    String bestPath = null;
    int bestScore = -999999;
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String path = e.getKey();
        String val = e.getValue();
        if (path.equals(songPath) || val == null || val.isEmpty()) continue;
        if (!val.startsWith("http")) continue;
        String pathLower = path.toLowerCase();
        String valLower = val.toLowerCase();
        int score = 0;
        if (valLower.contains(".mp3") || valLower.contains(".m4a") || valLower.contains(".flac") || valLower.contains(".wav") || valLower.contains(".ogg") || valLower.contains(".aac") || valLower.contains(".m3u8")) score += 120;
        if (pathLower.contains("url") || pathLower.contains("play") || pathLower.contains("music") || pathLower.contains("audio") || pathLower.contains("src") || pathLower.contains("link")) score += 50;
        if (pathLower.contains("pic") || pathLower.contains("cover") || pathLower.contains("img") || pathLower.contains("avatar")) score -= 100;
        if (valLower.contains(".jpg") || valLower.contains(".png") || valLower.contains(".jpeg") || valLower.contains(".webp")) score -= 120;
        if (score > bestScore) {
            bestScore = score;
            bestPath = path;
        }
    }
    return bestScore >= 30 ? bestPath : null;
}

private String pickBestPicPath(Map<String, String> allPaths, String urlPathVal) {
    String bestPath = null;
    int bestScore = -999999;
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String path = e.getKey();
        String val = e.getValue();
        if (path.equals(urlPathVal) || val == null || val.isEmpty() || !val.startsWith("http")) continue;
        String pathLower = path.toLowerCase();
        String valLower = val.toLowerCase();
        int score = 0;
        if (valLower.contains(".jpg") || valLower.contains(".png") || valLower.contains(".jpeg") || valLower.contains(".webp")) score += 100;
        if (pathLower.contains("pic") || pathLower.contains("cover") || pathLower.contains("img") || pathLower.contains("album") || pathLower.contains("avatar") || pathLower.contains("photo")) score += 60;
        if (pathLower.contains("url") || pathLower.contains("play") || pathLower.contains("music") || pathLower.contains("audio")) score -= 30;
        if (score > bestScore) {
            bestScore = score;
            bestPath = path;
        }
    }
    return bestScore >= 30 ? bestPath : null;
}

private String pickBestLyricPath(Map<String, String> allPaths, String songPath, String singerPath, String urlPath, String picPath) {
    String bestPath = null;
    int bestScore = -999999;
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String path = e.getKey();
        String val = e.getValue();
        if (path.equals(songPath) || path.equals(singerPath) || path.equals(urlPath) || path.equals(picPath)) continue;
        if (val == null || val.isEmpty() || val.startsWith("http")) continue;
        String pathLower = path.toLowerCase();
        int score = 0;
        if (pathLower.contains("lyric") || pathLower.contains("lrc") || pathLower.contains("krc")) score += 100;
        if (val.length() > 50) score += 30;
        if (val.indexOf('[') >= 0 && val.indexOf(':') >= 0) score += 40;
        if (looksLikeSongListText(val) || looksLikeMultiSongTitle(val)) score -= 80;
        if (score > bestScore) {
            bestScore = score;
            bestPath = path;
        }
    }
    return bestScore >= 40 ? bestPath : null;
}

private String pickBestIdentifierPath(Map<String, String> allPaths, String songParent, String sourceKey, String fieldType, String[] hints) {
    String bestPath = null;
    int bestScore = -999999;
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String path = e.getKey();
        String val = e.getValue();
        if (val == null || val.isEmpty()) continue;
        if (val.startsWith("http") || val.length() > 80) continue;
        String pathLower = path.toLowerCase();
        String leaf = getPathLeaf(pathLower);
        int score = 0;
        if (songParent != null && path.startsWith(songParent)) score += 40;
        for (int i = 0; i < hints.length; i++) {
            String hint = hints[i].toLowerCase();
            if (pathLower.endsWith(hint) || pathLower.indexOf(hint) >= 0) score += 60;
        }
        if (pathLower.indexOf("hash_offset") >= 0 || pathLower.indexOf("offset_hash") >= 0 || pathLower.indexOf("end_ms") >= 0 || pathLower.indexOf("end_byte") >= 0 || pathLower.indexOf("filesize") >= 0) score -= 200;
        if ("kugou".equals(sourceKey)) {
            if ("hash".equals(fieldType)) {
                if ("hash".equals(leaf)) score += 120;
                if ("sqhash".equals(leaf) || "320hash".equals(leaf) || "mvhash".equals(leaf) || "ogg_128_hash".equals(leaf) || "ogg_320_hash".equals(leaf)) score -= 80;
            }
            if ("id".equals(fieldType)) {
                if ("album_id".equals(leaf)) score += 120;
                if ("album_audio_id".equals(leaf) || "audio_id".equals(leaf)) score += 20;
                if (pathLower.indexOf("filesize") >= 0) score -= 200;
            }
        }
        if ("kuwo".equals(sourceKey)) {
            if ("rid".equals(fieldType) && "musicrid".equals(leaf)) score += 140;
            if ("id".equals(fieldType) && ("albumid".equals(leaf) || "artistid".equals(leaf))) score -= 120;
        }
        if (val.matches("[A-Za-z0-9_\\-]{4,40}")) score += 20;
        if (val.matches("\\d{4,20}")) score += 20;
        if (score > bestScore) {
            bestScore = score;
            bestPath = path;
        }
    }
    return bestScore >= 50 ? bestPath : null;
}

private String inferSourceKeyFromJson(Map<String, String> allPaths, String songPath) {
    if (songPath != null) {
        String lowerSongPath = songPath.toLowerCase();
        if (lowerSongPath.indexOf("abslist") >= 0 || lowerSongPath.indexOf("musicrid") >= 0) return "kuwo";
        if (lowerSongPath.indexOf("data.info") >= 0 || lowerSongPath.indexOf("songname") >= 0) return "kugou";
    }
    for (Map.Entry<String, String> e : allPaths.entrySet()) {
        String pathLower = e.getKey().toLowerCase();
        if (pathLower.indexOf("musicrid") >= 0 || pathLower.indexOf("abslist") >= 0) return "kuwo";
        if (pathLower.indexOf("album_audio_id") >= 0 || pathLower.indexOf("sqhash") >= 0 || pathLower.indexOf("audio_id") >= 0) return "kugou";
    }
    return "";
}

private String getPathLeaf(String path) {
    if (path == null || path.isEmpty()) return "";
    int dot = path.lastIndexOf('.');
    if (dot >= 0 && dot < path.length() - 1) return path.substring(dot + 1);
    return path;
}

private boolean isSupportedTwoStepCandidate(String sourceKey, Map<String, String> paths) {
    if (paths == null) return false;
    if ("kuwo".equals(sourceKey)) return paths.containsKey("rid") || paths.containsKey("id");
    if ("kugou".equals(sourceKey)) return paths.containsKey("hash") || paths.containsKey("id");
    return false;
}

private Map<String, String> resolveConfiguredTwoStepTrack(String configKey, String resolverSource, Object root, String songName) {
    if ("kuwo".equals(resolverSource)) {
        String rid = optByPathStr(root, getString(API_RID_PATH_KEY_PREFIX + configKey, ""));
        String id = optByPathStr(root, getString(API_ID_PATH_KEY_PREFIX + configKey, ""));
        return resolveKuwoTwoStepTrack(rid, id);
    }
    if ("kugou".equals(resolverSource)) {
        String hash = optByPathStr(root, getString(API_HASH_PATH_KEY_PREFIX + configKey, ""));
        String id = optByPathStr(root, getString(API_ID_PATH_KEY_PREFIX + configKey, ""));
        return resolveKugouTwoStepTrack(hash, id, songName);
    }
    return new HashMap<String, String>();
}

private Map<String, String> resolveTwoStepTrackForSniff(String sourceKey, Object root, Map<String, String> paths, String songName) {
    if ("kuwo".equals(sourceKey)) {
        return resolveKuwoTwoStepTrack(optByPathStr(root, paths.get("rid")), optByPathStr(root, paths.get("id")));
    }
    if ("kugou".equals(sourceKey)) {
        return resolveKugouTwoStepTrack(optByPathStr(root, paths.get("hash")), optByPathStr(root, paths.get("id")), songName);
    }
    return new HashMap<String, String>();
}

private Map<String, String> resolveKuwoTwoStepTrack(String rid, String id) {
    Map<String, String> result = new HashMap<String, String>();
    try {
        String realId = cleanKuwoMusicId(rid);
        if (realId.isEmpty()) realId = cleanKuwoMusicId(id);
        if (realId.isEmpty()) return result;
        Map<String, String> header = new HashMap<String, String>();
        header.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        String[] detailUrls = new String[] {
            "http://music.nxinxz.com/kw.php?id=" + realId + "&level=standard&type=json",
            "https://musicapi.haitangw.net/music/kw.php?id=" + realId + "&level=standard&type=json",
            "https://kw-api.cenguigui.cn/?id=" + realId + "&type=song&level=standard&format=json"
        };
        for (int i = 0; i < detailUrls.length; i++) {
            try {
                String resp = get(detailUrls[i], header);
                if (resp == null || resp.isEmpty()) continue;
                JSONObject obj = new JSONObject(resp);
                JSONObject dataObj = obj.optJSONObject("data");
                if (dataObj == null) continue;
                String u = dataObj.optString("url");
                if (u != null && u.startsWith("http")) {
                    result.put("url", u);
                    String lyric = dataObj.optString("lyric");
                    if (lyric != null && !lyric.isEmpty() && !"null".equalsIgnoreCase(lyric)) result.put("lyric", lyric);
                    break;
                }
            } catch (Throwable ignored) {}
        }
        if (!result.containsKey("lyric")) {
            try {
                Map<String, String> lrcHeader = new HashMap<String, String>();
                lrcHeader.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                lrcHeader.put("Referer", "http://m.kuwo.cn/");
                String lrcResp = get("http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=" + realId, lrcHeader);
                if (lrcResp != null && !lrcResp.isEmpty()) {
                    JSONObject lrcObj = new JSONObject(lrcResp);
                    JSONObject dataObj = lrcObj.optJSONObject("data");
                    JSONArray lrcList = dataObj == null ? null : dataObj.optJSONArray("lrclist");
                    if (lrcList != null && lrcList.length() > 0) {
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < lrcList.length(); i++) {
                            JSONObject line = lrcList.getJSONObject(i);
                            int timeMs = (int) (line.optDouble("time") * 1000);
                            int m = timeMs / 60000;
                            int s = (timeMs % 60000) / 1000;
                            int ms = (timeMs % 1000) / 10;
                            sb.append(String.format("[%02d:%02d.%02d]", m, s, ms)).append(line.optString("lineLyric")).append("\n");
                        }
                        result.put("lyric", sb.toString());
                    }
                }
            } catch (Throwable ignored) {}
        }
    } catch (Throwable ignored) {}
    return result;
}

private String cleanKuwoMusicId(String raw) {
    if (raw == null) return "";
    raw = raw.trim();
    if (raw.startsWith("MUSIC_")) raw = raw.substring("MUSIC_".length());
    if (raw.startsWith("MUSIC")) raw = raw.substring("MUSIC".length());
    return raw;
}

private Map<String, String> resolveKugouTwoStepTrack(String hash, String id, String songName) {
    Map<String, String> result = new HashMap<String, String>();
    try {
        String realHash = (hash == null || hash.trim().isEmpty()) ? id : hash;
        if (realHash == null || realHash.trim().isEmpty()) return result;
        realHash = realHash.trim();
        String albumId = id == null ? "" : id.trim();
        Map<String, String> header = new HashMap<String, String>();
        header.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        String[] detailUrls = new String[] {
            "http://175.27.166.236/kgqq/kg.php?type=json&id=" + realHash + "&level=standard",
            "https://music-api2.cenguigui.cn/?kg=&id=" + realHash + "&type=song&format=json&level=standard"
        };
        for (int i = 0; i < detailUrls.length; i++) {
            try {
                String resp = get(detailUrls[i], header);
                if (resp == null || resp.isEmpty()) continue;
                JSONObject obj = new JSONObject(resp);
                JSONObject dataObj = obj.optJSONObject("data");
                if (dataObj == null) continue;
                String u = dataObj.optString("url");
                if (u != null && u.startsWith("http")) {
                    result.put("url", u);
                    break;
                }
            } catch (Throwable ignored) {}
        }
        if (!result.containsKey("url") && !albumId.isEmpty()) {
            try {
                Map<String, String> officialHeader = new HashMap<String, String>();
                officialHeader.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                officialHeader.put("Referer", "https://www.kugou.com/");
                String resp = get("https://wwwapi.kugou.com/yy/index.php?r=play/getdata&hash=" + realHash + "&album_id=" + albumId, officialHeader);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    JSONObject dataObj = obj.optJSONObject("data");
                    if (dataObj != null) {
                        String u = dataObj.optString("play_url");
                        if (u == null || u.isEmpty()) u = dataObj.optString("play_backup_url");
                        if (u != null && u.startsWith("http")) result.put("url", u);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (!result.containsKey("url")) {
            try {
                String resp = get("https://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash=" + realHash, header);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    String u = obj.optString("url");
                    if (u == null || u.isEmpty()) u = obj.optString("backup_url");
                    if (u != null && u.startsWith("http")) result.put("url", u);
                }
            } catch (Throwable ignored) {}
        }
        if (!result.containsKey("url")) {
            try {
                Map<String, String> jbHeader = new HashMap<String, String>();
                jbHeader.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                jbHeader.put("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                jbHeader.put("X-Requested-With", "XMLHttpRequest");
                jbHeader.put("Origin", "https://www.jbsou.cn");
                jbHeader.put("Referer", "https://www.jbsou.cn/");
                String resp = post("https://www.jbsou.cn/", "input=" + realHash + "&filter=id&type=kugou&page=1", jbHeader);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    JSONArray dArr = obj.optJSONArray("data");
                    if (dArr != null && dArr.length() > 0) {
                        String u = dArr.getJSONObject(0).optString("url");
                        if (u != null && !u.isEmpty()) {
                            if (!u.startsWith("http")) {
                                if (u.startsWith("/")) u = "https://www.jbsou.cn" + u;
                                else u = "https://www.jbsou.cn/" + u;
                            }
                            result.put("url", u);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (!result.containsKey("url")) {
            try {
                String md5Hex = md5(realHash + "kgcloudv2");
                String resp = get("https://trackercdn.kugou.com/i/v2/?cdnBackup=1&behavior=download&pid=1&cmd=21&appid=1001&hash=" + realHash + "&key=" + md5Hex, header);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject obj = new JSONObject(resp);
                    Object urlObj = obj.opt("url");
                    if (urlObj instanceof JSONArray) {
                        JSONArray arr = (JSONArray) urlObj;
                        if (arr.length() > 0 && arr.optString(0).startsWith("http")) result.put("url", arr.optString(0));
                    } else if (urlObj instanceof String) {
                        String u = (String) urlObj;
                        if (u.startsWith("http")) result.put("url", u);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (songName != null && !songName.trim().isEmpty()) {
            try {
                String searchResp = get("http://lyrics.kugou.com/search?keyword=" + URLEncoder.encode(songName, "UTF-8") + "&duration=99999&hash=" + realHash, header);
                if (searchResp != null && !searchResp.isEmpty()) {
                    JSONObject sObj = new JSONObject(searchResp);
                    JSONArray candidates = sObj.optJSONArray("candidates");
                    if (candidates != null && candidates.length() > 0) {
                        JSONObject first = candidates.getJSONObject(0);
                        String lrcId = first.optString("id");
                        String accesskey = first.optString("accesskey");
                        String dlResp = get("http://lyrics.kugou.com/download?ver=1&client=pc&fmt=lrc&charset=utf8&id=" + lrcId + "&accesskey=" + accesskey, header);
                        if (dlResp != null && !dlResp.isEmpty()) {
                            JSONObject dlObj = new JSONObject(dlResp);
                            String contentBase64 = dlObj.optString("content");
                            if (contentBase64 != null && !contentBase64.isEmpty()) {
                                result.put("lyric", new String(java.util.Base64.getDecoder().decode(contentBase64), "UTF-8"));
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
    } catch (Throwable ignored) {}
    return result;
}

private String extractKeywordFromUrl(String url) {
    try {
        int qIdx = url.indexOf('?');
        if (qIdx < 0 || qIdx == url.length() - 1) return null;
        String query = url.substring(qIdx + 1);
        String[] params = query.split("&");
        String bestValue = null;
        int bestScore = -999;
        for (String param : params) {
            String[] kv = param.split("=", 2);
            if (kv.length == 2) {
                String key = kv[0] == null ? "" : kv[0].toLowerCase();
                String value = java.net.URLDecoder.decode(kv[1], "UTF-8");
                int score = 0;
                if (value.matches("\\d+")) score -= 100;
                if (value.matches("[\\u4e00-\\u9fa5A-Za-z0-9_\\s]{2,20}")) score += 10;
                if (value.matches(".*[\\u4e00-\\u9fa5].*")) score += 20;
                if (key.contains("msg") || key.contains("keyword") || key.contains("query") || key.contains("song") || key.contains("name") || key.contains("music") || key.contains("text") || key.contains("wd") || key.equals("q")) score += 30;
                if (value.equalsIgnoreCase("json") || value.equalsIgnoreCase("xml")) score -= 50;
                if (score > bestScore) {
                    bestScore = score;
                    bestValue = value;
                }
            }
        }
        if (bestScore >= 10) return bestValue;
    } catch (Throwable ignored) {}
    return null;
}

private String autoCreateUrlTemplate(String rawUrl, String keyword) {
    if (keyword == null || keyword.isEmpty()) return rawUrl;
    try {
        if (rawUrl.indexOf("{keyword}") >= 0) return rawUrl;
        int qIdx = rawUrl.indexOf('?');
        if (qIdx >= 0 && qIdx < rawUrl.length() - 1) {
            String prefix = rawUrl.substring(0, qIdx + 1);
            String query = rawUrl.substring(qIdx + 1);
            String[] params = query.split("&");
            StringBuilder sb = new StringBuilder(prefix);
            boolean replaced = false;
            for (int i = 0; i < params.length; i++) {
                String param = params[i];
                String[] kv = param.split("=", 2);
                String rebuilt = param;
                if (kv.length == 2) {
                    String decoded = java.net.URLDecoder.decode(kv[1], "UTF-8");
                    if (!replaced && keyword.equals(decoded)) {
                        rebuilt = kv[0] + "={keyword}";
                        replaced = true;
                    }
                }
                if (i > 0) sb.append("&");
                sb.append(rebuilt);
            }
            if (replaced) return sb.toString();
        }
        String encoded = URLEncoder.encode(keyword, "UTF-8");
        String result = rawUrl.replace(encoded, "{keyword}");
        if (!result.equals(rawUrl)) return result;
        result = rawUrl.replace(keyword, "{keyword}");
        if (!result.equals(rawUrl)) return result;
    } catch (Throwable ignored) {}
    return rawUrl;
}

private void clearApiConfig(String sourceKey) {
    putString(API_URL_KEY_PREFIX + sourceKey, "");
    putString(API_NAME_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_SINGER_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_URL_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_PIC_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_LYRIC_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_TYPE_KEY_PREFIX + sourceKey, "");
    putString(API_RESOLVER_SOURCE_KEY_PREFIX + sourceKey, "");
    putString(API_VOICE_STATE_KEY_PREFIX + sourceKey, "");
    putString(API_ID_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_HASH_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_RID_PATH_KEY_PREFIX + sourceKey, "");
    putString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, "");
}

private String getApiStatusText(String sourceKey, String defaultName) {
    String customUrl = getString(API_URL_KEY_PREFIX + sourceKey, "");
    if (customUrl.isEmpty()) return "当前使用默认 " + defaultName + " 接口";
    String customName = getString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, "");
    String displayName = customName.isEmpty() ? defaultName : customName;
    String voiceState = getString(API_VOICE_STATE_KEY_PREFIX + sourceKey, "");
    String modeText = "fail".equals(voiceState) ? "仅卡片" : ("unknown".equals(voiceState) ? "语音待实测" : "卡片+语音");
    return "已替换为: " + displayName + " (自定义接口, " + modeText + ")";
}

private String getApiDisplayName(String sourceKey, String defaultName) {
    String customName = getString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, "");
    return customName.isEmpty() ? defaultName : customName;
}

private boolean shouldSkipConfiguredApiForVoice(String sourceKey) {
    String voiceState = getString(API_VOICE_STATE_KEY_PREFIX + sourceKey, "");
    if (!"fail".equals(voiceState)) return false;
    String apiType = getString(API_TYPE_KEY_PREFIX + sourceKey, "");
    String resolverSource = getString(API_RESOLVER_SOURCE_KEY_PREFIX + sourceKey, sourceKey);
    if ("二段式聚合详情型".equals(apiType) && "kugou".equals(resolverSource)) return false;
    return true;
}

private void showApiReplaceDialog(final String sourceKey, final String sourceName, final Button apiReplaceBtn) {
    try {
        ScrollView scrollView = new ScrollView(getTopActivity());
        LinearLayout rootLayout = new LinearLayout(getTopActivity());
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding(24, 24, 24, 24);
        rootLayout.setBackgroundColor(Color.parseColor("#FAFBF9"));

        LinearLayout card = createCardLayout();

        card.addView(createSectionTitle(sourceName + " - 接口替换"));
        card.addView(createPromptText("粘贴一条含歌名的完整请求链接，系统自动嗅探字段映射。"));
        card.addView(createPromptText("例如: http://www.yx520.ltd/API/kwyy/api.php?msg=偏爱&n=1"));
        card.addView(createPromptText("二段式推荐示例: Kuwo 搜索接口、Kugou 搜索接口。嗅探成功后会自动二次取链。"));

        String statusText = getApiStatusText(sourceKey, sourceName);
        TextView statusTv = createPromptText(statusText);
        statusTv.setTextColor(Color.parseColor("#4A90E2"));
        statusTv.getPaint().setFakeBoldText(true);
        card.addView(statusTv);

        card.addView(createSectionTitle("接口地址模板"));
        final String currentUrl = getString(API_URL_KEY_PREFIX + sourceKey, "");
        final EditText urlEditText = createStyledEditText("粘贴完整请求链接(含歌名)", currentUrl);
        card.addView(urlEditText);

        card.addView(createSectionTitle("平台显示名称"));
        final String currentCustomName = getString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, "");
        final EditText nameEditText = createStyledEditText("替换后的平台名称(可选)", currentCustomName);
        card.addView(nameEditText);

        TextView previewHint = new TextView(getTopActivity());
        previewHint.setText("接口链接中歌名占位使用 {keyword}");
        previewHint.setTextSize(12);
        previewHint.setTextColor(Color.parseColor("#999999"));
        previewHint.setPadding(0, 0, 0, 12);
        card.addView(previewHint);

        Button sniffBtn = new Button(getTopActivity());
        sniffBtn.setText("🔍 嗅探测试");
        sniffBtn.setTextColor(Color.WHITE);
        GradientDrawable sniffBg = new GradientDrawable();
        sniffBg.setCornerRadius(20);
        sniffBg.setColor(Color.parseColor("#70A1B8"));
        sniffBtn.setBackground(sniffBg);
        sniffBtn.setAllCaps(false);
        LinearLayout.LayoutParams sniffParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sniffParams.setMargins(0, 8, 0, 8);
        sniffBtn.setLayoutParams(sniffParams);
        card.addView(sniffBtn);

        final TextView sniffResultTv = new TextView(getTopActivity());
        sniffResultTv.setText("");
        sniffResultTv.setTextSize(12);
        sniffResultTv.setTextColor(Color.parseColor("#333333"));
        sniffResultTv.setPadding(0, 8, 0, 8);
        sniffResultTv.setTextIsSelectable(true);
        sniffResultTv.setLongClickable(true);
        sniffResultTv.setFocusable(true);
        sniffResultTv.setFocusableInTouchMode(true);
        sniffResultTv.setVisibility(View.GONE);
        card.addView(sniffResultTv);

        final Map<String, String> sniffCache = new HashMap<String, String>();

        sniffBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String rawUrl = urlEditText.getText().toString().trim();
                if (rawUrl.isEmpty()) {
                    sniffResultTv.setText("请先粘贴接口链接");
                    sniffResultTv.setVisibility(View.VISIBLE);
                    return;
                }
                sniffResultTv.setText("正在嗅探...");
                sniffResultTv.setVisibility(View.VISIBLE);
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            if (hasPinnedSongDetailLink(rawUrl)) {
                                showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("这条链接内部已经固定写死了歌曲详情页地址，只会解析那一首歌，不适合按歌名点歌", rawUrl, null));
                                return;
                            }
                            String keyword = extractKeywordFromUrl(rawUrl);
                            if (keyword == null || keyword.isEmpty()) keyword = SNIFF_TEST_KEYWORD;
                            String[] sniffKeywords = buildSniffKeywordCandidates(keyword);
                            String template = null;
                            String resp = null;
                            Map<String, String> paths = null;
                            String failureHint = null;
                            String detectedType = null;
                            Map<String, String> diagnostics = null;
                            String finalKeyword = keyword;
                            int attemptCount = 0;
                            outer:
                            for (int k = 0; k < sniffKeywords.length; k++) {
                                String currentKeyword = sniffKeywords[k];
                                String[] templates = buildSniffTemplates(rawUrl, currentKeyword);
                                for (int i = 0; i < templates.length; i++) {
                                    if (k > 0 && i >= 3) break;
                                    if (attemptCount >= 8) break outer;
                                    String candidate = templates[i];
                                    if (candidate == null || candidate.indexOf("{keyword}") < 0) continue;
                                    attemptCount++;
                                    String testUrl = candidate.replace("{keyword}", URLEncoder.encode(currentKeyword, "UTF-8"));
                                    String candidateResp = get(testUrl, null);
                                    if (candidateResp == null || candidateResp.isEmpty()) continue;
                                    if (failureHint == null) failureHint = detectApiFailureHint(candidateResp);
                                    Map<String, String> candidatePaths = sniffApiResponse(candidateResp, currentKeyword);
                                    String candidateType = detectApiType(rawUrl, candidate, candidatePaths, candidateResp);
                                    String resolverSource = inferSourceKeyFromTemplate(rawUrl, candidate);
                                    boolean supportedTwoStep = "二段式聚合详情型".equals(candidateType) && isSupportedTwoStepCandidate(resolverSource, candidatePaths);
                                    if (!candidatePaths.isEmpty() && candidatePaths.containsKey("name") && (candidatePaths.containsKey("url") || supportedTwoStep)) {
                                        template = candidate;
                                        resp = candidateResp;
                                        paths = candidatePaths;
                                        detectedType = candidateType;
                                        diagnostics = buildSniffDiagnostics(rawUrl, currentKeyword, candidate, candidatePaths, candidateResp);
                                        if (diagnostics != null && isClearlyIncompleteAudioUrl(diagnostics.get("sample_url_raw"))) {
                                            showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("识别到的播放链接只有流媒体域名，缺少具体音频文件地址，这条接口当前还不能直接点歌", rawUrl, currentKeyword));
                                            return;
                                        }
                                        if (diagnostics != null && resolverSource != null && !resolverSource.isEmpty()) diagnostics.put("resolver_source", resolverSource);
                                        finalKeyword = currentKeyword;
                                        if (k == 0 || !shouldRetrySniffWithAnotherKeyword(diagnostics)) break outer;
                                    }
                                    if (template == null) {
                                        template = candidate;
                                        resp = candidateResp;
                                        paths = candidatePaths;
                                        detectedType = candidateType;
                                    }
                                }
                            }
                            keyword = finalKeyword;
                            if (template == null) {
                                if (failureHint != null && !failureHint.isEmpty()) {
                                    showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("接口本身返回错误: " + failureHint, rawUrl, keyword));
                                    return;
                                }
                                if (looksLikeLinkOnlyApi(rawUrl)) {
                                    showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("这个接口更像是歌曲直链解析接口，需要传歌曲链接，不适合直接按歌名点歌", rawUrl, keyword));
                                } else {
                                    showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("接口没有返回可识别结果，请检查链接是否可访问，或补上歌名参数后再试", rawUrl, keyword));
                                }
                                return;
                            }
                            if (template.indexOf("{keyword}") < 0) {
                                showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("没有自动识别出歌名占位，当前链接仍然是固定歌曲链接，保存后会一直搜索测试歌曲", rawUrl, keyword));
                                return;
                            }
                            if (paths == null || paths.isEmpty() || !paths.containsKey("name")) {
                                showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("没有识别到歌名字段，请确认接口返回的是 JSON 数据，而且结果里包含搜索歌曲名称", rawUrl, keyword));
                                return;
                            }
                            String resolverSource = inferSourceKeyFromTemplate(rawUrl, template);
                            if (!paths.containsKey("url") && !("二段式聚合详情型".equals(detectedType) && isSupportedTwoStepCandidate(resolverSource, paths))) {
                                showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("没有识别到播放链接字段，语音点歌和卡片点歌都无法工作", rawUrl, keyword));
                                return;
                            }
                            sniffCache.clear();
                            sniffCache.putAll(paths);
                            sniffCache.put("template", template);
                            sniffCache.put("keyword", keyword);
                            if (diagnostics != null) sniffCache.putAll(diagnostics);
                            sniffCache.put("sniff_ok", "1");
                            if (detectedType != null) sniffCache.put("api_type", detectedType);
                            showSniffResult(sniffResultTv, sniffCache, buildSniffSuccessText(rawUrl, template, paths, resp, diagnostics));
                        } catch (Throwable e) {
                            showSniffResult(sniffResultTv, sniffCache, buildSniffFailText("嗅探异常: " + e.getMessage(), rawUrl, keyword));
                        }
                    }
                }).start();
            }
        });

        rootLayout.addView(card);
        scrollView.addView(rootLayout);

        final AlertDialog dialog = dg_buildCommonAlertDialog(getTopActivity(), sourceName + " 接口替换", scrollView,
            "💾 保存配置", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    String rawUrl = urlEditText.getText().toString().trim();
                    if (rawUrl.isEmpty()) {
                        clearApiConfig(sourceKey);
                    } else {
                        if (!"1".equals(sniffCache.get("sniff_ok"))) {
                            Toast.makeText(getTopActivity(), "请先完成嗅探成功后再保存", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String keyword = sniffCache.containsKey("keyword") ? sniffCache.get("keyword") : extractKeywordFromUrl(rawUrl);
                        if (keyword == null || keyword.isEmpty()) keyword = SNIFF_TEST_KEYWORD;
                        String template = sniffCache.containsKey("template") ? sniffCache.get("template") : autoCreateUrlTemplate(rawUrl, keyword);
                        putString(API_URL_KEY_PREFIX + sourceKey, template);
                        if (sniffCache.containsKey("name")) putString(API_NAME_PATH_KEY_PREFIX + sourceKey, sniffCache.get("name"));
                        if (sniffCache.containsKey("singer")) putString(API_SINGER_PATH_KEY_PREFIX + sourceKey, sniffCache.get("singer"));
                        if (sniffCache.containsKey("url")) putString(API_URL_PATH_KEY_PREFIX + sourceKey, sniffCache.get("url"));
                        if (sniffCache.containsKey("pic")) putString(API_PIC_PATH_KEY_PREFIX + sourceKey, sniffCache.get("pic"));
                        if (sniffCache.containsKey("lyric")) putString(API_LYRIC_PATH_KEY_PREFIX + sourceKey, sniffCache.get("lyric"));
                        if (sniffCache.containsKey("api_type")) putString(API_TYPE_KEY_PREFIX + sourceKey, sniffCache.get("api_type"));
                        if (sniffCache.containsKey("resolver_source")) putString(API_RESOLVER_SOURCE_KEY_PREFIX + sourceKey, sniffCache.get("resolver_source"));
                        if (sniffCache.containsKey("voice_state")) putString(API_VOICE_STATE_KEY_PREFIX + sourceKey, sniffCache.get("voice_state"));
                        if (sniffCache.containsKey("id")) putString(API_ID_PATH_KEY_PREFIX + sourceKey, sniffCache.get("id"));
                        if (sniffCache.containsKey("hash")) putString(API_HASH_PATH_KEY_PREFIX + sourceKey, sniffCache.get("hash"));
                        if (sniffCache.containsKey("rid")) putString(API_RID_PATH_KEY_PREFIX + sourceKey, sniffCache.get("rid"));
                        String customName = nameEditText.getText().toString().trim();
                        putString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, customName);
                    }
                    updateApiReplaceButtonText(apiReplaceBtn, sourceKey, sourceName);
                    d.dismiss();
                }
            },
            "↩ 恢复默认", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    clearApiConfig(sourceKey);
                    urlEditText.setText("");
                    nameEditText.setText("");
                    updateApiReplaceButtonText(apiReplaceBtn, sourceKey, sourceName);
                    sniffResultTv.setText("已恢复默认接口");
                    sniffResultTv.setVisibility(View.VISIBLE);
                }
            },
            "❌ 取消", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                }
            });
        dialog.show();
    } catch (Exception e) {}
}

private void showSniffResult(final TextView tv, final Map<String, String> cache, final String text) {
    new Handler(Looper.getMainLooper()).post(new Runnable() {
        public void run() {
            tv.setText(text);
            tv.setVisibility(View.VISIBLE);
        }
    });
}

private void updateApiReplaceButtonText(final Button btn, final String sourceKey, final String sourceName) {
    if (btn == null) return;
    String customName = getString(API_CUSTOM_NAME_KEY_PREFIX + sourceKey, "");
    boolean hasCustomApi = !getString(API_URL_KEY_PREFIX + sourceKey, "").isEmpty();
    String text = hasCustomApi ? "⚙ " + (customName.isEmpty() ? sourceName : customName) + " (已替换)" : "⚙ 替换" + sourceName + "接口";
    btn.setText(text);
}

private String[] buildSniffTemplates(String rawUrl, String keyword) {
    java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
    String[] presetTemplates = buildHostPresetTemplates(rawUrl, keyword);
    for (int i = 0; i < presetTemplates.length; i++) {
        if (presetTemplates[i] != null && !presetTemplates[i].isEmpty()) set.add(presetTemplates[i]);
    }
    String direct = autoCreateUrlTemplate(rawUrl, keyword);
    if (direct != null && !direct.isEmpty()) set.add(direct);
    if (hasSearchKeywordParam(rawUrl) || (direct != null && hasSearchKeywordParam(direct))) {
        return set.toArray(new String[0]);
    }
    String[] suffixes = new String[] {
        "msg={keyword}&a=10&n=1&br=1",
        "msg={keyword}&a=10&n=1",
        "msg={keyword}&n=1&br=1",
        "msg={keyword}&n=1&br=1",
        "msg={keyword}&n=1",
        "msg={keyword}&limit=1",
        "msg={keyword}&num=1",
        "keyword={keyword}&n=1",
        "keyword={keyword}&limit=1",
        "query={keyword}&n=1",
        "query={keyword}&limit=1",
        "wd={keyword}&n=1",
        "wd={keyword}&limit=1",
        "name={keyword}&n=1",
        "name={keyword}&limit=1",
        "music={keyword}&n=1",
        "music={keyword}&limit=1",
        "q={keyword}&n=1",
        "q={keyword}&limit=1",
        "s={keyword}&n=1",
        "song={keyword}&n=1",
        "songname={keyword}&n=1",
        "input={keyword}&n=1",
        "text={keyword}&n=1",
        "msg={keyword}&type=json&n=1"
    };
    String join = rawUrl.indexOf('?') >= 0 ? "&" : "?";
    for (int i = 0; i < suffixes.length; i++) {
        set.add(rawUrl + join + suffixes[i]);
    }
    if (looksLikeRootDomain(rawUrl)) {
        String origin = extractUrlOrigin(rawUrl);
        if (origin != null && !origin.isEmpty()) {
            String[] commonMusicPaths = new String[] {
                "/API/kwyy/api.php?msg={keyword}&a=10&n=1",
                "/API/kwyy/api.php?msg={keyword}&n=1",
                "/API/kwyy/api.php?msg={keyword}&n=1&br=1",
                "/API/kwyy/api.php?msg={keyword}&limit=1",
                "/api/Kuwo?msg={keyword}&n=1&br=1",
                "/api/Kuwo?msg={keyword}&n=1",
                "/api/kuwo?msg={keyword}&n=1&br=1",
                "/api/kuwo?msg={keyword}&n=1",
                "/api/kuwo?wd={keyword}&n=1",
                "/api/Kuwo?wd={keyword}&n=1",
                "/api/music?msg={keyword}&n=1",
                "/api/music?keyword={keyword}&n=1",
                "/api/music?q={keyword}&n=1",
                "/music/kw.php?msg={keyword}&n=1",
                "/music/kw.php?msg={keyword}&a=10&n=1",
                "/kwyy/api.php?msg={keyword}&n=1",
                "/kwyy/api.php?msg={keyword}&a=10&n=1",
                "/api.php?msg={keyword}&n=1",
                "/api.php?wd={keyword}&n=1"
            };
            for (int i = 0; i < commonMusicPaths.length; i++) {
                set.add(origin + commonMusicPaths[i]);
            }
        }
    }
    return set.toArray(new String[0]);
}

private boolean hasSearchKeywordParam(String rawUrl) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
    try {
        int qIdx = rawUrl.indexOf('?');
        if (qIdx < 0 || qIdx >= rawUrl.length() - 1) return false;
        String query = rawUrl.substring(qIdx + 1).toLowerCase();
        String[] params = query.split("&");
        for (int i = 0; i < params.length; i++) {
            String[] kv = params[i].split("=", 2);
            if (kv.length != 2) continue;
            String key = kv[0] == null ? "" : kv[0].trim();
            if (key.equals("msg") || key.equals("keyword") || key.equals("query") || key.equals("wd") || key.equals("song") || key.equals("songname") || key.equals("music") || key.equals("name") || key.equals("text") || key.equals("q") || key.equals("all")) {
                return true;
            }
        }
    } catch (Throwable ignored) {}
    return false;
}

private String[] buildHostPresetTemplates(String rawUrl, String keyword) {
    java.util.ArrayList<String> list = new java.util.ArrayList<String>();
    String host = extractUrlHost(rawUrl);
    String origin = extractUrlOrigin(rawUrl);
    if (host == null || origin == null) return new String[0];
    host = host.toLowerCase();
    if (host.indexOf("yx520.ltd") >= 0) {
        list.add(origin + "/API/kwyy/api.php?msg={keyword}&a=10&n=1");
        list.add(origin + "/API/kwyy/api.php?msg={keyword}&n=1");
    }
    if (host.indexOf("oiapi.net") >= 0) {
        list.add(origin + "/api/Kuwo?msg={keyword}&n=1&br=1");
        list.add(origin + "/api/Kuwo?msg={keyword}&n=1");
    }
    if (host.indexOf("52vmy.cn") >= 0) {
        list.add(origin + "/api/music/qq?msg={keyword}&n=1");
        list.add(origin + "/api/music/qq?msg={keyword}&n=1&br=1");
    }
    return list.toArray(new String[0]);
}

private String[] buildSniffKeywordCandidates(String firstKeyword) {
    java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
    if (firstKeyword != null && !firstKeyword.trim().isEmpty()) set.add(firstKeyword.trim());
    set.add(SNIFF_TEST_KEYWORD);
    set.add("稻香");
    return set.toArray(new String[0]);
}

private boolean shouldRetrySniffWithAnotherKeyword(Map<String, String> diagnostics) {
    if (diagnostics == null) return false;
    String previewName = diagnostics.get("preview_name");
    String previewSinger = diagnostics.get("preview_singer");
    if (previewName != null && ("keyword".equalsIgnoreCase(previewName.trim()) || "test".equalsIgnoreCase(previewName.trim()))) return true;
    if (previewSinger != null && ("keyword".equalsIgnoreCase(previewSinger.trim()) || "test".equalsIgnoreCase(previewSinger.trim()))) return true;
    return false;
}

private boolean looksLikeLinkOnlyApi(String rawUrl) {
    if (rawUrl == null) return false;
    String lower = rawUrl.toLowerCase();
    return lower.indexOf("link=") >= 0 || lower.indexOf("url=") >= 0 || lower.indexOf("hash=") >= 0;
}

private boolean hasPinnedSongDetailLink(String rawUrl) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
    try {
        int qIdx = rawUrl.indexOf('?');
        if (qIdx < 0 || qIdx >= rawUrl.length() - 1) return false;
        String query = rawUrl.substring(qIdx + 1);
        String[] params = query.split("&");
        for (int i = 0; i < params.length; i++) {
            String[] kv = params[i].split("=", 2);
            if (kv.length != 2) continue;
            String key = kv[0] == null ? "" : kv[0].toLowerCase();
            String value = java.net.URLDecoder.decode(kv[1], "UTF-8");
            String lowerValue = value == null ? "" : value.toLowerCase();
            if (!(key.contains("link") || key.contains("url"))) continue;
            if (lowerValue.startsWith("http://") || lowerValue.startsWith("https://")) return true;
            if (lowerValue.indexOf("songdetail") >= 0 || lowerValue.indexOf("/song/") >= 0 || lowerValue.indexOf("/songdetail/") >= 0) return true;
        }
    } catch (Throwable ignored) {}
    return false;
}

private boolean looksLikeRootDomain(String rawUrl) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
    try {
        java.net.URL url = new java.net.URL(rawUrl);
        String path = url.getPath();
        return path == null || path.trim().isEmpty() || "/".equals(path.trim());
    } catch (Throwable ignored) {}
    return false;
}

private String extractUrlOrigin(String rawUrl) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return null;
    try {
        java.net.URL url = new java.net.URL(rawUrl);
        int port = url.getPort();
        if (port > 0) return url.getProtocol() + "://" + url.getHost() + ":" + port;
        return url.getProtocol() + "://" + url.getHost();
    } catch (Throwable ignored) {}
    return null;
}

private String buildSniffFailText(String reason, String rawUrl, String keyword) {
    StringBuilder sb = new StringBuilder();
    sb.append("嗅探评测\n");
    sb.append("结果: 不可用\n");
    sb.append("原因: ").append(reason).append("\n\n");
    if (hasPinnedSongDetailLink(rawUrl)) {
        sb.append("接口类型: 固定歌曲链接解析型\n\n");
    }
    sb.append("给你的建议:\n");
    sb.append("1. 换一条完整的可访问接口链接再测试\n");
    sb.append("2. 链接里最好直接带歌名，例如 偏爱\n");
    sb.append("3. 接口返回内容最好是 JSON 格式\n");
    String manualTips = buildManualParamTips(rawUrl, keyword);
    if (manualTips != null && !manualTips.isEmpty()) {
        sb.append("\n手动补全参考:\n");
        sb.append(manualTips);
    }
    return sb.toString();
}

private String buildManualParamTips(String rawUrl, String keyword) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return "";
    String base = rawUrl.trim();
    String testKeyword = keyword == null || keyword.trim().isEmpty() ? SNIFF_TEST_KEYWORD : keyword.trim();
    StringBuilder sb = new StringBuilder();
    sb.append("1. 可直接复制这一行测试：\n");
    sb.append(rebuildUrlWithParams(base, new String[][] {
        {"msg", testKeyword},
        {"n", "1"},
        {"br", "1"}
    })).append("\n\n");
    sb.append("2. 也可直接复制这一行测试：\n");
    sb.append(rebuildUrlWithParams(base, new String[][] {
        {"msg", testKeyword},
        {"a", "10"},
        {"n", "1"}
    })).append("\n\n");
    sb.append("3. 如果接口习惯用其他参数名，可直接复制：\n");
    sb.append(rebuildUrlWithParams(base, new String[][] {
        {"keyword", testKeyword},
        {"n", "1"}
    })).append("\n");
    sb.append(rebuildUrlWithParams(base, new String[][] {
        {"wd", testKeyword},
        {"n", "1"}
    })).append("\n");
    if (looksLikeRootDomain(base)) {
        String origin = extractUrlOrigin(base);
        if (origin != null && !origin.isEmpty()) {
            sb.append("\n4. 如果只是网站根地址，可直接复制这些常见路径测试：\n");
            sb.append(origin).append("/API/kwyy/api.php?msg=").append(testKeyword).append("&a=10&n=1\n");
            sb.append(origin).append("/api/Kuwo?msg=").append(testKeyword).append("&n=1&br=1\n");
            sb.append(origin).append("/api/music?msg=").append(testKeyword).append("&n=1\n");
        }
    }
    return sb.toString();
}

private String rebuildUrlWithParams(String rawUrl, String[][] overrides) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return "";
    try {
        int qIdx = rawUrl.indexOf('?');
        String base = qIdx >= 0 ? rawUrl.substring(0, qIdx) : rawUrl;
        String query = qIdx >= 0 && qIdx < rawUrl.length() - 1 ? rawUrl.substring(qIdx + 1) : "";
        java.util.LinkedHashMap<String, String> params = new java.util.LinkedHashMap<String, String>();
        if (!query.isEmpty()) {
            String[] pairs = query.split("&");
            for (int i = 0; i < pairs.length; i++) {
                String pair = pairs[i];
                if (pair == null || pair.trim().isEmpty()) continue;
                String[] kv = pair.split("=", 2);
                String key = kv[0] == null ? "" : kv[0].trim();
                if (key.isEmpty()) continue;
                String value = kv.length > 1 ? kv[1] : "";
                if (!params.containsKey(key)) params.put(key, value);
            }
        }
        if (overrides != null) {
            for (int i = 0; i < overrides.length; i++) {
                String[] item = overrides[i];
                if (item == null || item.length < 2) continue;
                String key = item[0];
                String value = item[1] == null ? "" : item[1];
                params.put(key, URLEncoder.encode(value, "UTF-8"));
            }
        }
        if (params.isEmpty()) return base;
        StringBuilder sb = new StringBuilder(base).append("?");
        boolean first = true;
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (!first) sb.append("&");
            first = false;
            sb.append(e.getKey()).append("=").append(e.getValue() == null ? "" : e.getValue());
        }
        return sb.toString();
    } catch (Throwable ignored) {}
    return rawUrl;
}

private String detectApiFailureHint(String resp) {
    if (resp == null) return null;
    String text = resp.trim();
    if (text.isEmpty()) return null;
    if (text.indexOf("Too many connections") >= 0 || text.indexOf("数据库连接失败") >= 0) {
        return "接口服务端数据库连接失败或连接数已满";
    }
    if (text.indexOf("请至少输入歌名") >= 0) {
        return "接口缺少歌名参数";
    }
    if (text.indexOf("找不到可用的播放地址") >= 0) {
        return "接口没有解析到可播放音频地址";
    }
    if (text.indexOf("403") >= 0 && text.indexOf("error") >= 0) {
        return "接口请求被拒绝或上游资源不可用";
    }
    return null;
}

private String extractUrlHost(String rawUrl) {
    if (rawUrl == null || rawUrl.trim().isEmpty()) return null;
    try {
        return new java.net.URL(rawUrl).getHost();
    } catch (Throwable ignored) {}
    return null;
}

private String buildSniffSuccessText(String rawUrl, String template, Map<String, String> paths, String jsonStr, Map<String, String> diagnostics) {
    StringBuilder sb = new StringBuilder();
    boolean hasSinger = paths.containsKey("singer");
    boolean hasPic = paths.containsKey("pic");
    boolean hasLyric = paths.containsKey("lyric");
    String apiType = diagnostics != null && diagnostics.containsKey("api_type") ? diagnostics.get("api_type") : detectApiType(rawUrl, template, paths, jsonStr);
    String sampleName = getSampleValue(jsonStr, paths.get("name"));
    String sampleSinger = getSampleValue(jsonStr, paths.get("singer"));
    String sampleUrl = diagnostics != null && diagnostics.containsKey("resolved_url") ? diagnostics.get("resolved_url") : getSampleValue(jsonStr, paths.get("url"));
    String samplePic = getSampleValue(jsonStr, paths.get("pic"));
    String sampleLyric = getSampleValue(jsonStr, paths.get("lyric"));
    sb.append("嗅探评测\n");
    sb.append("结果: 可用\n");
    if ("二段式聚合详情型".equals(apiType)) sb.append("原因: 已识别到歌名字段和二段式取链标识，保存后会自动二次取链。\n\n");
    else sb.append("原因: 已识别到歌名字段和播放链接字段，点歌最关键的数据已经齐全。\n\n");
    sb.append("接口类型: ").append(apiType).append("\n\n");
    if (diagnostics != null) {
        sb.append("保存前实测:\n");
        sb.append("结果质量: ").append(diagnostics.get("quality_text")).append("\n");
        sb.append("最终歌名预览: ").append(diagnostics.get("preview_name")).append("\n");
        sb.append("最终歌手预览: ").append(diagnostics.get("preview_singer")).append("\n");
        sb.append("语音支持: ").append(diagnostics.get("voice_text")).append("\n");
        sb.append("音频格式: ").append(diagnostics.get("audio_format")).append("\n\n");
        if ("fail".equals(diagnostics.get("voice_state"))) {
            sb.append("保存建议: 可保存为仅卡片接口。语音点歌时系统会自动尝试其他可发语音的平台。\n\n");
        }
    }
    sb.append("接口模板:\n");
    sb.append(template).append("\n\n");
    sb.append("字段说明:\n");
    sb.append("歌名字段: ").append(paths.get("name")).append("\n");
    sb.append("测试提取值: ").append(sampleName).append("\n");
    sb.append("用途: 系统用它显示歌曲名字\n\n");
    if (hasSinger) {
        sb.append("歌手字段: ").append(paths.get("singer")).append("\n");
        sb.append("测试提取值: ").append(sampleSinger).append("\n");
        sb.append("用途: 系统用它显示歌手名字\n\n");
    } else {
        sb.append("歌手字段: 未识别\n");
        sb.append("影响: 还能用，只是歌手信息可能为空\n\n");
    }
    if (paths.containsKey("url")) {
        sb.append("播放链接字段: ").append(paths.get("url")).append("\n");
        sb.append("测试提取值: ").append(sampleUrl).append("\n");
        sb.append("用途: 卡片点歌和语音点歌都会用这个链接\n\n");
    } else {
        if (paths.containsKey("rid")) sb.append("RID字段: ").append(paths.get("rid")).append("\n");
        if (paths.containsKey("hash")) sb.append("Hash字段: ").append(paths.get("hash")).append("\n");
        if (paths.containsKey("id")) sb.append("ID字段: ").append(paths.get("id")).append("\n");
        sb.append("二次取链预览: ").append(sampleUrl).append("\n");
        sb.append("用途: 保存后系统会先拿标识，再自动补出最终音频链接\n\n");
    }
    if (hasPic) {
        sb.append("封面字段: ").append(paths.get("pic")).append("\n");
        sb.append("测试提取值: ").append(samplePic).append("\n");
        sb.append("用途: 音乐卡片封面显示\n\n");
    } else {
        sb.append("封面字段: 未识别\n");
        sb.append("影响: 还能用，只是卡片封面可能不完整\n\n");
    }
    if (hasLyric) {
        sb.append("歌词字段: ").append(paths.get("lyric")).append("\n");
        sb.append("测试提取值: ").append(sampleLyric).append("\n");
        sb.append("用途: 音乐卡片歌词展示\n\n");
    } else {
        sb.append("歌词字段: 未识别\n");
        sb.append("影响: 还能用，只是歌词可能为空\n\n");
    }
    sb.append("下一步:\n");
    sb.append("确认这些内容没有问题后，点击下方「保存配置」即可启用这个接口");
    return sb.toString();
}

private String detectApiType(String rawUrl, String template, Map<String, String> paths, String jsonStr) {
    String source = (template == null || template.isEmpty()) ? rawUrl : template;
    String lower = source == null ? "" : source.toLowerCase();
    if (lower.indexOf("link=") >= 0 || lower.indexOf("hash=") >= 0) return "歌曲直链解析型";
    if (looksLikeTwoStepApi(jsonStr, paths)) return "二段式聚合详情型";
    if (lower.indexOf("msg=") >= 0 || lower.indexOf("keyword=") >= 0 || lower.indexOf("query=") >= 0 || lower.indexOf("wd=") >= 0 || lower.indexOf("song=") >= 0) return "按歌名搜索型";
    return "通用音乐接口";
}

private boolean looksLikeTwoStepApi(String jsonStr, Map<String, String> paths) {
    if (jsonStr == null || jsonStr.isEmpty()) return false;
    if (paths != null && paths.containsKey("url")) return false;
    try {
        Object root = safeParseJson(jsonStr);
        Map<String, String> allPaths = flattenJson(root, "");
        boolean hasId = false;
        boolean hasHash = false;
        boolean hasRid = false;
        boolean hasMid = false;
        for (Map.Entry<String, String> e : allPaths.entrySet()) {
            String key = e.getKey().toLowerCase();
            if (key.endsWith(".id") || key.indexOf("songid") >= 0 || key.indexOf("musicid") >= 0) hasId = true;
            if (key.indexOf("hash") >= 0) hasHash = true;
            if (key.indexOf("rid") >= 0) hasRid = true;
            if (key.indexOf("mid") >= 0) hasMid = true;
        }
        return hasHash || hasRid || hasMid || hasId;
    } catch (Throwable ignored) {}
    return false;
}

private Map<String, String> buildSniffDiagnostics(String rawUrl, String keyword, String template, Map<String, String> paths, String jsonStr) {
    Map<String, String> result = new HashMap<String, String>();
    Object root = safeParseJson(jsonStr);
    String sampleName = getSampleValue(jsonStr, paths.get("name"));
    String sampleSinger = getSampleValue(jsonStr, paths.get("singer"));
    String sampleUrl = optByPathStr(root, paths.get("url"));
    if (sampleUrl == null || sampleUrl.trim().isEmpty()) sampleUrl = getSampleValue(jsonStr, paths.get("url"));
    String apiType = detectApiType(rawUrl, template, paths, jsonStr);
    String sourceKey = inferSourceKeyFromTemplate(rawUrl, template);
    if (sourceKey != null && !sourceKey.isEmpty()) result.put("resolver_source", sourceKey);
    if ((sampleUrl == null || "未识别".equals(sampleUrl) || "空值".equals(sampleUrl)) && "二段式聚合详情型".equals(apiType)) {
        Map<String, String> resolved = resolveTwoStepTrackForSniff(sourceKey, root, paths, sampleName);
        String resolvedUrl = resolved.get("url");
        if (resolvedUrl != null && !resolvedUrl.isEmpty()) {
            sampleUrl = resolvedUrl;
            result.put("resolved_url", resolvedUrl);
        }
    }
    if (sampleUrl != null && !sampleUrl.isEmpty()) result.put("sample_url_raw", sampleUrl);
    String previewName = normalizeConfiguredSongName(sampleName, keyword);
    String previewSinger = (sampleSinger == null || sampleSinger.trim().isEmpty() || "未识别".equals(sampleSinger) || "空值".equals(sampleSinger)) ? "未识别" : sampleSinger;
    int qualityScore = scoreResultQuality(keyword, previewName, previewSinger);
    String qualityText = qualityScore >= 85 ? "高" : (qualityScore >= 60 ? "中" : "低");
    Map<String, String> audioProbe = probeAudioUrl(sampleUrl);
    if ((sampleUrl == null || sampleUrl.isEmpty() || "未识别".equals(sampleUrl) || "空值".equals(sampleUrl)) && "kugou".equals(sourceKey) && "二段式聚合详情型".equals(apiType)) {
        audioProbe.put("state", "unknown");
        audioProbe.put("text", "待实测");
        if ("未知".equals(audioProbe.get("format"))) audioProbe.put("format", "待确认");
    }
    result.put("api_type", apiType);
    result.put("preview_name", previewName == null || previewName.isEmpty() ? "未识别" : previewName);
    result.put("preview_singer", previewSinger);
    result.put("quality_score", String.valueOf(qualityScore));
    result.put("quality_text", qualityText + "(" + qualityScore + ")");
    result.put("voice_state", audioProbe.get("state"));
    result.put("voice_text", audioProbe.get("text"));
    result.put("audio_format", audioProbe.get("format"));
    return result;
}

private String inferSourceKeyFromTemplate(String rawUrl, String template) {
    String source = (template == null || template.isEmpty()) ? rawUrl : template;
    String lower = source == null ? "" : source.toLowerCase();
    if (lower.indexOf("kuwo") >= 0 || lower.indexOf("kwyy") >= 0 || lower.indexOf("kw.php") >= 0) return "kuwo";
    if (lower.indexOf("kugou") >= 0 || lower.indexOf("kg") >= 0) return "kugou";
    return "";
}

private int scoreResultQuality(String keyword, String songName, String singer) {
    int score = 50;
    String keyNorm = normalizeLooseText(keyword);
    String nameNorm = normalizeLooseText(songName);
    if (!keyNorm.isEmpty() && !nameNorm.isEmpty()) {
        if (nameNorm.equals(keyNorm)) score += 35;
        else if (nameNorm.indexOf(keyNorm) >= 0 || keyNorm.indexOf(nameNorm) >= 0) score += 20;
        else score -= 25;
    }
    String lowerName = songName == null ? "" : songName.toLowerCase();
    if (lowerName.indexOf("dj") >= 0) score -= 20;
    if (songName != null && (songName.indexOf("伴奏") >= 0 || songName.indexOf("剪辑版") >= 0 || songName.indexOf("现场版") >= 0 || songName.indexOf("翻唱") >= 0)) score -= 20;
    if (looksLikeSongListText(songName) || looksLikeMultiSongTitle(songName)) score -= 30;
    if (singer != null && !singer.isEmpty() && !"未识别".equals(singer)) score += 10;
    if (score < 0) score = 0;
    if (score > 100) score = 100;
    return score;
}

private Map<String, String> probeAudioUrl(String sampleUrl) {
    Map<String, String> result = new HashMap<String, String>();
    result.put("state", "unknown");
    result.put("text", "未校验");
    result.put("format", "未知");
    if (sampleUrl == null || sampleUrl.isEmpty() || "未识别".equals(sampleUrl) || "空值".equals(sampleUrl)) {
        result.put("state", "fail");
        result.put("text", "失败");
        return result;
    }
    if (isClearlyIncompleteAudioUrl(sampleUrl)) {
        result.put("state", "fail");
        result.put("text", "失败");
        return result;
    }
    String lower = sampleUrl.toLowerCase();
    if (lower.indexOf(".mp3") >= 0) result.put("format", "mp3");
    else if (lower.indexOf(".flac") >= 0) result.put("format", "flac");
    else if (lower.indexOf(".m4a") >= 0) result.put("format", "m4a");
    else if (lower.indexOf(".ogg") >= 0) result.put("format", "ogg");
    else if (lower.indexOf(".aac") >= 0) result.put("format", "aac");
    else if (lower.indexOf(".wav") >= 0) result.put("format", "wav");
    try {
        Request.Builder builder = new Request.Builder().url(sampleUrl).head();
        Response response = dgClient.newCall(builder.build()).execute();
        String contentType = response.header("Content-Type");
        String finalUrl = response.request() == null || response.request().url() == null ? sampleUrl : response.request().url().toString();
        response.close();
        if (contentType != null && contentType.toLowerCase().indexOf("audio") >= 0) {
            result.put("state", "ok");
            result.put("text", "支持");
            if ("未知".equals(result.get("format"))) result.put("format", contentType);
            return result;
        }
        if ("未知".equals(result.get("format"))) {
            String guessedFormat = detectAudioFormatByUrl(finalUrl);
            if (!"未知".equals(guessedFormat)) result.put("format", guessedFormat);
        }
        if (contentType != null && contentType.toLowerCase().indexOf("text/html") >= 0) {
            result.put("state", "fail");
            result.put("text", "失败");
            return result;
        }
    } catch (Throwable ignored) {}
    try {
        Request request = new Request.Builder()
            .url(sampleUrl)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .header("Accept", "*/*")
            .header("Range", "bytes=0-2047")
            .get()
            .build();
        Response response = dgClient.newCall(request).execute();
        String contentType = response.header("Content-Type");
        String finalUrl = response.request() == null || response.request().url() == null ? sampleUrl : response.request().url().toString();
        if (contentType != null && contentType.toLowerCase().indexOf("audio") >= 0) {
            result.put("state", "ok");
            result.put("text", "支持");
            if ("未知".equals(result.get("format"))) result.put("format", contentType);
            response.close();
            return result;
        }
        if ("未知".equals(result.get("format"))) {
            String guessedFormat = detectAudioFormatByUrl(finalUrl);
            if (!"未知".equals(guessedFormat)) result.put("format", guessedFormat);
        }
        if (response.isSuccessful() && response.body() != null) {
            byte[] probeBytes = response.body().bytes();
            if (probeBytes != null && probeBytes.length > 512) {
                result.put("state", "ok");
                result.put("text", "支持");
                if ("未知".equals(result.get("format"))) result.put("format", "音频流");
                response.close();
                return result;
            }
        }
        response.close();
    } catch (Throwable ignored) {}
    if (!"未知".equals(result.get("format"))) {
        result.put("state", "ok");
        result.put("text", "支持");
        return result;
    }
    result.put("text", "待确认");
    return result;
}

private boolean isClearlyIncompleteAudioUrl(String sampleUrl) {
    if (sampleUrl == null) return false;
    String text = sampleUrl.trim();
    if (text.isEmpty() || "未识别".equals(text) || "空值".equals(text)) return false;
    try {
        java.net.URL url = new java.net.URL(text);
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase();
        String path = url.getPath() == null ? "" : url.getPath().trim();
        String query = url.getQuery() == null ? "" : url.getQuery().trim();
        if (path.isEmpty() || "/".equals(path)) {
            if (host.indexOf("stream.qqmusic.qq.com") >= 0 || host.indexOf("qqmusic.qq.com") >= 0) return true;
            if (query.isEmpty()) return true;
        }
    } catch (Throwable ignored) {}
    return false;
}

private String detectAudioFormatByUrl(String url) {
    if (url == null || url.isEmpty()) return "未知";
    String lower = url.toLowerCase();
    if (lower.indexOf(".mp3") >= 0) return "mp3";
    if (lower.indexOf(".flac") >= 0) return "flac";
    if (lower.indexOf(".m4a") >= 0) return "m4a";
    if (lower.indexOf(".ogg") >= 0) return "ogg";
    if (lower.indexOf(".aac") >= 0) return "aac";
    if (lower.indexOf(".wav") >= 0) return "wav";
    if (lower.indexOf(".m3u8") >= 0) return "m3u8";
    return "未知";
}

private String getSampleValue(String jsonStr, String path) {
    if (path == null || path.isEmpty()) return "未识别";
    try {
        Object root = safeParseJson(jsonStr);
        String val = optByPathStr(root, path);
        if (val == null || val.isEmpty()) return "空值";
        val = val.replace("\n", " ").replace("\r", " ").trim();
        if (val.length() > 80) return val.substring(0, 80) + "...";
        return val;
    } catch (Throwable ignored) {}
    return "读取失败";
}

private final OkHttpClient dgClient = new OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(30))
        .callTimeout(Duration.ofSeconds(30))
        .readTimeout(Duration.ofSeconds(30))
        .build();

private void addHeaders(Request.Builder builder, Map header) {
    if (header != null) {
        for (Object key : header.keySet()) {
            builder.addHeader((String)key, (String)header.get(key));
        }
    }
}

private String executeRequest(Request.Builder builder) {
    try {
        Response response = dgClient.newCall(builder.build()).execute();
        return response.body().string();
    } catch (IOException e) {
        return null;
    }
}

public String get(String url, Map header) {
    Request.Builder builder = new Request.Builder().url(url).get();
    addHeaders(builder, header);
    return executeRequest(builder);
}

public String post(String url, String data, Map header) {
    String mediaType = (header != null && header.containsKey("Content-Type")) ?
            header.get("Content-Type").toString() : "application/json";
    RequestBody body = RequestBody.create(MediaType.parse(mediaType), data);
    Request.Builder builder = new Request.Builder().url(url).post(body);
    addHeaders(builder, header);
    return executeRequest(builder);
}

public void dgPutString(String setName, String itemName, String value) {
    putString("scope_" + setName + "_" + itemName, value);
}

public String dgGetString(String setName, String itemName, String defaultValue) {
    return getString("scope_" + setName + "_" + itemName, defaultValue);
}

public void dgPutInt(String setName, String itemName, int value) {
    putInt("scope_" + setName + "_" + itemName, value);
}

public int dgGetInt(String setName, String itemName, int defaultValue) {
    return getInt("scope_" + setName + "_" + itemName, defaultValue);
}
