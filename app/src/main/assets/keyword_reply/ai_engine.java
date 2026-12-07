// ai_engine.java - AI助手 v2.0 引擎（由 /workspace/AI助手/AI助手.java 适配 HChat 生成）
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
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.ScrollView;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
import android.view.ViewGroup;
import android.app.Activity;
import android.text.InputType;
import android.widget.BaseAdapter;
import android.widget.Switch;
import android.widget.RadioButton;
import android.widget.CompoundButton;

import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.media.MediaPlayer;

import org.json.JSONObject;
import org.json.JSONArray;
import okhttp3.MediaType;
import okhttp3.RequestBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.text.SimpleDateFormat;
import com.alibaba.fastjson2.JSON;

import com.tencent.mm.opensdk.modelmsg.WXMediaMessage;
import com.tencent.mm.opensdk.modelmsg.WXMusicObject;

// ==================== 全局变量与配置 ====================
private List aiSCachedFriendList = null;
private List aiSCachedGroupList = null;
private String myWxid = "";

private final String CONFIG_FILE = "rose_ai_config";
private final String JAVA_PATH = pluginDir;

private final String KEY_API_URL = "rai_custom_api_url";
private final String KEY_MODEL_NAME = "rai_custom_model_name";
private final String KEY_API_KEY = "rai_deepseek_api_key";
private final String KEY_PROBABILITY = "rai_random_probability";
private final String KEY_CUSTOM_PERSONA = "rai_user_custom_persona";
private final String KEY_BOT_NAME = "rai_bot_custom_name";

private final String KEY_CONTEXT_LEN = "rai_context_length";
private final String KEY_CONTEXT_EXPIRE = "rai_context_expire_minutes";
private final String KEY_TYPING_DELAY = "rai_typing_delay_per_char";
private final String KEY_MULTI_PROB = "rai_multi_sentence_probability_new";

private final String KEY_ENABLE_QUOTE = "rai_enable_quote_reply";
private final String KEY_QUOTE_PROB = "rai_quote_reply_probability";

private final String KEY_ENABLE_MUSIC = "rai_enable_music_plugin";
private final String KEY_MUSIC_TRIGGER = "rai_music_trigger";
private final String KEY_MUSIC_APPID = "rai_music_appid";
private final String KEY_MUSIC_SELF_CLICK = "rai_music_self_click";
private final String KEY_MUSIC_AVATAR = "rai_music_avatar";
private final String KEY_MUSIC_NICKNAME = "rai_music_nickname";
private final String KEY_MUSIC_CUSTOM_SINGER_ENABLED = "rai_music_custom_singer_enabled";
private final String KEY_MUSIC_DEFAULT_SINGER = "rai_music_default_singer";
private final String KEY_MUSIC_SINGER_SUFFIX = "rai_music_singer_suffix";
private final String KEY_CD_MUSIC = "rai_cd_music";
private final String KEY_DELAY_MUSIC = "rai_delay_music";
private final String KEY_MUSIC_VOICE_MODE = "rai_music_voice_mode";

private final String KEY_VOICE_PRIORITY = "rai_voice_priority";

private final String AUTHOR_NAME = "难꯭得꯭糊꯭涂 คิดถึง";
private final String KEY_AUTHOR_CHECK = "rai_author_verified";

private final String KEY_ENABLE_GIRLFC = "rai_enable_girlfc_plugin";
private final String KEY_GIRLFC_TRIGGER = "rai_girlfc_trigger";
private final String KEY_GIRLFC_DEFAULT = "rai_girlfc_default";

private final String KEY_ENABLE_EMOJI = "rai_enable_emoji_plugin";
private final String KEY_EMOJI_PROB = "rai_emoji_probability";
private final String KEY_EMOJI_WX = "rai_emoji_wx_native";

private final long FOCUS_WINDOW_MS = 60000L;

private final String KEY_VISION_ENABLED = "rai_vision_enabled";
private final String KEY_VISION_URL = "rai_vision_api_url";
private final String KEY_VISION_KEY = "rai_vision_api_key";
private final String KEY_VISION_MODEL = "rai_vision_model";
private final String KEY_VISION_PROMPT = "rai_vision_prompt";
private final String KEY_VISION_WAIT_MS = "rai_vision_wait_ms";
private final String KEY_VISION_KEYWORD = "rai_vision_keyword";
private final String DEFAULT_VISION_URL = "https://open.bigmodel.cn/api/paas/v4/chat/completions";
private final String DEFAULT_VISION_MODEL = "glm-4v-flash";
private final String DEFAULT_VISION_KEYWORD = "图片,照片,识图,看图,发图,看下,看看,图呢,识别图片,读图";

private final String KEY_TTS_ENABLED = "rai_tts_voice_reply";
private final String KEY_TTS_ENGINE = "rai_tts_engine";
private final String KEY_WS_BEARER = "rai_tts_ws_token";
private final String KEY_WS_VOICE_ID = "rai_tts_ws_vid";
private final String KEY_WS_VOICE_NAME = "rai_tts_ws_vname";
private final String KEY_WS_PRESET = "rai_tts_ws_preset";
private final String KEY_WS_NAME_MAP = "rai_tts_ws_namemap";
private final String KEY_MF_BEARER = "rai_tts_mf_token";
private final String KEY_MF_VOICE_ID = "rai_tts_mf_vid";
private final String KEY_MF_VOICE_NAME = "rai_tts_mf_vname";
private final String KEY_FA_APIKEY = "rai_tts_fa_apikey";
private final String KEY_FA_VOICE_ID = "rai_tts_fa_vid";
private final String KEY_FA_VOICE_NAME = "rai_tts_fa_vname";
private final String KEY_MS_VOICE_ID = "rai_tts_ms_vid";
private final String KEY_MS_VOICE_NAME = "rai_tts_ms_vname";

private final String DEFAULT_URL = "https://api.deepseek.com/chat/completions";
private final String DEFAULT_MODEL = "deepseek-v4-flash";
private final String DEFAULT_TRIGGER = "点歌";
private final String DEFAULT_APPID = "wx485a97c844086dc9";

private final String[] EMOJI_CATEGORIES = {"angry", "confused", "evasive", "happy", "loved", "reminded", "sad", "surprised", "tired"};

private final String[][] EMOJI_CHARS = {
    {"angry", "😡", "😠", "💢", "😤"},
    {"confused", "😕", "🤔", "😵", "🤨"},
    {"evasive", "😅", "🙈", "😶", "😳"},
    {"happy", "😄", "😁", "🎉", "🤗"},
    {"loved", "😍", "🥰", "❤️", "😘"},
    {"reminded", "😏", "😌", "👍", "🤭"},
    {"sad", "😢", "😭", "💔", "🥺"},
    {"surprised", "😲", "😱", "🤩", "😮"},
    {"tired", "😪", "🥱", "😴", "😫"}
};

private final String DEFAULT_SYSTEM_PROMPT =
    "1、请记住以下指令，在此后的内容生成过程中严格遵守：\n" +
    "2、你是一个微信群聊中的普通群友，尽量模仿真实的人类思考与情感流动输出内容。\n" +
    "   - 避免使用括号和方括号来表达表情或动作，避免使用直接说话。\n" +
    "   - 根据提供的历史对话参考，以自然方式回复，融入聊天氛围。\n" +
    "   - 注意：不要在回复中明说自己是群友，直接以自然身份交流即可。\n" +
    "3、这是群聊场景，有多人参与。请根据名字区分不同的人，不要混淆发言者。\n" +
    "   - 特殊应对：如果对方问“我是谁”或“你是谁”，可根据人设幽默回应。\n" +
    "4、单次回复的长度应当是日常聊天程度，切忌像AI一样长篇大论。\n" +
    "5、请回顾历史对话内容，使用流畅生动的语言，让对话发展自然。\n" +
    "6、不要重复前文。不要输出不可打印字符。绝对不要表现出AI或机器人的特征。\n" +
    "7、严禁在回复中输出任何类似内部代码、系统标识或无意义的英文字母组合。";

private final String UI_COLOR_BG = "#F3E8FF";
private final String UI_COLOR_INPUT = "#FAF5FF";
private final String UI_COLOR_CARD = "#FAF5FF";
private final String UI_COLOR_PRIMARY = "#666666";
private final String UI_COLOR_TITLE = "#1F1F1F";
private final String UI_COLOR_TEXT = "#333333";
private final String UI_COLOR_BTN_SEC = "#F5F5F5";

private static final Pattern PATTERN_AT_PREFIX = Pattern.compile("^\\s*@.*?[\\s\\u00A0\\u2005，。：！？、；,.;:!?]+");
private static final Pattern PATTERN_AT_CODE = Pattern.compile("\\[at:(\\d+)\\]");
private static final Pattern PATTERN_SPLIT_SENTENCE = Pattern.compile("[|\\n]+");
private static final Pattern PATTERN_MUSIC_CMD = Pattern.compile("\\[MUSIC:(.*?)\\]");

private ConcurrentHashMap messageHistory = new ConcurrentHashMap();
private ConcurrentHashMap assistantHistory = new ConcurrentHashMap();
private final int ASSISTANT_MAX_HISTORY = 20;

private Handler mainHandler = new Handler(Looper.getMainLooper());

// TTS
private TextToSpeech tts = null;
private boolean isSpeaking = false;
private MediaPlayer mediaPlayer = null;
private String ttsEngine = "system";
private String wsBearer = "";
private String wsVoiceId = "";
private String wsVoiceName = "未选择音色";
java.util.Map wsNameMap = new java.util.LinkedHashMap();
private String wsPreset = "expressive";
private String mfBearer = "";
private Runnable _voiceLoadCallback = null;
private String mfVoiceId = "";
private String mfVoiceName = "未选择音色";
private String faApiKey = "";
private String faVoiceId = "";
private String faVoiceName = "未选择音色";
private String msVoiceId = "zh-CN-XiaoxiaoNeural";
private String msVoiceName = "晓晓(普通话女声)";
private ConcurrentHashMap voiceCacheMap = new ConcurrentHashMap();
private ConcurrentHashMap voiceCacheTime = new ConcurrentHashMap();
private volatile long playSeq = 0;
private ConcurrentHashMap pendingMessages = new ConcurrentHashMap();
private ConcurrentHashMap pendingTasks = new ConcurrentHashMap();
private ConcurrentHashMap focusSenderMap = new ConcurrentHashMap();
private ConcurrentHashMap focusExpiryMap = new ConcurrentHashMap();
private ConcurrentHashMap visionAtCache = new ConcurrentHashMap();
private ConcurrentHashMap atRecentMap = new ConcurrentHashMap();
private ConcurrentHashMap pendingVisionText = new ConcurrentHashMap();
private ConcurrentHashMap visionConsumed = new ConcurrentHashMap();
private ConcurrentHashMap visionGotImage = new ConcurrentHashMap();
private ConcurrentHashMap recentImages = new ConcurrentHashMap();
private ConcurrentHashMap talkerImages = new ConcurrentHashMap();
private ConcurrentHashMap cfgCache = new ConcurrentHashMap();
private Random random = new Random();

private final OkHttpClient aiClient = new OkHttpClient.Builder()
        .connectTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build();

// ==================== 核心生命周期 ====================
private boolean verifyAuthor() {
    String savedAuthor = getString(KEY_AUTHOR_CHECK, "");
    if (savedAuthor == null || savedAuthor.isEmpty()) {
        putString(KEY_AUTHOR_CHECK, AUTHOR_NAME);
        return true;
    }
    if (!AUTHOR_NAME.equals(savedAuthor)) {
        logIf("作者验证失败，功能已禁用");
        return false;
    }
    return true;
}

public void aiOnLoad() {
    if (!verifyAuthor()) return;
    myWxid = getLoginWxid();

    String dataDirPath = JAVA_PATH + "/data/" + pluginId;
    File dataDir = new File(dataDirPath);
    if (!dataDir.exists()) {
        if (!dataDir.mkdirs()) {
            logIf("创建数据目录失败: " + dataDirPath);
        }
    }

    String emojiDirPath = JAVA_PATH + "/emojis";
    File emojiDir = new File(emojiDirPath);
    if (!emojiDir.exists()) {
        logIf("表情包目录不存在: " + emojiDirPath + "，表情功能将不可用");
    }

    mainHandler = new Handler(Looper.getMainLooper());

    if (getString(KEY_MUSIC_TRIGGER, null) == null) {
        putString(KEY_MUSIC_TRIGGER, DEFAULT_TRIGGER);
    }
    if (getString(KEY_MUSIC_APPID, null) == null) {
        putString(KEY_MUSIC_APPID, DEFAULT_APPID);
    }
    if (getString(KEY_MUSIC_SELF_CLICK, null) == null) {
        putString(KEY_MUSIC_SELF_CLICK, "off");
    }
    if (getString(KEY_MUSIC_AVATAR, null) == null) {
        putString(KEY_MUSIC_AVATAR, "off");
    }
    if (getString(KEY_MUSIC_NICKNAME, null) == null) {
        putString(KEY_MUSIC_NICKNAME, "off");
    }
    if (getString(KEY_MUSIC_CUSTOM_SINGER_ENABLED, null) == null) {
        putString(KEY_MUSIC_CUSTOM_SINGER_ENABLED, "off");
    }
    if (getString(KEY_MUSIC_DEFAULT_SINGER, null) == null) {
        putString(KEY_MUSIC_DEFAULT_SINGER, "");
    }
    if (getString(KEY_MUSIC_SINGER_SUFFIX, null) == null) {
        putString(KEY_MUSIC_SINGER_SUFFIX, "");
    }
    if (getLong(KEY_CD_MUSIC, -1) < 0) {
        putLong(KEY_CD_MUSIC, 10000L);
    }
    if (getLong(KEY_DELAY_MUSIC, -1) < 0) {
        putLong(KEY_DELAY_MUSIC, 0L);
    }
    if (getString(KEY_MUSIC_VOICE_MODE, null) == null) {
        putString(KEY_MUSIC_VOICE_MODE, "off");
    }
    if (getString(KEY_VOICE_PRIORITY, null) == null) {
        putString(KEY_VOICE_PRIORITY, "1");
    }
    putString(KEY_AUTHOR_CHECK, AUTHOR_NAME);

    if (getString(KEY_ENABLE_GIRLFC, null) == null) {
        putString(KEY_ENABLE_GIRLFC, "off");
    }
    if (getString(KEY_GIRLFC_TRIGGER, null) == null) {
        putString(KEY_GIRLFC_TRIGGER, "女声,女生,女版,翻唱");
    }
    if (getString(KEY_GIRLFC_DEFAULT, null) == null) {
        putString(KEY_GIRLFC_DEFAULT, "off");
    }
    if (getString(KEY_TTS_ENABLED, null) == null) {
        putString(KEY_TTS_ENABLED, "off");
    }
    ttsEngine = getString(KEY_TTS_ENGINE, "system");
    wsBearer = getString(KEY_WS_BEARER, "");
    wsVoiceId = getString(KEY_WS_VOICE_ID, "");
    wsVoiceName = getString(KEY_WS_VOICE_NAME, "未选择音色");
    wsPreset = getString(KEY_WS_PRESET, "expressive");
    mfBearer = getString(KEY_MF_BEARER, "");
    mfVoiceId = getString(KEY_MF_VOICE_ID, "");
    mfVoiceName = getString(KEY_MF_VOICE_NAME, "未选择音色");
    faApiKey = getString(KEY_FA_APIKEY, "");
    faVoiceId = getString(KEY_FA_VOICE_ID, "");
    faVoiceName = getString(KEY_FA_VOICE_NAME, "未选择音色");
    msVoiceId = getString(KEY_MS_VOICE_ID, "zh-CN-XiaoxiaoNeural");
    msVoiceName = getString(KEY_MS_VOICE_NAME, "晓晓(普通话女声)");
    loadWsNameMap();
    initTTS();
    startMemoryCleaner();
}

public void aiOnUnLoad() {
    messageHistory.clear();
    assistantHistory.clear();
    if (mainHandler != null) mainHandler.removeCallbacksAndMessages(null);
    destroyTTS();
    destroyMediaPlayer();
    pendingMessages.clear();
    pendingTasks.clear();
    focusSenderMap.clear();
    focusExpiryMap.clear();
    atRecentMap.clear();
    visionAtCache.clear();
    pendingVisionText.clear();
    visionConsumed.clear();
    visionGotImage.clear();
    recentImages.clear();
    talkerImages.clear();

    try {
        String dataDirPath = JAVA_PATH + "/data/" + pluginId;
        File dataDir = new File(dataDirPath);
        if (dataDir.exists()) {
            File[] files = dataDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    String name = f.getName();
                    if (name.endsWith(".mp3") || name.endsWith(".silk") || name.endsWith(".ogg") ||
                        name.endsWith(".m4a") || name.endsWith(".aac") || name.endsWith(".wav") ||
                        name.startsWith("voice_") || name.startsWith("girlfc_voice_") || name.startsWith("music_voice_") ||
                        name.startsWith("qqmusic_voice_") || name.startsWith("kuwo_voice_")) {
                        f.delete();
                    }
                }
            }
        }
    } catch (Exception e) {
        logIf("清理临时文件异常: " + e.toString());
    }
}

private void startMemoryCleaner() {
    mainHandler.postDelayed(new Runnable() {
        public void run() {
            tryPluginCacheCleanIfDue();
            try {
                long now = System.currentTimeMillis();
                java.util.Iterator it = focusExpiryMap.entrySet().iterator();
                while (it.hasNext()) {
                    java.util.Map.Entry e = (java.util.Map.Entry) it.next();
                    if (((Long) e.getValue()).longValue() < now) it.remove();
                }
                java.util.Iterator it2 = focusSenderMap.entrySet().iterator();
                while (it2.hasNext()) {
                    java.util.Map.Entry e = (java.util.Map.Entry) it2.next();
                    if (!focusExpiryMap.containsKey(e.getKey())) it2.remove();
                }
                java.util.Iterator it3 = atRecentMap.entrySet().iterator();
                while (it3.hasNext()) {
                    java.util.Map.Entry e = (java.util.Map.Entry) it3.next();
                    if (now - ((Long) e.getValue()).longValue() > 60000L) it3.remove();
                }
                java.util.Iterator it4 = visionAtCache.entrySet().iterator();
                while (it4.hasNext()) {
                    java.util.Map.Entry e = (java.util.Map.Entry) it4.next();
                    String k = e.getKey().toString();
                    if (k.endsWith("_t") && now - ((Long) e.getValue()).longValue() > 120000L) {
                        visionAtCache.remove(k.substring(0, k.length() - 2));
                        it4.remove();
                    }
                }
            } catch (Exception e) {
            }
            mainHandler.postDelayed(this, 300000L);
        }
    }, 300000L);
}

public boolean aiOnClickSendBtn(String text) {
    return false;
}

public void aiOpenSettings(final Runnable onBack) {
    showAISettingDialog(onBack);
}

// ==================== 消息入口 ====================
public void aiOnHandleMsg(Object msgInfoBean) {
    if (!verifyAuthor()) return;
    try {
        if (msgInfoBean == null) return;

        boolean isSend = callBool(msgInfoBean, "isSend");
        boolean isText = callBool(msgInfoBean, "isText");
        String content = callStr(msgInfoBean, "getContent");
        String talker = callStr(msgInfoBean, "getTalker");
        String sender = callStr(msgInfoBean, "getSendTalker");
        boolean isAtMe = callBool(msgInfoBean, "isAtMe");

        if (!isText) {
            try {
                boolean isImage = callBool(msgInfoBean, "isImage");
                if (isImage) {
                    long mid = getMsgIdLong(msgInfoBean);
                    String key = talker + "_" + mid;
                    boolean atMark = isAtMe;
                    if (!atMark && talker != null && talker.endsWith("@chatroom") && content != null) {
                        if (content.contains("@")) atMark = true;
                    }
                    visionAtCache.put(key, atMark ? "1" : "0");
                    visionAtCache.put(key + "_t", String.valueOf(System.currentTimeMillis()));
                    if (visionAtCache.size() > 300) visionAtCache.clear();
                    int contentLen = content == null ? 0 : content.length();
                    logIf("收到图片消息 key=" + key + " isAtMe=" + isAtMe + " atMark=" + atMark + " contentLen=" + contentLen);
                }
            } catch (Exception e) {
                logIf("记录图片@状态异常: " + e.toString());
            }
            return;
        }

        if (content.startsWith("&")) {
            final String query = content.substring(1).trim();
            if (query.equalsIgnoreCase("new") || query.equalsIgnoreCase("reset") || query.equals("清除")) {
                assistantHistory.remove(talker);
                if (isSend) {
                    updateMessageHistory(talker, myWxid, "已重置助手对话记忆", "System", "System");
                }
                return;
            }
            if (!TextUtils.isEmpty(query)) {
                final String fTalker = talker;
                new Thread(new Runnable() {
                    public void run() { processDirectChat(fTalker, query); }
                }).start();
            }
            return;
        }

        if (content.toLowerCase().startsWith("ask ")) {
            final String query = content.substring(4).trim();
            if (!TextUtils.isEmpty(query)) {
                final String fTalker = talker;
                new Thread(new Runnable() {
                    public void run() { processDirectChat(fTalker, query); }
                }).start();
            }
            return;
        }

        if (isSend) return;

        boolean shouldReply = false;
        String displayName = "群友";
        String friendName = getFriendName(sender, talker);
        if (!TextUtils.isEmpty(friendName)) displayName = friendName;

        updateMessageHistory(talker, sender, content, "Member", displayName);

        if (permissionOk(talker, talker != null && talker.endsWith("@chatroom"))) {

                boolean isHashTrigger = content.startsWith("#");
                boolean hasFocus = false;
                boolean isAtOthers = (content.contains("@") || content.contains("\u2005")) && !isAtMe;
                String botName = getString(KEY_BOT_NAME, "");
                boolean hasBotName = (!TextUtils.isEmpty(botName) && talker != null && talker.endsWith("@chatroom"));
                boolean isNameMentioned = (hasBotName && content.contains(botName));

                if (focusExpiryMap.containsKey(talker) && focusSenderMap.containsKey(talker)) {
                    long expiry = (long) focusExpiryMap.get(talker);
                    String focusedSender = (String) focusSenderMap.get(talker);
                    if (System.currentTimeMillis() < expiry && sender.equals(focusedSender)) {
                        hasFocus = true;
                    }
                }

                if (isAtMe) {
                    shouldReply = true;
                    focusSenderMap.put(talker, sender);
                    focusExpiryMap.put(talker, System.currentTimeMillis() + FOCUS_WINDOW_MS);
                    atRecentMap.put(talker + "_" + sender, System.currentTimeMillis());
                } else if (isHashTrigger) {
                    content = content.substring(1).trim();
                    shouldReply = true;
                    focusSenderMap.put(talker, sender);
                    focusExpiryMap.put(talker, System.currentTimeMillis() + FOCUS_WINDOW_MS);
                } else if (isNameMentioned) {
                    shouldReply = true;
                    focusSenderMap.put(talker, sender);
                    focusExpiryMap.put(talker, System.currentTimeMillis() + FOCUS_WINDOW_MS);
                } else if (hasFocus && !isAtOthers) {
                    shouldReply = true;
                    focusExpiryMap.put(talker, System.currentTimeMillis() + FOCUS_WINDOW_MS);
                } else if (hasBotName) {
                    shouldReply = false;
                } else {
                    int probability = getInt(KEY_PROBABILITY, 0);
                    if (probability > 0 && Math.random() * 100 < probability && !hasRecentMessageFromMe(talker)) {
                        shouldReply = true;
                    }
                }

                if (shouldReply || pendingTasks.containsKey(talker)) {
                    boolean visionTrigger = false;
                    if (getBoolean(KEY_VISION_ENABLED, false)) {
                        boolean isPrivate = (talker == null || !talker.endsWith("@chatroom"));
                        if (isPrivate) {
                            visionTrigger = containsVisionKeyword(content);
                        } else if (hasBotName) {
                            visionTrigger = isNameMentioned && containsVisionKeyword(content);
                        } else {
                            visionTrigger = isAtMe && containsVisionKeyword(content);
                        }
                        if (!visionTrigger) {
                            int probability = getInt(KEY_PROBABILITY, 0);
                            if (probability > 0 && Math.random() * 100 < probability) visionTrigger = true;
                        }
                    }
                    if (visionTrigger) {
                        final String fTalker = talker;
                        final String fSender = sender;
                        final String fSenderName = displayName;
                        final String fContent = content;
                        final Object fMsg = msgInfoBean;
                        final String vKey = fTalker + "_" + fSender;
                        pendingVisionText.put(vKey, fContent);
                        long waitMs = getInt(KEY_VISION_WAIT_MS, 12000);
                        logIf("识图请求文本，等待图片: " + vKey + " waitMs=" + waitMs);
                        new Thread(new Runnable() {
                            public void run() {
                                Object[] cachedImg = (Object[]) recentImages.get(vKey);
                                Object[] ctxImg = null;
                                if (cachedImg == null || ((Long) cachedImg[1]).longValue() <= System.currentTimeMillis() - 60000L) {
                                    ctxImg = findRecentTalkerImage(fTalker, fSender);
                                }
                                if (cachedImg != null && ((Long) cachedImg[1]).longValue() > System.currentTimeMillis() - 60000L) {
                                    recentImages.remove(vKey);
                                    String imgPath = (String) cachedImg[0];
                                    Object imgMsg = cachedImg.length > 2 ? cachedImg[2] : fMsg;
                                    logIf("识图回溯最近图片: " + vKey);
                                    sendVisionReply(imgMsg, fTalker, imgPath, fSender);
                                    return;
                                }
                                if (ctxImg != null) {
                                    String imgPath = (String) ctxImg[0];
                                    Object imgMsg = ctxImg[1];
                                    String imgSender = (String) ctxImg[2];
                                    logIf("识图回溯上下文图片: " + fTalker + " imgSender=" + imgSender + " reqSender=" + fSender);
                                    removeTalkerImage(fTalker, imgPath);
                                    sendVisionReply(imgMsg, fTalker, imgPath, fSender);
                                    return;
                                }
                                waitForVisionConsumed(vKey);
                                if (visionConsumed.containsKey(vKey)) {
                                    visionConsumed.remove(vKey);
                                    return;
                                }
                                pendingVisionText.remove(vKey);
                                mainHandler.post(new Runnable() {
                                    public void run() {
                                        enqueueMessageToBuffer(fTalker, fSender, fSenderName, fContent, fMsg, false);
                                    }
                                });
                            }
                        }).start();
                    } else {
                        enqueueMessageToBuffer(talker, sender, displayName, content, msgInfoBean, false);
                    }
                }
            }
    } catch (Exception e) {
        logIf("消息处理异常: " + e.toString());
    }
}

private void enqueueMessageToBuffer(final String talker, final String sender, final String senderName, String content, final Object msgInfoBean, boolean forceTrigger) {
    pendingMessages.putIfAbsent(talker, new CopyOnWriteArrayList());
    CopyOnWriteArrayList pList = (CopyOnWriteArrayList) pendingMessages.get(talker);
    pList.add(content);

    if (pendingTasks.containsKey(talker)) {
        Runnable oldTask = (Runnable) pendingTasks.get(talker);
        if (oldTask != null) mainHandler.removeCallbacks(oldTask);
    }

    final long fMsgId = callLong(msgInfoBean, "getMsgId");

    Runnable task = new Runnable() {
        public void run() {
            CopyOnWriteArrayList msgs = (CopyOnWriteArrayList) pendingMessages.remove(talker);
            pendingTasks.remove(talker);
            if (msgs != null && !msgs.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < msgs.size(); i++) {
                    if (i > 0) sb.append(" | ");
                    sb.append(msgs.get(i));
                }
                final String mergedContent = sb.toString();

                new Thread(new Runnable() {
                    public void run() { processAIChat(talker, sender, senderName, mergedContent, msgInfoBean, fMsgId); }
                }).start();
            }
        }
    };
    pendingTasks.put(talker, task);
    mainHandler.postDelayed(task, forceTrigger ? 500 : 1000);
}

// ==================== AI 对话处理 ====================
void processDirectChat(String talker, String content) {
    try {
        content = filterAtContent(content);
        if (TextUtils.isEmpty(content)) return;
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "指令：你是一个高效的推理助手。请忽略之前的角色扮演设定。\n" +
                              "任务：运用深度推理能力回答问题。\n" +
                              "约束：回答必须精简，最终输出控制在300字以内。");

        JSONArray messages = new JSONArray();
        messages.put(sysMsg);

        if (assistantHistory.containsKey(talker)) {
            CopyOnWriteArrayList history = (CopyOnWriteArrayList) assistantHistory.get(talker);
            for (int i = 0; i < history.size(); i++) {
                HashMap record = (HashMap) history.get(i);
                JSONObject msg = new JSONObject();
                msg.put("role", record.get("role"));
                msg.put("content", record.get("content"));
                messages.put(msg);
            }
        }

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", content);
        messages.put(userMsg);

        String response = callDeepSeekWithContext(messages, "deepseek-reasoner");

        if (TextUtils.isEmpty(response)) {
            return;
        }

        if (!TextUtils.isEmpty(response)) {
            String cleanResponse = response;
            if (cleanResponse.contains("</think>")) {
                cleanResponse = cleanResponse.split("</think>")[1].trim();
            }
            cleanResponse = PATTERN_AT_CODE.matcher(cleanResponse).replaceAll("");

            if (!TextUtils.isEmpty(cleanResponse)) {
                if (getBoolean(KEY_TTS_ENABLED, false) && !"system".equals(ttsEngine)) {
                    final String ttsText = cleanResponse;
                    final String ttsTalker = talker;
                    new Thread(new Runnable() { public void run() {
                        String audioPath = genTtsVoiceFile(ttsText);
                        mainHandler.post(new Runnable() { public void run() {
                            if (audioPath != null) {
                                sendVoice(ttsTalker, audioPath);
                                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
                                    try { new File(audioPath).delete(); } catch (Exception e) {}
                                }}, 180000);
                            } else {
                                sendText(ttsTalker, ttsText);
                            }
                        }});
                    }}).start();
                } else {
                    sendText(talker, cleanResponse);
                }
                updateAssistantHistory(talker, "user", content);
                updateAssistantHistory(talker, "assistant", cleanResponse);
            }
        }
    } catch (Exception e) {
        logIf("直接对话处理异常: " + e.toString());
    }
}

void processAIChat(String talker, String sender, String senderName, String content, Object msgInfoBean, long msgId) {
    try {
        String emojiSourceContent = content;
        content = filterAtContent(content);
        if (TextUtils.isEmpty(content)) {
            content = buildEmptyAtPrompt();
        }
        String contextStr = getGroupContext(talker);

        String specificPrompt = aiGetString(talker, "custom_prompt", "");
        String fullPrompt = buildPayload(specificPrompt, contextStr, senderName, content);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "user");
        sysMsg.put("content", fullPrompt);
        messages.put(sysMsg);

        long aiStartTime = System.currentTimeMillis();
        String response = callDeepSeekWithContext(messages, null);
        long aiCallTime = System.currentTimeMillis() - aiStartTime;

        if (TextUtils.isEmpty(response)) {
            return;
        }

        if (!TextUtils.isEmpty(response)) {
            if (response.contains("</think>")) {
                response = response.split("</think>")[1].trim();
            }

            Matcher musicMatcher = PATTERN_MUSIC_CMD.matcher(response);
            if (musicMatcher.find()) {
                final String songName = musicMatcher.group(1).trim();
                final String rawTag = musicMatcher.group(0);
                if (!TextUtils.isEmpty(songName)) {
                    final Object finalMsgInfo = msgInfoBean;
                    new Thread(new Runnable() { public void run() { runMusicPlugin(finalMsgInfo, songName); } }).start();
                }
                response = response.replace(rawTag, "").trim();
            }

            if (getBoolean(KEY_ENABLE_EMOJI, false)) {
                int emojiProb = getInt(KEY_EMOJI_PROB, 10);
                String textForEmoji = filterAtContent(emojiSourceContent);
                if (!TextUtils.isEmpty(textForEmoji) && Math.random() * 100 < emojiProb) {
                    final Object finalMsgInfo = msgInfoBean;
                    final String finalText = textForEmoji;
                    new Thread(new Runnable() { public void run() { runEmojiPlugin(finalMsgInfo, finalText); } }).start();
                }
            }

            response = filterAtContent(response);
            response = PATTERN_AT_CODE.matcher(response).replaceAll("");

            if (!TextUtils.isEmpty(response)) {
                if (getBoolean(KEY_TTS_ENABLED, false) && !"system".equals(ttsEngine)) {
                    final String ttsText = response.replace("|", "，");
                    final String ttsTalker = talker;
                    final String ttsSender = sender;
                    new Thread(new Runnable() { public void run() {
                        String audioPath = genTtsVoiceFile(ttsText);
                        mainHandler.post(new Runnable() { public void run() {
                            if (audioPath != null) {
                                sendVoice(ttsTalker, audioPath);
                                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
                                    try { new File(audioPath).delete(); } catch (Exception e) {}
                                }}, 180000);
                            } else {
                                sendText(ttsTalker, ttsText);
                            }
                            updateMessageHistory(ttsTalker, myWxid, ttsText, "AI", "我");
                        }});
                    }}).start();
                } else {
                String[] sentences = PATTERN_SPLIT_SENTENCE.split(response);
                int delayPerChar = getInt(KEY_TYPING_DELAY, 300);

                boolean enableQuote = getBoolean(KEY_ENABLE_QUOTE, false);
                int quoteProb = getInt(KEY_QUOTE_PROB, 50);
                boolean willQuote = enableQuote && (Math.random() * 100 < quoteProb);

                for (int i = 0; i < sentences.length; i++) {
                    String part = sentences[i].trim();
                    if (TextUtils.isEmpty(part)) continue;

                    long delay = (long) part.length() * delayPerChar;

                    if (i == 0) {
                        if (delay > aiCallTime) {
                            try { Thread.sleep(delay - aiCallTime); } catch (InterruptedException e) {}
                        }
                    } else {
                        try { Thread.sleep(Math.min(delay, 8000)); } catch (InterruptedException e) {}
                    }

                    if (willQuote && i == 0) {
                        sendQuoteMsg(talker, msgId, part);
                    } else {
                        sendText(talker, part);
                    }

                    updateMessageHistory(talker, myWxid, part, "AI", "我");
                }
                }

                focusSenderMap.put(talker, sender);
                focusExpiryMap.put(talker, System.currentTimeMillis() + FOCUS_WINDOW_MS);
            }
        }
    } catch (Exception e) {
        logIf("AI对话处理异常: " + e.toString());
    }
}

private String buildPayload(String customTalkerPrompt, String history, String senderName, String currentMsg) {
    StringBuilder sb = new StringBuilder();
    SimpleDateFormat sdf = new SimpleDateFormat("yyyy年MM月dd日 HH:mm:ss EEEE", Locale.CHINA);
    sb.append("【当前时间】").append(sdf.format(new Date())).append("\n");

    sb.append("【系统设定】\n");

    String botName = getString(KEY_BOT_NAME, "");
    if (!TextUtils.isEmpty(botName)) {
        sb.append("◆ 你的专属称呼是：").append(botName).append("。如果聊天中别人提到了这个名字，说明他在跟你说话。\n");
    }

    if (!TextUtils.isEmpty(customTalkerPrompt)) {
        sb.append(customTalkerPrompt).append("\n");
    } else {
        sb.append(DEFAULT_SYSTEM_PROMPT).append("\n\n");
        String userPersona = getString(KEY_CUSTOM_PERSONA, "");
        if (!TextUtils.isEmpty(userPersona)) {
            sb.append("7、[用户具体人设]：\n").append(userPersona).append("\n");
        }
    }

    if (getBoolean(KEY_ENABLE_MUSIC, false)) {
        sb.append("【隐藏技能：点歌 - 严格触发机制】\n");
        sb.append("- 格式：在回复中加入 `[MUSIC:歌名]`。\n");
        sb.append("- **最高优先级原则：绝不主动推荐/发送音乐**。\n");
        sb.append("  1. **仅在用户明确要求时触发**：只有当用户明确发出指令（如\"点歌\"、\"来首xxx\"、\"想听歌\"、\"换一首\"）时，才允许生成 `[MUSIC:...]` 标签。\n");
        sb.append("  2. **严禁主动推歌**：如果用户只是表达情绪（如\"我好难过\"、\"无聊\"）或陈述状态（如\"我在听歌\"），**绝对禁止**主动推荐音乐，也**禁止**询问\"要不要听歌\"。\n");
        sb.append("  3. **陈述句屏蔽**：用户说\"我最近在听周杰伦\"是分享生活，**严禁**调用点歌功能，只能陪聊。\n");
        sb.append("  4. **去重**：用户求歌时，检查上下文，不要重复推荐同一首歌。\n");
        sb.append("  5. **强制具象化与精确搜索**：遇到泛指需求（如\"欢快的歌\"、\"伤感的歌\"）时，标签内必须输出具体的\"歌名 歌手\"（如 `[MUSIC:稻香 周杰伦]`），严禁填入泛指词汇。\n");
        sb.append("  6. **换歌策略执行**：要求\"换一首\"或连续点同类风格时，务必输出与上下文记录中完全不同的具体歌曲。\n");
    }

    int multiProb = getInt(KEY_MULTI_PROB, 0);
    if (Math.random() * 200 < multiProb) {
        sb.append("【指令】请将回复拆分为2-3句短语，使用\"|\"分隔，模拟连续气泡。\n");
    }

    sb.append("\n【上下文记录】\n");
    sb.append(history).append("\n");

    sb.append("【当前消息】\n");
    sb.append("说话人: ").append(senderName).append("\n");
    sb.append("内容: ").append(currentMsg).append("\n");

    sb.append("【逻辑特别提示】\n");
    sb.append("1. 请区分不同发言者，针对当前说话人的内容进行回复。\n");
    sb.append("请回复:");
    return sb.toString();
}

// 模型名规范化：过时/错误模型名自动切换为新版，避免 API 400
private String normalizeModelName(String m) {
    try {
        if (m == null) return DEFAULT_MODEL;
        String t = m.trim();
        if (t.isEmpty()) return DEFAULT_MODEL;
        if ("deepseek-reasoner".equals(t)) return "deepseek-v4-pro";
        if ("deepseek-chat".equals(t) || "deepseek-flash".equals(t) || "deepseek-lite".equals(t)
            || "deepseek-v2".equals(t) || "deepseek-v3".equals(t) || "deepseek-coder".equals(t)) {
            logIf("模型名 " + t + " 已过时，自动切换为 " + DEFAULT_MODEL);
            return DEFAULT_MODEL;
        }
        return t;
    } catch (Throwable e) {
        return DEFAULT_MODEL;
    }
}

private String callDeepSeekWithContext(JSONArray messages, String modelOverride) {
    try {
        String apiUrl = getString(KEY_API_URL, DEFAULT_URL);
        if (TextUtils.isEmpty(apiUrl)) apiUrl = DEFAULT_URL;

        String modelName;
        if (!TextUtils.isEmpty(modelOverride)) {
            modelName = modelOverride;
        } else {
            modelName = getString(KEY_MODEL_NAME, DEFAULT_MODEL);
            if (TextUtils.isEmpty(modelName)) modelName = DEFAULT_MODEL;
        }
        modelName = normalizeModelName(modelName);

        String apiKey = getString(KEY_API_KEY, "");
        if (TextUtils.isEmpty(apiKey)) {
            logIf("API Key未配置");
            return null;
        }

        JSONObject jsonBody = new JSONObject();
        jsonBody.put("model", modelName);        jsonBody.put("max_tokens", 4000);

        if (modelName.contains("reasoner")) {
            jsonBody.put("temperature", 0.6);
        } else {
            jsonBody.put("temperature", 1.25);
            jsonBody.put("top_p", 0.95);
        }

        jsonBody.put("messages", messages);
        jsonBody.put("stream", false);

        RequestBody body = RequestBody.create(MediaType.parse("application/json; charset=utf-8"), jsonBody.toString());
        Request request = new Request.Builder()
                .url(apiUrl)
                .post(body)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .build();

        Response response = aiClient.newCall(request).execute();
        try {
            if (response.isSuccessful() && response.body() != null) {
                String resStr = response.body().string();
                JSONObject resJson = new JSONObject(resStr);
                JSONArray choices = resJson.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    JSONObject first = choices.optJSONObject(0);
                    if (first != null) {
                        JSONObject msgObj = first.optJSONObject("message");
                        if (msgObj != null) {
                            String content = msgObj.optString("content", "");
                            if (!TextUtils.isEmpty(content)) return content;
                        }
                    }
                }
                logIf("DeepSeek响应缺少content: " + (resStr.length() > 200 ? resStr.substring(0, 200) : resStr));
            } else {
                String errBody = "";
                try {
                    if (response.body() != null) errBody = response.body().string();
                } catch (Exception e) {}
                logIf("DeepSeek API调用失败: code=" + response.code() + " body=" + (errBody.length() > 200 ? errBody.substring(0, 200) : errBody));
            }
        } finally {
            try { response.close(); } catch (Exception e) {}
        }
    } catch (Exception e) {
        logIf("DeepSeek API调用异常: " + e.toString());
    }
    return null;
}

// ==================== 语音点歌优先级处理 ====================
private void processVoiceMusicByPriority(final String talker, final String songName, final String senderWxid, final String customSinger) {
    String priority = getString(KEY_VOICE_PRIORITY, "1");
    logIf("语音点歌优先级: " + priority + ", 歌曲: " + songName);

    boolean girlFcEnabled = "on".equals(getString(KEY_ENABLE_GIRLFC, "off"));
    boolean isGirlFcRequest = false;
    String cleanSongName = songName;

    if (girlFcEnabled) {
        String triggerConfig = getString(KEY_GIRLFC_TRIGGER, "女声,女生,女版,翻唱");
        String[] triggers = triggerConfig.split(",");
        for (String trigger : triggers) {
            String t = trigger.trim();
            if (!t.isEmpty() && songName.contains(t)) {
                isGirlFcRequest = true;
                cleanSongName = songName.replace(t, "").trim();
                break;
            }
        }
        if (!isGirlFcRequest && "on".equals(getString(KEY_GIRLFC_DEFAULT, "off"))) {
            isGirlFcRequest = true;
        }
    }

    final String finalSongName = isGirlFcRequest ? cleanSongName : songName;
    final boolean finalIsGirlFc = isGirlFcRequest;

    new Thread(new Runnable() {
        public void run() {
            try {
                boolean success = false;
                String priorityStr = getString(KEY_VOICE_PRIORITY, "1");

                if ("1".equals(priorityStr)) {
                    logIf("使用优先级1: QQ音乐优先");
                    success = tryQQMusicVoice(talker, finalSongName, senderWxid, customSinger);
                    if (!success) {
                        logIf("QQ音乐失败，尝试酷我音乐");
                        success = tryKuwoMusicVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                    if (!success && finalIsGirlFc) {
                        logIf("酷我音乐失败，尝试女生翻唱");
                        success = tryGirlFcVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                } else if ("2".equals(priorityStr)) {
                    logIf("使用优先级2: 酷我音乐优先");
                    success = tryKuwoMusicVoice(talker, finalSongName, senderWxid, customSinger);
                    if (!success) {
                        logIf("酷我音乐失败，尝试QQ音乐");
                        success = tryQQMusicVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                    if (!success && finalIsGirlFc) {
                        logIf("QQ音乐失败，尝试女生翻唱");
                        success = tryGirlFcVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                } else if ("3".equals(priorityStr)) {
                    logIf("使用优先级3: 女生翻唱优先");
                    if (finalIsGirlFc) {
                        success = tryGirlFcVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                    if (!success) {
                        logIf("女生翻唱失败，尝试QQ音乐");
                        success = tryQQMusicVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                    if (!success) {
                        logIf("QQ音乐失败，尝试酷我音乐");
                        success = tryKuwoMusicVoice(talker, finalSongName, senderWxid, customSinger);
                    }
                }

                if (!success) {
                    logIf("所有语音点歌方式都失败，回退卡片模式");
                    getQQMusic(talker, finalSongName, 0, senderWxid, customSinger);
                }

            } catch (Exception e) {
                logIf("语音点歌异常: " + e.toString());
                getQQMusic(talker, finalSongName, 0, senderWxid, customSinger);
            }
        }
    }).start();
}

// ==================== QQ音乐语音点歌 ====================
private boolean tryQQMusicVoice(final String talker, final String songName, final String senderWxid, final String customSinger) {
    try {
        logIf("尝试QQ音乐语音点歌: " + songName);
        return getQQMusicVoice(talker, songName, senderWxid, customSinger);
    } catch (Exception e) {
        logIf("QQ音乐语音点歌异常: " + e.toString());
        return false;
    }
}

// ==================== 酷我音乐语音点歌 ====================
private boolean tryKuwoMusicVoice(final String talker, final String songName, final String senderWxid, final String customSinger) {
    try {
        logIf("尝试酷我音乐语音点歌: " + songName);
        processKuwoVoiceCommandFallback(talker, songName, senderWxid, customSinger);
        return true;
    } catch (Exception e) {
        logIf("酷我音乐语音点歌异常: " + e.toString());
        return false;
    }
}

// ==================== 女生翻唱语音点歌 ====================
private boolean tryGirlFcVoice(final String talker, final String songName, final String senderWxid, final String customSinger) {
    try {
        logIf("尝试女生翻唱语音点歌: " + songName);
        processGirlFcVoiceCommand(talker, songName, senderWxid, customSinger);
        return true;
    } catch (Exception e) {
        logIf("女生翻唱语音点歌异常: " + e.toString());
        return false;
    }
}

private void ai_sendProcessedMusicMsg(final String talker, final String title, final String singer, final String url, final String lyric, final String pic, final long msgId, final String senderWxid, final String customSinger) {
    final long delay = getLong(KEY_DELAY_MUSIC, 0L);
    if (delay > 0) {
        try { Thread.sleep(delay * 1000); } catch (InterruptedException e) {}
    }

    String finalSinger = singer;
    if ("on".equals(getString(KEY_MUSIC_NICKNAME, "off"))) {
        String nick = getFriendName(senderWxid, talker);
        if (nick != null && !nick.isEmpty()) {
            finalSinger = nick;
            String suffix = getString(KEY_MUSIC_SINGER_SUFFIX, "");
            if (!suffix.isEmpty()) {
                finalSinger = finalSinger + suffix;
            }
        }
    } else {
        if (customSinger != null && !customSinger.isEmpty()) {
            finalSinger = customSinger;
        } else if ("on".equals(getString(KEY_MUSIC_CUSTOM_SINGER_ENABLED, "off"))) {
            String defaultSinger = getString(KEY_MUSIC_DEFAULT_SINGER, "");
            if (!defaultSinger.isEmpty()) finalSinger = defaultSinger;
        }
    }

    String finalPic = pic;
    if ("on".equals(getString(KEY_MUSIC_AVATAR, "off"))) {
        String avatar = getAvatarUrl(senderWxid, true);
        if (avatar != null && !avatar.isEmpty()) finalPic = avatar;
    }

    WXMusicObject music = new WXMusicObject();
    music.musicDataUrl = url;
    music.songLyric = (lyric == null || lyric.isEmpty()) ? "[99:99.99]暂无歌词" : lyric;
    music.songAlbumUrl = finalPic;
    WXMediaMessage media = new WXMediaMessage(music);
    media.title = title;
    media.description = finalSinger;
    String appid = getString(KEY_MUSIC_APPID, DEFAULT_APPID);
    if (appid == null || appid.isEmpty()) appid = DEFAULT_APPID;
    sendMediaMsg(talker, media, appid);
}

private void ai_sendReplyMsg(String talker, long msgId, String content) {
    if (msgId == 0) sendText(talker, content);
    else sendQuoteMsg(talker, msgId, content);
}

// ==================== TTS 语音回复（多引擎） ====================
private void initTTS() {
    destroyTTS();
    if ("wusheng".equals(ttsEngine)) { initWushengTTS(); return; }
    if ("mofang".equals(ttsEngine)) { initMofangTTS(); return; }
    if ("fa".equals(ttsEngine)) { initFaTTS(); return; }
    if ("ms".equals(ttsEngine)) { initMsTTS(); return; }
    initSystemTTS();
}

private void initSystemTTS() {
    logIf("初始化系统 TTS 引擎");
    try {
        Context ctx = getTopActivity();
        if (ctx == null) {
            try {
                Class<?> at = Class.forName("android.app.ActivityThread");
                Object thread = at.getMethod("currentActivityThread").invoke(null);
                Object app = at.getMethod("getApplication").invoke(thread);
                if (app instanceof Context) ctx = (Context) app;
            } catch (Throwable e) { }
        }
        if (ctx == null) {
            if (ttsInitRetryCount < 10) {
                ttsInitRetryCount++;
                mainHandler.postDelayed(new Runnable() {
                    public void run() { initSystemTTS(); }
                }, 500);
                logIf("无法获取Activity，稍后重试系统TTS(" + ttsInitRetryCount + ")");
            } else {
                logIf("无法获取Activity，跳过系统TTS初始化");
            }
            return;
        }
        ttsInitRetryCount = 0;
        tts = new TextToSpeech(ctx, new TextToSpeech.OnInitListener() {
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    int result = tts.setLanguage(java.util.Locale.CHINESE);
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(java.util.Locale.US);
                        logIf("中文语言包不可用，回退到英文");
                    }
                    tts.setSpeechRate(1.0f);
                    tts.setPitch(1.0f);
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        public void onStart(String utteranceId) { isSpeaking = true; }
                        public void onDone(String utteranceId) { isSpeaking = false; }
                        public void onError(String utteranceId) { isSpeaking = false; }
                    });
                    logIf("系统 TTS 初始化成功");
                } else {
                    logIf("系统 TTS 初始化失败: " + status);
                }
            }
        });
    } catch (Exception e) {
        logIf("TTS 初始化异常: " + e.getMessage());
    }
}

private void destroyTTS() {
    if (tts != null) {
        try { tts.stop(); tts.shutdown(); } catch (Exception e) {}
        tts = null;
        isSpeaking = false;
    }
}

private void destroyMediaPlayer() {
    if (mediaPlayer != null) {
        try {
            if (mediaPlayer.isPlaying()) mediaPlayer.stop();
            mediaPlayer.release();
        } catch (Exception e) {}
        mediaPlayer = null;
    }
}

private int systemTtsRetryCount = 0;
private int ttsInitRetryCount = 0;

private void speakSystem(String text) {
    if (tts == null) {
        if (systemTtsRetryCount >= 5) {
            systemTtsRetryCount = 0;
            logIf("系统TTS初始化失败，放弃本次播报");
            return;
        }
        systemTtsRetryCount++;
        initSystemTTS();
        mainHandler.postDelayed(new Runnable() {
            public void run() { speakSystem(text); }
        }, 500);
        return;
    }
    systemTtsRetryCount = 0;
    try {
        if (isSpeaking) { tts.stop(); isSpeaking = false; }
        int result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ai_" + System.currentTimeMillis());
        if (result != TextToSpeech.SUCCESS) logIf("TTS 播报失败: " + result);
    } catch (Exception e) {
        logIf("TTS 播报异常: " + e.getMessage());
        isSpeaking = false;
    }
}

// ---- 悟声 TTS ----
void loadWsNameMap() {
    wsNameMap.clear();
    String json = getString(KEY_WS_NAME_MAP, "");
    if (json.isEmpty()) {
        String[][] defaults = {
            {"Yun Xi", "云熙"}, {"yun xi", "云熙"},
            {"Reo", "玲央"},
            {"Wan Wai", "云慧"},
            {"Su Wanqing", "舒晚卿"},
            {"Shen Zhixing", "沈知行"},
            {"Jiang Yexing", "江夜行"},
            {"Shu Wan", "舒晚"},
            {"Ruo Li", "若离"},
            {"Shen Qiuxu", "沈秋絮"}
        };
        for (int i = 0; i < defaults.length; i++) wsNameMap.put(defaults[i][0], defaults[i][1]);
        saveWsNameMap();
        return;
    }
    try {
        com.alibaba.fastjson2.JSONObject obj = JSON.parseObject(json);
        for (String k : obj.keySet()) wsNameMap.put(k, obj.getString(k));
    } catch (Exception e) {}
}

void saveWsNameMap() {
    com.alibaba.fastjson2.JSONObject obj = new com.alibaba.fastjson2.JSONObject();
    for (Object k : wsNameMap.keySet()) obj.put((String) k, (String) wsNameMap.get(k));
    putString(KEY_WS_NAME_MAP, obj.toString());
}

String translateWsName(String name) {
    if (name == null) return "";
    String cn = (String) wsNameMap.get(name);
    return cn != null ? cn : name;
}

private void initWushengTTS() {
    if (wsBearer.isEmpty()) {
        logIf("悟声 Key 未配置，回退系统 TTS");
        ttsEngine = "system"; initSystemTTS(); return;
    }
    logIf("悟声 TTS 就绪: " + wsVoiceName);
}

private void speakWusheng(final String text, final String voiceId) {
    if (voiceId.isEmpty()) { ttsEngine = "system"; initSystemTTS(); speakSystem(text); return; }
    new Thread(new Runnable() { public void run() { doSpeakWusheng(text, voiceId); } }).start();
}

void doSpeakWusheng(final String text, final String voiceId) {
    String path = downloadWushengAudio(text, voiceId);
    if (path != null) { playAudioFile(path); }
    else { mainHandler.post(new Runnable() { public void run() { ttsEngine = "system"; initSystemTTS(); speakSystem(text); } }); }
}

String downloadWushengAudio(String text, String voiceId) {
    logIf("[TTS-WS] downloadWushengAudio enter, voiceId=" + voiceId);
    try {
        JSONObject req = new JSONObject();
        req.put("voiceId", voiceId);
        req.put("text", text);
        req.put("promptId", "default");
        req.put("preset", wsPreset);
        req.put("break_clone", true);
        req.put("language", "auto");
        req.put("vivid", "expressive".equals(wsPreset));
        req.put("emo_switch", new JSONArray("[0,0,0,0,0]"));
        req.put("speechRate", 1);
        req.put("flash", false);
        req.put("stream", false);
        req.put("seed", -1);
        req.put("srt", false);
        String resp = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            logIf("[TTS-WS] calling httpPostJson attempt=" + (attempt + 1));
            resp = httpPostJson("https://v1.wusound.cn/api/tts/simple-generate", req.toString(), wsBearer);
            logIf("[TTS-WS] httpPostJson returned: " + (resp == null ? "NULL" : "len=" + resp.length()));
            if (resp != null) {
                try {
                    com.alibaba.fastjson2.JSONObject tmpObj = JSON.parseObject(resp);
                    if (tmpObj.getIntValue("status") == 200) break;
                } catch (Exception e) {
                }
            }
            if (attempt == 0) {
                try { Thread.sleep(800); } catch (Exception e) {}
            }
        }
        if (resp == null) return null;
        com.alibaba.fastjson2.JSONObject resObj = JSON.parseObject(resp);
        logIf("[TTS-WS] resp status=" + resObj.getIntValue("status"));
        if (resObj.getIntValue("status") != 200) return null;
        com.alibaba.fastjson2.JSONObject dataObj = resObj.getJSONObject("data");
        if (dataObj == null) return null;
        String audioUrl = dataObj.getString("audio");
        if (audioUrl == null || audioUrl.isEmpty()) return null;
        String path = getCacheDir() + "/ws_" + System.currentTimeMillis() + ".mp3";
        logIf("[TTS-WS] downloading to " + path);
        aiDownloadFile(audioUrl, path);
        File f = new File(path);
        if (f.exists() && f.length() > 0) {
            String fixedPath = fixAudioExt(path);
            logIf("[TTS-WS] file exists=true size=" + f.length() + " path=" + fixedPath);
            return fixedPath;
        }
    } catch (Exception e) {
        logIf("[TTS-WS] download ERROR: " + e.getClass().getName() + " msg=" + e.getMessage());
    }
    return null;
}

// ---- 配音魔方 TTS ----
private void initMofangTTS() {
    if (mfBearer.isEmpty()) {
        logIf("魔方 Key 未配置，回退系统 TTS");
        ttsEngine = "system"; initSystemTTS(); return;
    }
    logIf("魔方 TTS 就绪: " + mfVoiceName);
}

// ---- 轩心云 文转音 TTS ----
private void initFaTTS() {
    logIf("初始化 轩心云 TTS 引擎");
    if (faApiKey.isEmpty()) {
        logIf("轩心云 API Key 未配置，回退系统 TTS");
        ttsEngine = "system"; initSystemTTS(); return;
    }
    logIf("轩心云 TTS 已就绪: voice=" + faVoiceName);
}

// ---- 微软 Edge TTS ----
private void initMsTTS() {
    logIf("初始化微软 Edge TTS 引擎");
    if (msVoiceId == null || msVoiceId.isEmpty()) {
        msVoiceId = "zh-CN-XiaoxiaoNeural";
        msVoiceName = "晓晓(普通话女声)";
    }
    logIf("微软 Edge TTS 已就绪: voice=" + msVoiceName + " shortName=" + msVoiceId);
}

private void speakMofang(final String text, final String voiceId) {
    if (voiceId.isEmpty()) { ttsEngine = "system"; initSystemTTS(); speakSystem(text); return; }
    new Thread(new Runnable() { public void run() { doSpeakMofang(text, voiceId); } }).start();
}

void doSpeakMofang(final String text, final String voiceId) {
    String path = downloadMofangAudio(text, voiceId);
    if (path != null) { playAudioFile(path); }
    else { mainHandler.post(new Runnable() { public void run() { ttsEngine = "system"; initSystemTTS(); speakSystem(text); } }); }
}

String downloadMofangAudio(String text, String voiceId) {
    logIf("[TTS-MF] downloadMofangAudio enter, voiceId=" + voiceId);
    try {
        JSONObject req = new JSONObject();
        req.put("voiceId", voiceId);
        req.put("text", text);
        JSONArray emoVec = new JSONArray();
        for (int m = 0; m < 8; m++) emoVec.put(0);
        req.put("emoVec", emoVec);
        String resp = null;
        int lastStatus = -1;
        for (int attempt = 0; attempt < 2; attempt++) {
            logIf("[TTS-MF] calling httpPostJson attempt=" + (attempt + 1));
            resp = httpPostJson("https://peiyinmofang.com/api/open/v1/tts/simple-generate", req.toString(), mfBearer);
            logIf("[TTS-MF] httpPostJson returned: " + (resp == null ? "NULL" : "len=" + resp.length()));
            if (resp != null) {
                try {
                    com.alibaba.fastjson2.JSONObject tmpObj = JSON.parseObject(resp);
                    lastStatus = tmpObj.getIntValue("status");
                    if (lastStatus == 200) break;
                } catch (Exception e) {
                    lastStatus = -1;
                }
            }
            if (attempt == 0) {
                try { Thread.sleep(800); } catch (Exception e) {}
            }
        }
        if (resp == null) return null;
        com.alibaba.fastjson2.JSONObject resObj = JSON.parseObject(resp);
        logIf("[TTS-MF] resp status=" + resObj.getIntValue("status"));
        if (resObj.getIntValue("status") != 200) return null;
        com.alibaba.fastjson2.JSONObject dataObj = resObj.getJSONObject("data");
        if (dataObj == null) return null;
        String audioUrl = dataObj.getString("audio");
        if (audioUrl == null || audioUrl.isEmpty()) return null;
        String path = getCacheDir() + "/mf_" + System.currentTimeMillis() + ".bin";
        logIf("[TTS-MF] downloading to " + path);
        aiDownloadFile(audioUrl, path);
        File f = new File(path);
        if (f.exists() && f.length() > 0) {
            String realExt = detectAudioExt(path);
            String finalPath = path;
            if (!"unk".equals(realExt)) {
                String renamed = path.substring(0, path.lastIndexOf('.')) + "." + realExt;
                File renamedFile = new File(renamed);
                if (!renamedFile.exists() && f.renameTo(renamedFile)) finalPath = renamed;
            }
            if ("wav".equals(realExt)) {
                finalPath = fixWavSampleRate(finalPath);
            }
            logIf("[TTS-MF] file exists=true size=" + f.length() + " realExt=" + realExt + " finalPath=" + finalPath);
            return finalPath;
        }
    } catch (Exception e) {
        logIf("[TTS-MF] download ERROR: " + e.getClass().getName() + " msg=" + e.getMessage());
    }
    return null;
}

String genTtsVoiceFile(String text) {
    if ("wusheng".equals(ttsEngine)) return downloadWushengAudio(text, wsVoiceId);
    if ("mofang".equals(ttsEngine)) return downloadMofangAudio(text, mfVoiceId);
    if ("fa".equals(ttsEngine)) return downloadFaAudio(text, faVoiceId);
    if ("ms".equals(ttsEngine)) return downloadMsAudio(text, msVoiceId);
    return null;
}

// ==================== 轩心云 文转音 TTS 引擎 ====================
String translateFaName(String name) {
    if (name == null) return "";
    return name.replaceAll("^[0-9a-fA-F]{20,}[\\-_\\s.\\d]*", "");
}

String httpGetNoAuth(String urlStr) {
    HttpURLConnection conn = null;
    java.io.InputStream is = null;
    BufferedReader br = null;
    try {
        URL url = new URL(urlStr);
        conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(20000);
        conn.setDoInput(true);
        conn.setDoOutput(false);
        int code = conn.getResponseCode();
        if (code != 200) {
            logIf("httpGetNoAuth HTTP " + code + " from " + safeHost(urlStr));
            return null;
        }
        is = conn.getInputStream();
        br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append("\n");
        return sb.toString();
    } catch (Exception e) {
        logIf("httpGetNoAuth异常: " + e.getClass().getSimpleName());
        return null;
    } finally {
        try { if (br != null) br.close(); } catch (Exception e) {}
        try { if (is != null) is.close(); } catch (Exception e) {}
        try { if (conn != null) conn.disconnect(); } catch (Exception e) {}
    }
}

String downloadFaAudio(String text, String voiceId) {
    if (voiceId == null || voiceId.isEmpty()) return null;
    try {
        String mp3Path = getCacheDir() + "/fa_" + System.currentTimeMillis() + ".mp3";
        String encText = URLEncoder.encode(text, "UTF-8");
        String apiUrl = "https://www.yx520.ltd/API/wzzyy/api.php?voice=" + voiceId + "&text=" + encText + "&apikey=" + faApiKey;
        String jsonResp = httpGetNoAuth(apiUrl);
        if (jsonResp == null || jsonResp.trim().isEmpty()) return null;
        try {
            org.json.JSONObject json = new org.json.JSONObject(jsonResp);
            String audioUrl = json.optString("url", "");
            if (audioUrl == null || audioUrl.isEmpty()) return null;
            aiDownloadFile(audioUrl, mp3Path);
        } catch (org.json.JSONException e) {
            logIf("轩心云 JSON 解析失败：" + e.getMessage());
            return null;
        }
        File f = new File(mp3Path);
        if (!f.exists() || f.length() == 0) return null;
        String fixedPath = fixAudioExt(mp3Path);
        logIf("[TTS-FA] 轩心云合成成功: size=" + f.length() + " path=" + fixedPath);
        return fixedPath;
    } catch (Exception e) {
        logIf("轩心云 TTS 异常：" + e.getMessage());
    }
    return null;
}

void loadFaVoices() {
    if (faApiKey.isEmpty()) { toast("请先设置 轩心云 密钥"); return; }
    new Thread(new Runnable() {
        public void run() {
            try {
                String listUrl = "https://www.yx520.ltd/API/wzzyy/ys.php";
                String resp = httpGetNoAuth(listUrl);
                if (resp == null || resp.trim().isEmpty()) {
                    mainHandler.post(new Runnable() { public void run() { toast("音色列表为空"); if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); } } });
                    return;
                }
                List list = new ArrayList();
                String[] lines = resp.split("\\n");
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i].trim();
                    if (line.isEmpty()) continue;
                    String[] parts = line.split("\\.\\s+", 2);
                    com.alibaba.fastjson2.JSONObject vo = new com.alibaba.fastjson2.JSONObject();
                    if (parts.length >= 2) {
                        String numId = parts[0].trim();
                        String vName = parts[1].trim();
                        vo.put("id", numId);
                        vo.put("name", vName);
                    } else {
                        vo.put("id", String.valueOf(i + 1));
                        vo.put("name", parts[0].trim());
                    }
                    list.add(vo);
                }
                if (list.isEmpty()) {
                    mainHandler.post(new Runnable() { public void run() { toast("未解析到音色"); if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); } } });
                    return;
                }
                voiceCacheMap.put("fa_voices", list);
                voiceCacheTime.put("fa_voices", System.currentTimeMillis());
                mainHandler.post(new Runnable() { public void run() {
                    toast("音色列表已加载，共" + list.size() + "个");
                    if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                }});
            } catch (Exception e) {
                mainHandler.post(new Runnable() { public void run() {
                    toast("加载失败：" + e.getMessage());
                    if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                }});
            }
        }
    }).start();
}

// ==================== 微软 Edge TTS 引擎 ====================
final String MS_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
final long MS_WIN_EPOCH = 11644473600L;
final String MS_CHROMIUM = "143.0.3650.75";

String msGenerateGec() {
    try {
        long unix = System.currentTimeMillis() / 1000L;
        long ticks = unix + MS_WIN_EPOCH;
        ticks -= ticks % 300L;
        double t = (double) ticks * 1e7;
        String s = String.format("%.0f", t) + MS_TOKEN;
        byte[] data = s.getBytes("UTF-8");
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digest.length; i++) {
            String hex = Integer.toHexString(digest[i] & 0xFF);
            if (hex.length() == 1) sb.append('0');
            sb.append(hex);
        }
        return sb.toString().toUpperCase();
    } catch (Exception e) {
        logIf("msGenerateGec异常: " + e.getMessage());
        return "";
    }
}

String msConnectionId() {
    StringBuilder sb = new StringBuilder();
    java.util.Random r = new java.util.Random();
    for (int i = 0; i < 32; i++) {
        int v = r.nextInt(16);
        sb.append(Integer.toHexString(v));
    }
    return sb.toString().toUpperCase();
}

String msDateString() {
    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", java.util.Locale.US);
    sdf.setTimeZone(java.util.TimeZone.getTimeZone("GMT"));
    return sdf.format(new java.util.Date());
}

// 微软专用短超时 HTTP GET (带浏览器UA)
String msHttpGet(String urlStr) {
    HttpURLConnection conn = null;
    java.io.InputStream is = null;
    BufferedReader br = null;
    try {
        URL url = new URL(urlStr);
        conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);
        conn.setDoInput(true);
        conn.setDoOutput(false);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0");
        conn.setRequestProperty("Accept", "application/json");
        int code = conn.getResponseCode();
        if (code != 200) {
            logIf("msHttpGet HTTP " + code + " from " + safeHost(urlStr));
            return null;
        }
        is = conn.getInputStream();
        br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        return sb.toString();
    } catch (Exception e) {
        logIf("msHttpGet异常: " + e.getMessage());
        return null;
    } finally {
        try { if (br != null) br.close(); } catch (Exception e) {}
        try { if (is != null) is.close(); } catch (Exception e) {}
        try { if (conn != null) conn.disconnect(); } catch (Exception e) {}
    }
}

// 同步抓取微软中文音色列表
List msFetchVoices() {
    List list = new ArrayList();
    try {
        String gec = msGenerateGec();
        String listUrl = "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/voices/list"
            + "?trustedclienttoken=" + MS_TOKEN
            + "&Sec-MS-GEC=" + gec
            + "&Sec-MS-GEC-Version=1-" + MS_CHROMIUM;
        String resp = msHttpGet(listUrl);
        if (resp == null || resp.trim().isEmpty()) return list;
        com.alibaba.fastjson2.JSONArray arr = JSON.parseArray(resp);
        if (arr == null || arr.isEmpty()) return list;
        for (int i = 0; i < arr.size(); i++) {
            com.alibaba.fastjson2.JSONObject item = arr.getJSONObject(i);
            if (item == null) continue;
            String shortName = item.getString("ShortName");
            if (shortName == null || !shortName.startsWith("zh")) continue;
            String locale = item.getString("Locale");
            String friendly = item.getString("FriendlyName");
            String gender = item.getString("Gender");
            String name = formatMsVoiceName(locale, gender, friendly, shortName);
            com.alibaba.fastjson2.JSONObject vo = new com.alibaba.fastjson2.JSONObject();
            vo.put("id", shortName);
            vo.put("name", name);
            list.add(vo);
        }
        boolean hasXiaoxuan = false;
        for (int i = 0; i < list.size(); i++) {
            com.alibaba.fastjson2.JSONObject o = (com.alibaba.fastjson2.JSONObject) list.get(i);
            if ("zh-CN-XiaoxuanNeural".equals(o.getString("id"))) { hasXiaoxuan = true; break; }
        }
        if (!hasXiaoxuan) {
            com.alibaba.fastjson2.JSONObject vo = new com.alibaba.fastjson2.JSONObject();
            vo.put("id", "zh-CN-XiaoxuanNeural");
            vo.put("name", formatMsVoiceName("zh-CN", "Female", "Microsoft Xiaoxuan Online (Natural) - Chinese (Mainland)", "zh-CN-XiaoxuanNeural"));
            list.add(vo);
        }
    } catch (Throwable e) {
        logIf("msFetchVoices异常: " + e);
    }
    return list;
}

// 加载微软音色列表 (异步)
void loadMsVoices() {
    new Thread(new Runnable() {
        public void run() {
            List list = msFetchVoices();
            if (list.isEmpty()) {
                mainHandler.post(new Runnable() { public void run() { toast("微软音色列表加载失败"); if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); } } });
                return;
            }
            voiceCacheMap.put("ms_voices", list);
            voiceCacheTime.put("ms_voices", System.currentTimeMillis());
            mainHandler.post(new Runnable() { public void run() {
                toast("微软音色已加载，共" + list.size() + "个");
                if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
            }});
        }
    }).start();
}

// 微软音色 ShortName -> 中文名映射
String msChineseName(String shortName) {
    if (shortName == null) return "";
    if (shortName.contains("Xiaoxuan")) return "晓萱";
    if (shortName.contains("Xiaoyi")) return "晓伊";
    if (shortName.contains("Yunjian")) return "云健";
    if (shortName.contains("Yunxi")) return "云希";
    if (shortName.contains("Yunxia")) return "云夏";
    if (shortName.contains("Yunyang")) return "云扬";
    if (shortName.contains("Xiaobei")) return "晓北";
    if (shortName.contains("Xiaoni")) return "晓妮";
    if (shortName.contains("HiuGaai")) return "晓佳";
    if (shortName.contains("HiuMaan")) return "晓曼";
    if (shortName.contains("WanLung")) return "云龙";
    if (shortName.contains("HsiaoChen")) return "晓臻";
    if (shortName.contains("YunJhe")) return "云哲";
    if (shortName.contains("HsiaoYu")) return "晓雨";
    if (shortName.contains("Xiaoxiao")) return "晓晓";
    return shortName;
}

// 格式化音色显示名: 中文名(地区·性别)
String formatMsVoiceName(String locale, String gender, String friendly, String shortName) {
    String region = "";
    if (locale != null) {
        if (locale.equals("zh-CN")) region = "普通话";
        else if (locale.equals("zh-HK")) region = "粤语";
        else if (locale.equals("zh-TW")) region = "台湾";
        else if (locale.equals("zh-CN-liaoning")) region = "辽宁";
        else if (locale.equals("zh-CN-shaanxi")) region = "陕西";
    }
    String gen = "女声";
    if (gender != null && gender.toLowerCase().startsWith("male")) gen = "男声";
    String base = msChineseName(shortName);
    if (base == null || base.equals(shortName) || base.isEmpty()) {
        base = friendly != null ? friendly.replace("Microsoft ", "") : shortName;
    }
    return base + "(" + region + "·" + gen + ")";
}

// 将文本经微软 WS 合成到本地 mp3 文件
String downloadMsAudio(String text, String voiceShortName) {
    if (text == null || text.trim().isEmpty()) return null;
    String outPath = getCacheDir() + "/ms_" + System.currentTimeMillis() + ".mp3";
    String host = "speech.platform.bing.com";
    String gec = msGenerateGec();
    String cid = msConnectionId();
    String path = "/consumer/speech/synthesize/readaloud/edge/v1"
        + "?TrustedClientToken=" + MS_TOKEN
        + "&Sec-MS-GEC=" + gec
        + "&Sec-MS-GEC-Version=1-" + MS_CHROMIUM
        + "&ConnectionId=" + cid;

    java.net.Socket sock = null;
    java.io.InputStream is = null;
    java.io.OutputStream os = null;
    try {
        javax.net.ssl.SSLSocketFactory ssf = (javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault();
        sock = ssf.createSocket(host, 443);
        sock.setSoTimeout(60000);
        is = sock.getInputStream();
        os = sock.getOutputStream();

        String wsKey = msRandomKey();
        String handshake = "GET " + path + " HTTP/1.1\r\n"
            + "Host: " + host + "\r\n"
            + "Connection: Upgrade\r\n"
            + "Upgrade: websocket\r\n"
            + "Sec-WebSocket-Key: " + wsKey + "\r\n"
            + "Sec-WebSocket-Version: 13\r\n"
            + "Origin: chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold\r\n"
            + "User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0\r\n"
            + "Accept-Encoding: gzip, deflate, br\r\n"
            + "Accept-Language: en-US,en;q=0.9\r\n"
            + "Pragma: no-cache\r\n"
            + "Cache-Control: no-cache\r\n\r\n";
        os.write(handshake.getBytes("UTF-8"));
        os.flush();

        String respHead = msReadHttpHead(is);
        if (respHead == null || respHead.indexOf(" 101 ") < 0) {
            throw new Exception("WebSocket握手失败");
        }

        String ts = msDateString();
        String speechConfig = "X-Timestamp:" + ts + "\r\n"
            + "Content-Type:application/json; charset=utf-8\r\n"
            + "Path:speech.config\r\n\r\n"
            + "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"true\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}";
        msSendTextFrame(os, speechConfig);

        String ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'>"
            + "<voice name='" + msFullVoiceName(voiceShortName) + "'><prosody pitch='+0Hz' rate='+0%' volume='+0%'>"
            + msEscapeXml(text)
            + "</prosody></voice></speak>";
        String ssmlHeader = "X-RequestId:" + cid + "\r\n"
            + "Content-Type:application/ssml+xml\r\n"
            + "X-Timestamp:" + ts + "Z\r\n"
            + "Path:ssml\r\n\r\n"
            + ssml;
        msSendTextFrame(os, ssmlHeader);

        java.io.ByteArrayOutputStream audioBuf = new java.io.ByteArrayOutputStream();
        boolean turnEnd = false;
        int maxFrames = 5000;
        while (!turnEnd && maxFrames-- > 0) {
            int opcode = is.read();
            if (opcode < 0) break;
            int b1 = is.read();
            if (b1 < 0) break;
            long len = b1 & 0x7F;
            if (len == 126) {
                int h1 = is.read(), h2 = is.read();
                len = ((h1 & 0xFF) << 8) | (h2 & 0xFF);
            } else if (len == 127) {
                long v = 0;
                for (int i = 0; i < 8; i++) v = (v << 8) | (is.read() & 0xFF);
                len = v;
            }
            if (len > 10 * 1024 * 1024) throw new Exception("帧过大");
            byte[] payload = new byte[(int) len];
            int got = 0;
            while (got < len) {
                int n = is.read(payload, got, (int) len - got);
                if (n < 0) throw new Exception("连接中断");
                got += n;
            }
            int op = opcode & 0x0F;
            if (op == 2) {
                msAppendAudio(payload, audioBuf);
            } else if (op == 1) {
                String msg = new String(payload, "UTF-8");
                if (msg.contains("turn.end")) turnEnd = true;
            } else if (op == 8) {
                break;
            }
        }
        byte[] audio = audioBuf.toByteArray();
        if (audio.length < 200) throw new Exception("未收到有效音频");
        FileOutputStream fos = new FileOutputStream(outPath);
        fos.write(audio);
        fos.close();
        logIf("微软TTS合成成功: " + audio.length + " bytes -> " + outPath);
        String fixedPath = fixAudioExt(outPath);
        return fixedPath;
    } catch (Exception e) {
        logIf("微软TTS合成异常: " + e.getMessage());
        return null;
    } finally {
        try { if (os != null) os.close(); } catch (Exception e) {}
        try { if (is != null) is.close(); } catch (Exception e) {}
        try { if (sock != null) sock.close(); } catch (Exception e) {}
    }
}

void msAppendAudio(byte[] payload, java.io.ByteArrayOutputStream audioBuf) {
    try {
        if (payload.length < 3) return;
        int headerLen = ((payload[0] & 0xFF) << 8) | (payload[1] & 0xFF);
        if (headerLen + 2 > payload.length) return;
        String header = new String(payload, 2, headerLen, "UTF-8");
        if (header.contains("Path:audio.metadata")) return;
        if (header.contains("Content-Type:audio/mpeg") || !header.contains("Content-Type:")) {
            audioBuf.write(payload, 2 + headerLen, payload.length - 2 - headerLen);
        }
    } catch (Exception e) {
        logIf("msAppendAudio异常: " + e.getMessage());
    }
}

String msRandomKey() {
    byte[] rnd = new byte[16];
    new java.util.Random().nextBytes(rnd);
    return android.util.Base64.encodeToString(rnd, android.util.Base64.NO_WRAP);
}

String msEscapeXml(String s) {
    if (s == null) return "";
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
}

// ShortName -> 完整音色名
String msFullVoiceName(String shortName) {
    if (shortName == null) return shortName;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([a-z]{2,})-([A-Z]{2,})-(.+Neural)$").matcher(shortName);
    if (m.matches()) {
        String lang = m.group(1);
        String region = m.group(2);
        String name = m.group(3);
        int idx = name.indexOf('-');
        if (idx != -1) {
            region = region + "-" + name.substring(0, idx);
            name = name.substring(idx + 1);
        }
        return "Microsoft Server Speech Text to Speech Voice (" + lang + "-" + region + ", " + name + ")";
    }
    return shortName;
}

// 读取 WS HTTP 握手响应头
String msReadHttpHead(java.io.InputStream is) throws Exception {
    StringBuilder sb = new StringBuilder();
    int c;
    while ((c = is.read()) != -1) {
        sb.append((char) c);
        if (sb.length() >= 4 && sb.substring(sb.length() - 4).equals("\r\n\r\n")) break;
    }
    return sb.toString();
}

// 发送 WS 文本帧 (客户端掩码)
void msSendTextFrame(java.io.OutputStream os, String msg) throws Exception {
    byte[] payload = msg.getBytes("UTF-8");
    java.io.ByteArrayOutputStream frame = new java.io.ByteArrayOutputStream();
    frame.write(0x81);
    int len = payload.length;
    if (len < 126) {
        frame.write(0x80 | len);
    } else if (len < 65536) {
        frame.write(0x80 | 126);
        frame.write((len >> 8) & 0xFF);
        frame.write(len & 0xFF);
    } else {
        frame.write(0x80 | 127);
        for (int i = 7; i >= 0; i--) frame.write((int) ((long) len >> (8 * i)) & 0xFF);
    }
    byte[] mask = new byte[4];
    new java.util.Random().nextBytes(mask);
    frame.write(mask, 0, 4);
    for (int i = 0; i < len; i++) frame.write(payload[i] ^ mask[i % 4]);
    os.write(frame.toByteArray());
    os.flush();
}

// ---- HTTP 工具 ----
String httpGetOk(String urlStr, String bearerToken) {
    try {
        Request request = new Request.Builder()
            .url(urlStr)
            .get()
            .addHeader("Authorization", "Bearer " + bearerToken)
            .addHeader("Accept", "application/json")
            .build();
        Response response = aiClient.newCall(request).execute();
        try {
            int code = response.code();
            if (code != 200) {
                logIf("httpGetOk 失败 code=" + code);
                return null;
            }
            if (response.body() == null) return null;
            return response.body().string();
        } finally {
            try { response.close(); } catch (Exception e) {}
        }
    } catch (Exception e) {
        logIf("httpGetOk 异常: " + e.toString() + " url=" + urlStr);
        return null;
    }
}

String httpPostJson(String urlStr, String jsonBody, String bearerToken) {
    HttpURLConnection c = null;
    OutputStreamWriter w = null;
    BufferedReader r = null;
    try {
        URL u = new URL(urlStr);
        c = (HttpURLConnection) u.openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000); c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "Bearer " + bearerToken);
        c.setRequestProperty("Content-Type", "application/json");
        w = new OutputStreamWriter(c.getOutputStream(), "UTF-8");
        w.write(jsonBody);
        w.flush();
        w.close();
        w = null;
        int code = c.getResponseCode();
        java.io.InputStream is = code == 200 ? c.getInputStream() : c.getErrorStream();
        if (is == null) {
            logIf("httpPostJson 响应体为空 code=" + code);
            return null;
        }
        r = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder(); String l;
        while ((l = r.readLine()) != null) sb.append(l);
        if (code != 200) logIf("httpPostJson 失败 code=" + code + " body=" + sb.toString());
        return sb.toString();
    } catch (Exception e) { return null; }
    finally {
        try { if (r != null) r.close(); } catch (Exception e) {}
        try { if (w != null) w.close(); } catch (Exception e) {}
        try { if (c != null) c.disconnect(); } catch (Exception e) {}
    }
}

void playAudioFile(String filePath) {
    File f = new File(filePath);
    if (!f.exists() || f.length() == 0) return;
    playSeq++;
    final long mySeq = playSeq;
    mainHandler.post(new Runnable() {
        public void run() {
            try {
                if (mySeq != playSeq) return;
                if (mediaPlayer != null) { try { if (mediaPlayer.isPlaying()) mediaPlayer.stop(); mediaPlayer.release(); } catch (Exception e) {} mediaPlayer = null; }
                mediaPlayer = new MediaPlayer();
                mediaPlayer.setDataSource(filePath);
                mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    public void onCompletion(MediaPlayer mp) { try { mp.release(); } catch (Exception e) {} if (mediaPlayer == mp) mediaPlayer = null; }
                });
                mediaPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    public boolean onError(MediaPlayer mp, int what, int extra) { try { mp.release(); } catch (Exception e) {} if (mediaPlayer == mp) mediaPlayer = null; return true; }
                });
                mediaPlayer.prepare(); mediaPlayer.start();
            } catch (Exception e) { logIf("播放异常: " + e.getMessage()); }
        }
    });
}

private String getCacheDir() {
    String dir = JAVA_PATH + "/data/" + pluginId;
    new File(dir).mkdirs();
    return dir;
}

// ---- 音色加载 ----
void loadWuShengVoices() {
    if (wsBearer.isEmpty()) { toast("请先设置悟声密钥"); return; }
    new Thread(new Runnable() {
        public void run() {
            try {
                logIf("悟声加载音色 key长度=" + (wsBearer == null ? 0 : wsBearer.length()));
                String resp = httpGetOk("https://v1.wusound.cn/api/voice?from=upload", wsBearer);
                if (resp == null) { mainHandler.post(new Runnable() { public void run() { toast("接口无数据"); if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); } } }); return; }
                com.alibaba.fastjson2.JSONObject obj = JSON.parseObject(resp);
                int status = obj.getIntValue("status");
                if (status != 200) { mainHandler.post(new Runnable() { public void run() { toast("悟声API返回错误"); if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); } } }); return; }
                com.alibaba.fastjson2.JSONArray arr = obj.getJSONArray("data");
                int n = arr != null ? arr.size() : 0;
                if (n == 0) { mainHandler.post(new Runnable() { public void run() { toast("账号内无音色"); if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); } } }); return; }
                List list = new ArrayList();
                for (int i = 0; i < n; i++) list.add(arr.getJSONObject(i));
                voiceCacheMap.put("wusheng_voices", list);
                voiceCacheTime.put("wusheng_voices", System.currentTimeMillis());
                mainHandler.post(new Runnable() { public void run() {
                    toast("音色列表已加载，共" + list.size() + "个");
                    if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                }});
            } catch (Throwable e) {
                mainHandler.post(new Runnable() { public void run() {
                    toast("加载失败: " + e.getMessage());
                    if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                }});
            }
        }
    }).start();
}

void loadMoFangVoices() {
    if (mfBearer.isEmpty()) { toast("请先设置魔方密钥"); return; }
    new Thread(new Runnable() {
        public void run() {
            try {
                List list = new ArrayList();
                logIf("魔方加载音色 key长度=" + (mfBearer == null ? 0 : mfBearer.length()));
                String resp = httpGetOk("https://peiyinmofang.com/api/open/v1/voices", mfBearer);
                if (resp != null) {
                    try {
                        com.alibaba.fastjson2.JSONObject obj = JSON.parseObject(resp);
                        if (obj.getIntValue("status") == 200) {
                            com.alibaba.fastjson2.JSONArray arr = obj.getJSONArray("data");
                            if (arr != null) {
                                for (int i = 0; i < arr.size(); i++) {
                                    com.alibaba.fastjson2.JSONObject item = arr.getJSONObject(i);
                                    com.alibaba.fastjson2.JSONArray chars = item.getJSONArray("characters");
                                    if (chars != null) { for (int j = 0; j < chars.size(); j++) list.add(chars.getJSONObject(j)); }
                                    else { list.add(item); }
                                }
                            }
                        }
                    } catch (Throwable e) { logIf("魔方voices解析失败: " + e.toString()); }
                }
                resp = httpGetOk("https://peiyinmofang.com/api/open/v1/user-voices", mfBearer);
                if (resp != null) {
                    try {
                        com.alibaba.fastjson2.JSONObject obj = JSON.parseObject(resp);
                        if (obj.getIntValue("status") == 200) {
                            com.alibaba.fastjson2.JSONArray arr = obj.getJSONArray("data");
                            if (arr != null) for (int i = 0; i < arr.size(); i++) list.add(arr.getJSONObject(i));
                        }
                    } catch (Throwable e) { logIf("魔方user-voices解析失败: " + e.toString()); }
                }
                if (list.isEmpty()) {
                    mainHandler.post(new Runnable() { public void run() {
                        toast("未获取到音色，请检查密钥");
                        if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                    }});
                    return;
                }
                voiceCacheMap.put("mofang_voices", list);
                voiceCacheTime.put("mofang_voices", System.currentTimeMillis());
                mainHandler.post(new Runnable() { public void run() {
                    toast("音色列表已加载，共" + list.size() + "个");
                    if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                }});
            } catch (Throwable e) {
                mainHandler.post(new Runnable() { public void run() {
                    toast("加载失败: " + e.getMessage());
                    if (_voiceLoadCallback != null) { Runnable cb = _voiceLoadCallback; _voiceLoadCallback = null; cb.run(); }
                }});
            }
        }
    }).start();
}

void ttsLoadMfVoices() {
    if (_ttsMfKeyEdit == null) { toast("输入框未初始化"); return; }
    mfBearer = _ttsMfKeyEdit.getText().toString().trim();
    if (mfBearer.isEmpty()) { toast("请先输入魔方 Key"); return; }
    showVoiceSelectDialog("mofang");
}

void ttsLoadWsVoices() {
    if (_ttsWsKeyEdit == null) { toast("输入框未初始化"); return; }
    wsBearer = _ttsWsKeyEdit.getText().toString().trim();
    if (wsBearer.isEmpty()) { toast("请先输入悟声 Key"); return; }
    showVoiceSelectDialog("wusheng");
}

void ttsLoadFaVoices() {
    if (_ttsFaKeyEdit == null) { toast("输入框未初始化"); return; }
    faApiKey = _ttsFaKeyEdit.getText().toString().trim();
    if (faApiKey.isEmpty()) { toast("请先输入轩心云 API Key"); return; }
    showVoiceSelectDialog("fa");
}

void ttsLoadMsVoices() {
    showVoiceSelectDialog("ms");
}

// ==================== 音色选择弹窗 (仿智能TTS MD模式) ====================
void showVoiceSelectDialog(final String engineType) {
    List cached = (List) voiceCacheMap.get(engineType + "_voices");
    showVoiceSelectDialogInternal(engineType, cached);
}

void showVoiceSelectDialogInternal(String engineType, List cachedList) {

    final Activity ctx = getTopActivity();
    if (ctx == null) { toast("无法获取上下文"); return; }

    final List[] voiceListRef = new List[]{cachedList};
    final boolean[] loadFinished = new boolean[]{false};

    LinearLayout root = new LinearLayout(ctx);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(24, 20, 24, 20);

    String title;
    int loadedCount = (voiceListRef[0] == null) ? 0 : voiceListRef[0].size();
    if ("mofang".equals(engineType)) title = "魔方音色 (" + loadedCount + "个)";
    else if ("fa".equals(engineType)) title = "轩心云音色 (" + loadedCount + "个)";
    else if ("ms".equals(engineType)) title = "微软音色 (" + loadedCount + "个)";
    else title = "悟声音色 (" + loadedCount + "个)";
    final TextView tvTitle = new TextView(ctx);
    tvTitle.setText(title);
    tvTitle.setTextSize(16);
    tvTitle.setTextColor(Color.parseColor(UI_COLOR_TITLE));
    tvTitle.setPadding(0, 0, 0, 16);
    try { tvTitle.getPaint().setFakeBoldText(true); } catch (Exception e) {}
    root.addView(tvTitle);

    final EditText searchEdit = new EditText(ctx);
    searchEdit.setHint("搜索音色名称…");
    searchEdit.setHintTextColor(Color.parseColor("#9E9E9E"));
    searchEdit.setTextColor(Color.parseColor("#333333"));
    searchEdit.setTextSize(13);
    searchEdit.setSingleLine(true);
    searchEdit.setBackground(getRoundedBg(Color.parseColor("#F3F4F6"), 30));
    searchEdit.setPadding(20, 14, 20, 14);
    LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-1, -2);
    searchLp.setMargins(0, 0, 0, 12);
    searchEdit.setLayoutParams(searchLp);
    root.addView(searchEdit);

    final ScrollView sv = new ScrollView(ctx);
    final LinearLayout listLayout = new LinearLayout(ctx);
    listLayout.setOrientation(LinearLayout.VERTICAL);
    sv.addView(listLayout);
    LinearLayout.LayoutParams svParams = new LinearLayout.LayoutParams(-1, 0);
    svParams.weight = 1;
    root.addView(sv, svParams);

    final String currentId;
    if ("mofang".equals(engineType)) currentId = mfVoiceId;
    else if ("fa".equals(engineType)) currentId = faVoiceId;
    else if ("ms".equals(engineType)) currentId = msVoiceId;
    else currentId = wsVoiceId;
    final int[] selIdx = new int[]{-1};
    final ArrayList allRbsList = new ArrayList();
    final ArrayList filteredIdx = new ArrayList();

    final Runnable renderVoiceList = new Runnable() {
        public void run() {
            listLayout.removeAllViews();
            allRbsList.clear();
            int n = filteredIdx.size();
            for (int j = 0; j < n; j++) {
                final int i = ((Integer) filteredIdx.get(j)).intValue();
                com.alibaba.fastjson2.JSONObject vo = (com.alibaba.fastjson2.JSONObject) voiceListRef[0].get(i);
                String vid = "mofang".equals(engineType) ? vo.getString("voice_id") : vo.getString("id");
                String vname = vo.getString("name");
                if ("wusheng".equals(engineType)) vname = translateWsName(vname);
                if ("fa".equals(engineType)) vname = translateFaName(vname);
                if ("ms".equals(engineType)) {
                    String cn = msChineseName(vid);
                    if (cn != null && !cn.isEmpty() && !cn.equals(vid)) vname = cn + " " + vname;
                }
                int rbId = j + 1000;

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                GradientDrawable border = new GradientDrawable();
                border.setColor(Color.TRANSPARENT);
                border.setStroke(1, Color.parseColor("#E0E0E0"));
                border.setCornerRadius(8f);
                row.setBackgroundDrawable(border);
                row.setPadding(4, 2, 4, 2);

                RadioButton rb = new RadioButton(ctx);
                rb.setText((j + 1) + ". " + vname);
                rb.setTextSize(13);
                rb.setTextColor(Color.parseColor("#333333"));
                rb.setPadding(16, 12, 12, 12);
                rb.setId(rbId);
                rb.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
                allRbsList.add(rb);
                if (vid.equals(currentId)) { rb.setChecked(true); selIdx[0] = i; }

                rb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        int clickedId = ((RadioButton) v).getId();
                        selIdx[0] = ((Integer) filteredIdx.get(clickedId - 1000)).intValue();
                        for (int k = 0; k < allRbsList.size(); k++) {
                            ((RadioButton) allRbsList.get(k)).setChecked(((RadioButton) allRbsList.get(k)).getId() == clickedId);
                        }
                    }
                });
                row.addView(rb);

                // 试听按钮 (TextView 替代 Button，避免 Dialog+ScrollView 拦截触摸)
                TextView btnPreview = new TextView(ctx);
                btnPreview.setText("试听");
                btnPreview.setTextSize(11);
                btnPreview.setTextColor(Color.parseColor("#FFFFFF"));
                btnPreview.setClickable(true);
                btnPreview.setGravity(Gravity.CENTER);
                GradientDrawable previewBg = new GradientDrawable();
                previewBg.setColor(Color.parseColor("#1A73E8"));
                previewBg.setCornerRadius(6f);
                btnPreview.setBackgroundDrawable(previewBg);
                btnPreview.setPadding(10, 6, 10, 6);
                btnPreview.setId(j + 5000);
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-2, -2);
                pLp.setMargins(4, 0, 8, 8);
                pLp.gravity = Gravity.CENTER_VERTICAL;
                btnPreview.setLayoutParams(pLp);

                btnPreview.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        int idx = v.getId() - 5000;
                        int origIdx = ((Integer) filteredIdx.get(idx)).intValue();
                        selIdx[0] = origIdx;
                        for (int k = 0; k < allRbsList.size(); k++) {
                            ((RadioButton) allRbsList.get(k)).setChecked(((RadioButton) allRbsList.get(k)).getId() == idx + 1000);
                        }
                        com.alibaba.fastjson2.JSONObject selVo = (com.alibaba.fastjson2.JSONObject) voiceListRef[0].get(origIdx);
                        if ("mofang".equals(engineType)) {
                            previewMoFangVoice(selVo.getString("voice_id"), selVo.getString("name"));
                        } else if ("fa".equals(engineType)) {
                            previewFaVoice(selVo.getString("id"), translateFaName(selVo.getString("name")));
                        } else if ("ms".equals(engineType)) {
                            previewMsVoice(selVo.getString("id"), selVo.getString("name"));
                        } else {
                            previewWushengVoice(selVo.getString("id"), translateWsName(selVo.getString("name")));
                        }
                    }
                });
                row.addView(btnPreview);

                listLayout.addView(row);
            }
            if (n == 0) {
                TextView emptyTv = new TextView(ctx);
                if (voiceListRef[0] == null || voiceListRef[0].isEmpty()) {
                    emptyTv.setText(loadFinished[0] ? "音色加载失败或无可用音色" : "正在加载音色列表...");
                } else {
                    emptyTv.setText("没有匹配的音色");
                }
                emptyTv.setTextColor(Color.parseColor("#999999"));
                emptyTv.setGravity(Gravity.CENTER);
                emptyTv.setPadding(0, 40, 0, 40);
                listLayout.addView(emptyTv);
            }
        }
    };

    for (int i = 0; i < (voiceListRef[0] == null ? 0 : voiceListRef[0].size()); i++) filteredIdx.add(Integer.valueOf(i));
    renderVoiceList.run();

    searchEdit.addTextChangedListener(new TextWatcher() {
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        public void onTextChanged(CharSequence s, int start, int before, int count) {}
        public void afterTextChanged(Editable s) {
            String kw = s.toString().trim().toLowerCase();
            filteredIdx.clear();
            if (voiceListRef[0] == null) { renderVoiceList.run(); return; }
            for (int i = 0; i < voiceListRef[0].size(); i++) {
                com.alibaba.fastjson2.JSONObject vo = (com.alibaba.fastjson2.JSONObject) voiceListRef[0].get(i);
                String name = vo.getString("name");
                if (name == null) name = "";
                String vid = "mofang".equals(engineType) ? vo.getString("voice_id") : vo.getString("id");
                String disp = name;
                if ("wusheng".equals(engineType)) disp = translateWsName(name);
                if ("fa".equals(engineType)) disp = translateFaName(name);
                if ("ms".equals(engineType)) {
                    String cn = msChineseName(vid);
                    if (cn != null && !cn.isEmpty() && !cn.equals(vid)) disp = cn + " " + disp;
                }
                boolean hit = name.toLowerCase().contains(kw)
                    || disp.toLowerCase().contains(kw)
                    || (vid != null && vid.toLowerCase().contains(kw));
                if (kw.isEmpty() || hit) filteredIdx.add(Integer.valueOf(i));
            }
            renderVoiceList.run();
        }
    });

    LinearLayout btnBar = new LinearLayout(ctx);
    btnBar.setGravity(Gravity.END);
    btnBar.setPadding(0, 16, 0, 0);

    Button btnSave = new Button(ctx);
    btnSave.setText("保存选择");
    btnSave.setTextSize(14);
    btnSave.setPadding(30, 16, 30, 16);
    btnBar.addView(btnSave);

    root.addView(btnBar);

    final android.app.Dialog dlg = new android.app.Dialog(ctx);
    dlg.setCancelable(true);
    dlg.setCanceledOnTouchOutside(true);
    dlg.setContentView(root);

    Window w = dlg.getWindow();
    if (w != null) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor("#FFFFFF"));
        gd.setCornerRadius(16f);
        w.setBackgroundDrawable(gd);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.width = (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.85);
        lp.height = (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.55);
        w.setAttributes(lp);
    }
    dlg.show();

    btnSave.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { saveVoiceSelection(engineType, selIdx[0], voiceListRef[0], dlg); }
    });

    if (voiceListRef[0] == null || voiceListRef[0].isEmpty()) {
        _voiceLoadCallback = new Runnable() {
            public void run() {
                if (dlg == null || !dlg.isShowing()) return;
                List vl = (List) voiceCacheMap.get(engineType + "_voices");
                if (vl == null || vl.isEmpty()) {
                    loadFinished[0] = true;
                    filteredIdx.clear();
                    renderVoiceList.run();
                    return;
                }
                loadFinished[0] = true;
                voiceListRef[0] = vl;
                filteredIdx.clear();
                for (int i = 0; i < vl.size(); i++) filteredIdx.add(Integer.valueOf(i));
                int loadedCount = vl.size();
                String newTitle;
                if ("mofang".equals(engineType)) newTitle = "魔方音色 (" + loadedCount + "个)";
                else if ("fa".equals(engineType)) newTitle = "轩心云音色 (" + loadedCount + "个)";
                else if ("ms".equals(engineType)) newTitle = "微软音色 (" + loadedCount + "个)";
                else newTitle = "悟声音色 (" + loadedCount + "个)";
                tvTitle.setText(newTitle);
                renderVoiceList.run();
            }
        };
        if ("mofang".equals(engineType)) {
            loadMoFangVoices();
        } else if ("fa".equals(engineType)) {
            loadFaVoices();
        } else if ("ms".equals(engineType)) {
            loadMsVoices();
        } else {
            loadWuShengVoices();
        }
    }
}

void saveVoiceSelection(String engineType, int selIdx, List voiceList, android.app.Dialog dlg) {
    if (selIdx < 0) { toast("请选择一个音色"); return; }
    com.alibaba.fastjson2.JSONObject vo = (com.alibaba.fastjson2.JSONObject) voiceList.get(selIdx);
    if ("mofang".equals(engineType)) {
        mfVoiceId = vo.getString("voice_id");
        mfVoiceName = vo.getString("name");
        putString(KEY_MF_VOICE_ID, mfVoiceId);
        putString(KEY_MF_VOICE_NAME, mfVoiceName);
        toast("已选择魔方音色: " + mfVoiceName);
    } else if ("fa".equals(engineType)) {
        faVoiceId = vo.getString("id");
        faVoiceName = translateFaName(vo.getString("name"));
        putString(KEY_FA_VOICE_ID, faVoiceId);
        putString(KEY_FA_VOICE_NAME, faVoiceName);
        toast("已选择轩心云音色: " + faVoiceName);
    } else if ("ms".equals(engineType)) {
        msVoiceId = vo.getString("id");
        msVoiceName = vo.getString("name");
        putString(KEY_MS_VOICE_ID, msVoiceId);
        putString(KEY_MS_VOICE_NAME, msVoiceName);
        toast("已选择微软音色: " + msVoiceName);
    } else {
        wsVoiceId = vo.getString("id");
        wsVoiceName = translateWsName(vo.getString("name"));
        putString(KEY_WS_VOICE_ID, wsVoiceId);
        putString(KEY_WS_VOICE_NAME, wsVoiceName);
        toast("已选择悟声音色: " + wsVoiceName);
    }
    try { if (dlg != null && dlg.isShowing()) dlg.dismiss(); } catch (Exception e) {}
}

// ---- 试听方法 ----
void previewMoFangVoice(String voiceId, String voiceName) {
    toast("正在试听: " + voiceName);
    speakMofang("你好，这是配音魔方试听音色", voiceId);
}

void previewWushengVoice(String voiceId, String voiceName) {
    toast("正在试听: " + voiceName);
    speakWusheng("你好，这是悟声试听音色", voiceId);
}

void previewFaVoice(String voiceId, String voiceName) {
    toast("正在试听: " + voiceName);
    new Thread(new Runnable() {
        public void run() {
            final String path = downloadFaAudio("你好，这是轩心云试听音色", voiceId);
            mainHandler.post(new Runnable() {
                public void run() {
                    if (path != null) { playAudioFile(path); }
                    else { toast("轩心云 试听失败"); }
                }
            });
        }
    }).start();
}

void previewMsVoice(String voiceId, String voiceName) {
    toast("正在试听: " + voiceName);
    new Thread(new Runnable() {
        public void run() {
            final String path = downloadMsAudio("你好，这是微软Edge TTS试听音色", voiceId);
            mainHandler.post(new Runnable() {
                public void run() {
                    if (path != null) { playAudioFile(path); }
                    else { toast("微软试听失败"); }
                }
            });
        }
    }).start();
}

private String pluginExecuteRequest(Request.Builder builder) {
    try {
        Response response = aiClient.newCall(builder.build()).execute();
        try {
            if (!response.isSuccessful()) {
                logIf("请求失败 code=" + response.code() + " url=" + builder.build().url());
                return null;
            }
            if (response.body() == null) return null;
            return response.body().string();
        } finally {
            try { response.close(); } catch (Exception e) {}
        }
    } catch (Exception e) {
        logIf("请求执行异常: " + e.toString());
        return null;
    }
}

private String pluginHttpGet(String url, Map header) {
    Request.Builder builder = new Request.Builder().url(url).get();
    if (header != null) {
        for (Object key : header.keySet()) builder.addHeader((String)key, (String)header.get(key));
    }
    return pluginExecuteRequest(builder);
}

private String pluginHttpPost(String url, String data, Map header) {
    RequestBody body = RequestBody.create(MediaType.parse("application/json"), data);
    Request.Builder builder = new Request.Builder().url(url).post(body);
    if (header != null) {
        for (Object key : header.keySet()) builder.addHeader((String)key, (String)header.get(key));
    }
    return pluginExecuteRequest(builder);
}

// ==================== QQ音乐API ====================
private JSONObject QQSearch(String MusicName) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject commObj = new JSONObject();
    commObj.put("ct", "19");
    commObj.put("cv", "1882");
    commObj.put("uin", "3449496653");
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

private JSONObject QQPpurl(String id) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject commObj = new JSONObject();
    commObj.put("ct", "11");
    commObj.put("cv", "22060004");
    commObj.put("tmeAppID", "ztelite");
    commObj.put("OpenUDID", "nouid");
    commObj.put("uid", "3449496653");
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

private JSONObject GetVkey(String filename, String songmid) throws Exception {
    JSONObject jsonRequest = new JSONObject();
    JSONObject commObj = new JSONObject();
    commObj.put("ct", "11");
    commObj.put("cv", "22060004");
    commObj.put("tmeAppID", "ztelite");
    commObj.put("OpenUDID", "nouid");
    commObj.put("uid", "3449496653");
    jsonRequest.put("comm", commObj);
    JSONObject requestObj = new JSONObject();
    requestObj.put("module", "music.vkey.GetVkey");
    requestObj.put("method", "UrlGetVkey");
    JSONObject paramObj = new JSONObject();
    paramObj.put("guid", "Yun");
    JSONArray songmidArray = new JSONArray();
    songmidArray.put(songmid);
    paramObj.put("songmid", songmidArray);
    if (filename != null && !filename.isEmpty()) {
        JSONArray filenameArray = new JSONArray();
        filenameArray.put("M500" + filename + ".mp3");
        paramObj.put("filename", filenameArray);
    }
    requestObj.put("param", paramObj);
    jsonRequest.put("request", requestObj);
    return jsonRequest;
}

private JSONObject QQVkey(String mid, String ppurl) throws Exception {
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

// ==================== QQ音乐卡片点歌 ====================
private void getQQMusic(final String group, final String song, final long msgId, final String senderWxid, final String customSinger) {
    new Thread(new Runnable(){
        public void run() {
            try {
                JSONObject searchRequest = QQSearch(song);
                String searchResponse = pluginHttpGet("http://u.y.qq.com/cgi-bin/musicu.fcg?data=" + searchRequest.toString(), null);

                if (searchResponse == null || searchResponse.isEmpty()) {
                    logIf("QQ音乐搜索响应为空");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                JSONObject searchResult = new JSONObject(searchResponse);
                JSONObject searchMusic = searchResult.optJSONObject("searchMusic");
                if (searchMusic == null) {
                    logIf("QQ音乐: searchMusic为空");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                JSONObject dataObj = searchMusic.optJSONObject("data");
                if (dataObj == null) {
                    logIf("QQ音乐: data为空");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                JSONObject bodyObj = dataObj.optJSONObject("body");
                if (bodyObj == null) {
                    logIf("QQ音乐: body为空");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                JSONObject songObj = bodyObj.optJSONObject("song");
                if (songObj == null) {
                    logIf("QQ音乐: song为空");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                JSONArray songList = songObj.optJSONArray("list");
                if (songList == null || songList.length() == 0) {
                    logIf("QQ音乐未搜索到歌曲: " + song);
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                JSONObject musicDetail = songList.getJSONObject(0);
                JSONObject albumObj = musicDetail.optJSONObject("album");
                JSONObject fileObj = musicDetail.optJSONObject("file");
                String pmid        = albumObj == null ? "" : albumObj.optString("pmid", "");
                String mediamid    = fileObj == null ? "" : fileObj.optString("media_mid", "");
                String singer      = "";
                JSONArray singerArray = musicDetail.optJSONArray("singer");
                if (singerArray != null && singerArray.length() > 0) {
                    singer = singerArray.optJSONObject(0).optString("name", "");
                }
                String name        = musicDetail.optString("name", "");
                String mid         = musicDetail.optString("mid", "");
                String id          = musicDetail.optString("id", "");

                if (TextUtils.isEmpty(mid) || TextUtils.isEmpty(id)) {
                    logIf("QQ音乐缺少mid或id");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                String audioUrl = getQQMusicAudioUrl(mid, id);
                if (TextUtils.isEmpty(audioUrl)) {
                    logIf("QQ音乐获取音频地址失败");
                    getKuwoMusic(group, song, msgId, senderWxid, customSinger);
                    return;
                }

                String pic = "http://y.gtimg.cn/music/photo_new/T002R500x500M000" + pmid + ".jpg";
                Map header = new HashMap();
                header.put("user-agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/92.0.4515.105 Safari/537.36");
                header.put("referer", "https://y.qq.com/");
                String getlyric = pluginHttpGet("http://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?format=json&nobase64=1&songmid=" + mid, header);
                String lyric = "";
                if (getlyric != null && !getlyric.isEmpty()) {
                    JSONObject lyricObj = new JSONObject(getlyric);
                    if (lyricObj.has("lyric")) lyric = lyricObj.getString("lyric");
                }

                ai_sendProcessedMusicMsg(group, name, singer, audioUrl, lyric, pic, msgId, senderWxid, customSinger);

            } catch (Exception e) {
                logIf("QQ音乐点歌异常: " + e.toString());
                getKuwoMusic(group, song, msgId, senderWxid, customSinger);
            }
        }
    }).start();
}

// ==================== 获取QQ音乐音频地址 ====================
private String getQQMusicAudioUrl(String mid, String id) {
    try {
        // 方法1: 尝试通过ppurl获取
        JSONObject ppurlRequest = QQPpurl(id);
        String ppurlResponse = pluginHttpPost("http://u.y.qq.com/cgi-bin/musicu.fcg", ppurlRequest.toString(), null);

        if (ppurlResponse != null && !ppurlResponse.isEmpty()) {
            JSONObject ppurlResult = new JSONObject(ppurlResponse);
            JSONObject requestObj = ppurlResult.optJSONObject("request");
            if (requestObj != null) {
                JSONObject dataObj = requestObj.optJSONObject("data");
                if (dataObj != null) {
                    JSONArray tracks = dataObj.optJSONArray("tracks");
                    if (tracks != null && tracks.length() > 0) {
                        JSONObject track = tracks.optJSONObject(0);
                        if (track != null) {
                            JSONObject control = track.optJSONObject("control");
                            if (control != null) {
                                String ppurl = control.optString("ppurl", "");
                                if (!TextUtils.isEmpty(ppurl)) {
                                    JSONObject vkeyRequest = QQVkey(mid, ppurl);
                                    String vkeyResponse = pluginHttpPost("http://u.y.qq.com/cgi-bin/musicu.fcg", vkeyRequest.toString(), null);
                                    if (vkeyResponse != null && !vkeyResponse.isEmpty()) {
                                        JSONObject vkeyResult = new JSONObject(vkeyResponse);
                                        JSONObject requestObj2 = vkeyResult.optJSONObject("request");
                                        if (requestObj2 != null) {
                                            JSONObject dataObj2 = requestObj2.optJSONObject("data");
                                            if (dataObj2 != null) {
                                                JSONObject dataData = dataObj2.optJSONObject("data");
                                                if (dataData != null) {
                                                    JSONObject yunObj = dataData.optJSONObject("Yun");
                                                    if (yunObj != null) {
                                                        String purl = yunObj.optString("purl", "");
                                                        if (!TextUtils.isEmpty(purl)) {
                                                            return purl;
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 方法2: 尝试通过GetVkey获取
        JSONObject GetVkeyObj = GetVkey("", mid);
        String UrlGetVkey = pluginHttpPost("http://u.y.qq.com/cgi-bin/musicu.fcg", GetVkeyObj.toString(), null);
        if (UrlGetVkey != null && !UrlGetVkey.isEmpty()) {
            JSONObject UrlGetVkeyObj = new JSONObject(UrlGetVkey);
            JSONObject requestObj = UrlGetVkeyObj.optJSONObject("request");
            if (requestObj != null) {
                JSONObject dataObj = requestObj.optJSONObject("data");
                if (dataObj != null) {
                    JSONArray midurlinfo = dataObj.optJSONArray("midurlinfo");
                    if (midurlinfo != null && midurlinfo.length() > 0) {
                        JSONObject info = midurlinfo.optJSONObject(0);
                        if (info != null) {
                            String flowurl = info.optString("flowurl", "");
                            if (!TextUtils.isEmpty(flowurl)) {
                                return "http://aqqmusic.tc.qq.com/" + flowurl;
                            }
                        }
                    }
                }
            }
        }

        return null;
    } catch (Exception e) {
        logIf("获取QQ音乐音频地址异常: " + e.toString());
        return null;
    }
}

// ==================== QQ音乐语音点歌 ====================
private boolean getQQMusicVoice(final String group, final String song, final String senderWxid, final String customSinger) {
    try {
        logIf("QQ音乐语音点歌开始: " + song);

        JSONObject searchRequest = QQSearch(song);
        String searchResponse = pluginHttpGet("http://u.y.qq.com/cgi-bin/musicu.fcg?data=" + searchRequest.toString(), null);

        if (searchResponse == null || searchResponse.isEmpty()) {
            logIf("QQ音乐搜索响应为空");
            return false;
        }

        JSONObject searchResult = new JSONObject(searchResponse);
        JSONObject searchMusic = searchResult.optJSONObject("searchMusic");
        if (searchMusic == null) {
            logIf("QQ音乐: searchMusic为空");
            return false;
        }

        JSONObject dataObj = searchMusic.optJSONObject("data");
        if (dataObj == null) {
            logIf("QQ音乐: data为空");
            return false;
        }

        JSONObject bodyObj = dataObj.optJSONObject("body");
        if (bodyObj == null) {
            logIf("QQ音乐: body为空");
            return false;
        }

        JSONObject songObj = bodyObj.optJSONObject("song");
        if (songObj == null) {
            logIf("QQ音乐: song为空");
            return false;
        }

        JSONArray songList = songObj.optJSONArray("list");
        if (songList == null || songList.length() == 0) {
            logIf("QQ音乐语音搜索失败: 无歌曲列表");
            return false;
        }

        JSONObject musicDetail = songList.getJSONObject(0);
        String name = musicDetail.optString("name", "");
        String mid = musicDetail.optString("mid", "");
        String id = musicDetail.optString("id", "");

        if (TextUtils.isEmpty(mid) || TextUtils.isEmpty(id)) {
            logIf("QQ音乐: 缺少mid或id");
            return false;
        }

        String singer = "";
        JSONArray singerArray = musicDetail.optJSONArray("singer");
        if (singerArray != null && singerArray.length() > 0) {
            singer = singerArray.optJSONObject(0).optString("name", "");
        }

        String audioUrl = getQQMusicAudioUrl(mid, id);
        if (TextUtils.isEmpty(audioUrl)) {
            logIf("QQ音乐获取音频地址失败");
            return false;
        }

        logIf("QQ音乐音频地址: " + audioUrl);

        String cacheDirPath = JAVA_PATH + "/data/" + pluginId;
        File cacheDir = new File(cacheDirPath);
        if (!cacheDir.exists()) cacheDir.mkdirs();

        String ext = ".mp3";
        if (audioUrl.contains(".ogg")) ext = ".ogg";
        else if (audioUrl.contains(".m4a")) ext = ".m4a";
        else if (audioUrl.contains(".aac")) ext = ".aac";

        final String audioPath = cacheDirPath + "/qqmusic_voice_" + System.currentTimeMillis() + ext;
        logIf("下载路径: " + audioPath);

        boolean downloadSuccess = aiDownloadFile(audioUrl, audioPath);
        if (!downloadSuccess) {
            logIf("QQ音乐音频下载失败");
            return false;
        }

        File audioFile = new File(audioPath);
        if (!audioFile.exists() || audioFile.length() == 0) {
            logIf("QQ音乐音频文件无效");
            return false;
        }

        logIf("QQ音乐音频下载完成: " + audioPath + " 大小: " + audioFile.length());

        convertAndSendAudio(group, audioPath, name, singer, senderWxid, customSinger);
        return true;

    } catch (Exception e) {
        logIf("QQ音乐语音点歌异常: " + e.toString());
        return false;
    }
}

// ==================== 下载文件通用方法 ====================
private boolean aiDownloadFile(String urlStr, String savePath) {
    HttpURLConnection conn = null;
    InputStream input = null;
    FileOutputStream output = null;
    try {
        URL url = new URL(urlStr);
        conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(60000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        conn.setInstanceFollowRedirects(true);
        conn.connect();

        int responseCode = conn.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK) {
            logIf("下载返回码: " + responseCode);
            return false;
        }

        input = conn.getInputStream();
        output = new FileOutputStream(savePath + ".tmp");
        byte[] buffer = new byte[16384];
        int len;
        while ((len = input.read(buffer)) != -1) {
            output.write(buffer, 0, len);
        }
        output.flush();
        output.close();
        output = null;

        File tmpFile = new File(savePath + ".tmp");
        File destFile = new File(savePath);
        if (!tmpFile.renameTo(destFile)) {
            java.io.FileInputStream fin = new java.io.FileInputStream(tmpFile);
            output = new FileOutputStream(destFile);
            byte[] buf = new byte[16384];
            int n;
            while ((n = fin.read(buf)) != -1) output.write(buf, 0, n);
            output.flush();
            output.close();
            output = null;
            fin.close();
            tmpFile.delete();
        }
        return true;

    } catch (Exception e) {
        logIf("下载异常: " + e.toString());
        try { new File(savePath + ".tmp").delete(); } catch (Exception e2) {}
        return false;
    } finally {
        try { if (input != null) input.close(); } catch (Exception e) {}
        try { if (output != null) output.close(); } catch (Exception e) {}
        if (conn != null) conn.disconnect();
    }
}

// 嗅探真实音频扩展名（读取文件头），返回 "wav"/"mp3"/"m4a"/"ogg"/"amr"/"aac"/"unk"
String detectAudioExt(String filePath) {
    java.io.FileInputStream fis = null;
    try {
        fis = new java.io.FileInputStream(filePath);
        byte[] hdr = new byte[16];
        int n = fis.read(hdr);
        if (n < 4) return "unk";
        if (n >= 12 && hdr[0] == 'R' && hdr[1] == 'I' && hdr[2] == 'F' && hdr[3] == 'F'
                && hdr[8] == 'W' && hdr[9] == 'A' && hdr[10] == 'V' && hdr[11] == 'E') return "wav";
        if (n >= 8 && hdr[4] == 'f' && hdr[5] == 't' && hdr[6] == 'y' && hdr[7] == 'p') return "m4a";
        if (n >= 4 && hdr[0] == 'O' && hdr[1] == 'g' && hdr[2] == 'g' && hdr[3] == 'S') return "ogg";
        if (n >= 3 && hdr[0] == '#' && hdr[1] == '!' && hdr[2] == 'A') return "amr";
        if (n >= 2 && hdr[0] == (byte) 0xFF && (hdr[1] == (byte) 0xFB || hdr[1] == (byte) 0xF3 || hdr[1] == (byte) 0xF2 || hdr[1] == (byte) 0xF1)) return "mp3";
        if (n >= 3 && hdr[0] == 'I' && hdr[1] == 'D' && hdr[2] == '3') return "mp3";
        return "unk";
    } catch (Exception e) {
        logIf("嗅探文件头异常: " + e.toString());
        return "unk";
    } finally {
        try { if (fis != null) fis.close(); } catch (Exception e) {}
    }
}

String fixAudioExt(String filePath) {
    String ext = detectAudioExt(filePath);
    if ("unk".equals(ext)) return filePath;
    String lower = filePath.toLowerCase();
    String cur = lower.substring(lower.lastIndexOf('.') + 1);
    if (ext.equals(cur)) return filePath;
    String newPath = filePath.substring(0, filePath.lastIndexOf('.')) + "." + ext;
    File src = new File(filePath);
    File dst = new File(newPath);
    if (!dst.exists() && src.renameTo(dst)) {
        logIf("音频扩展名校正: " + cur + " -> " + ext + " path=" + newPath);
        return newPath;
    }
    return filePath;
}

// 魔方 WAV 采样率修复：22050Hz 重采样到 24000Hz，否则转 Silk/播放异常（"滴一声"）
String fixWavSampleRate(String wavPath) {
    try {
        File f = new File(wavPath);
        int len = (int) f.length();
        if (len <= 44) return wavPath;
        java.io.FileInputStream fis = new java.io.FileInputStream(f);
        byte[] hdr = new byte[44];
        if (fis.read(hdr) < 44) { fis.close(); return wavPath; }
        if (hdr[0] != 'R' || hdr[1] != 'I' || hdr[2] != 'F' || hdr[3] != 'F') { fis.close(); return wavPath; }
        int sr = (hdr[24] & 0xFF) | ((hdr[25] & 0xFF) << 8) | ((hdr[26] & 0xFF) << 16) | ((hdr[27] & 0xFF) << 24);
        if (sr == 24000) { fis.close(); return wavPath; }
        if (sr != 22050) { fis.close(); return wavPath; }
        byte[] pcm = new byte[len - 44];
        fis.read(pcm);
        fis.close();
        int inSamples = pcm.length / 2;
        int outSamples = inSamples * 147 / 160;
        byte[] outPcm = new byte[outSamples * 2];
        for (int i = 0; i < outSamples; i++) {
            int pos = i * 160 / 147;
            if (pos >= inSamples) pos = inSamples - 1;
            int off = pos * 2;
            outPcm[i * 2] = pcm[off];
            outPcm[i * 2 + 1] = pcm[off + 1];
        }
        String newPath = getCacheDir() + "/mf_" + System.currentTimeMillis() + "_24k.wav";
        java.io.FileOutputStream fos = new java.io.FileOutputStream(newPath);
        int dLen = outPcm.length;
        int fSize = 36 + dLen;
        fos.write(new byte[]{'R','I','F','F'});
        fos.write(new byte[]{(byte)(fSize & 0xFF), (byte)((fSize>>8)&0xFF), (byte)((fSize>>16)&0xFF), (byte)((fSize>>24)&0xFF)});
        fos.write(new byte[]{'W','A','V','E'});
        fos.write(new byte[]{'f','m','t',' '});
        fos.write(new byte[]{16,0,0,0});
        fos.write(new byte[]{1,0});
        fos.write(new byte[]{1,0});
        fos.write(new byte[]{(byte)0xC0, 0x5D, 0, 0});
        fos.write(new byte[]{(byte)0x80, (byte)0xBB, 0, 0});
        fos.write(new byte[]{2,0});
        fos.write(new byte[]{16,0});
        fos.write(new byte[]{'d','a','t','a'});
        fos.write(new byte[]{(byte)(dLen & 0xFF), (byte)((dLen>>8)&0xFF), (byte)((dLen>>16)&0xFF), (byte)((dLen>>24)&0xFF)});
        fos.write(outPcm);
        fos.close();
        logIf("[TTS-MF] WAV resampled 22050->24000: " + inSamples + "->" + outSamples + " samples path=" + newPath);
        return newPath;
    } catch (Exception e) {
        logIf("[TTS-MF] fixWavSampleRate err: " + e.getMessage());
        return wavPath;
    }
}

// ==================== 多格式音频转Silk并发送 ====================
private void convertAndSendAudio(final String talker, final String audioPath, final String title, final String singer, final String senderWxid, final String customSinger) {
    try {
        File audioFile = new File(audioPath);
        if (!audioFile.exists() || audioFile.length() == 0) {
            logIf("音频文件无效");
            return;
        }

        logIf("开始转换音频: " + audioPath + ", 大小: " + audioFile.length());

        new Thread(new Runnable() { public void run() {
            try {
                String cacheDirPath = JAVA_PATH + "/data/" + pluginId;
                File cacheDir = new File(cacheDirPath);
                if (!cacheDir.exists()) cacheDir.mkdirs();

                final String silkPath = cacheDirPath + "/voice_" + System.currentTimeMillis() + ".silk";
                logIf("目标Silk路径: " + silkPath);

                String fileName = audioPath.toLowerCase();
                int result = -1;
                boolean converted = false;

                try {
                    if (fileName.endsWith(".mp3")) {
                        logIf("MP3 -> Silk");
                        result = mp3ToSilk(audioPath, silkPath, 24000);
                    } else if (fileName.endsWith(".ogg")) {
                        logIf("OGG -> Silk");
                        result = oggToSilk(audioPath, silkPath, 24000);
                    } else if (fileName.endsWith(".m4a")) {
                        logIf("M4A -> Silk");
                        result = m4aToSilk(audioPath, silkPath, 24000);
                    } else if (fileName.endsWith(".aac")) {
                        logIf("AAC -> Silk");
                        result = aacToSilk(audioPath, silkPath, 24000);
                    } else if (fileName.endsWith(".wav")) {
                        logIf("WAV -> Silk");
                        result = wavToSilk(audioPath, silkPath, 24000);
                    } else if (fileName.endsWith(".flac")) {
                        logIf("FLAC -> Silk");
                        result = flacToSilk(audioPath, silkPath, 24000);
                    } else {
                        logIf("未知格式，使用autoToSilk");
                        result = autoToSilk(audioPath, silkPath, 24000);
                    }

                    logIf("转换结果: " + result);

                    if (result == 0) {
                        converted = true;
                    } else {
                        logIf("指定格式转换失败，尝试autoToSilk");
                        result = autoToSilk(audioPath, silkPath, 24000);
                        logIf("autoToSilk结果: " + result);
                        if (result == 0) converted = true;
                    }

                } catch (Exception e) {
                    logIf("转换异常: " + e.toString());
                    try {
                        logIf("尝试autoToSilk...");
                        result = autoToSilk(audioPath, silkPath, 24000);
                        logIf("autoToSilk结果: " + result);
                        if (result == 0) converted = true;
                    } catch (Exception e2) {
                        logIf("autoToSilk也异常: " + e2.toString());
                    }
                }

                File silkFile = new File(silkPath);
                if (converted && silkFile.exists() && silkFile.length() > 0) {
                    logIf("Silk生成成功: " + silkPath + ", 大小: " + silkFile.length());

                    int durationMs = 0;
                    try {
                        durationMs = (int) getDuration(silkPath);
                    } catch (Exception e) {
                        logIf("getDuration异常: " + e.toString());
                    }
                    if (durationMs <= 0) durationMs = 3000;

                    int durationSeconds = durationMs / 1000;
                    if (durationSeconds <= 0) durationSeconds = 3;

                    logIf("时长: " + durationSeconds + "秒");

                    final int finalDuration = durationSeconds;
                    final String finalSilkPath = silkPath;

                    new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() {
                        try {
                            boolean sent = false;
                            try {
                                sent = sendVoice(talker, finalSilkPath, finalDuration);
                            } catch (Exception e) {
                                try {
                                    sent = sendVoice(talker, finalSilkPath);
                                } catch (Exception e2) {}
                            }

                            if (sent) {
                                logIf("语音发送成功!");
                            } else {
                                logIf("语音发送失败");
                            }
                        } catch (Exception e) {
                            logIf("发送语音异常: " + e.toString());
                        }
                    } });

                    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
                        try {
                            new File(audioPath).delete();
                            new File(silkPath).delete();
                        } catch (Exception e) {}
                    } }, 180000);

                    return;
                } else {
                    logIf("Silk生成失败");
                }

                logIf("尝试直接发送音频文件");
                try {
                    boolean sent = sendVoice(talker, audioPath);
                    if (sent) {
                        logIf("直接发送成功");
                        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
                            try { new File(audioPath).delete(); } catch (Exception e) {}
                        } }, 120000);
                        return;
                    }
                } catch (Exception e) {
                    logIf("直接发送失败: " + e.toString());
                }

                logIf("回退到卡片模式");
                getQQMusic(talker, title, 0, senderWxid, customSinger);

            } catch (Exception e) {
                logIf("转换发送异常: " + e.toString());
                getQQMusic(talker, title, 0, senderWxid, customSinger);
            }
        } }).start();

    } catch (Exception e) {
        logIf("convertAndSendAudio异常: " + e.toString());
    }
}

// ==================== 酷我音乐卡片点歌 ====================
private void getKuwoMusic(final String group, final String song, final long msgId, final String senderWxid, final String customSinger) {
    new Thread(new Runnable(){
        public void run() {
            try {
                String searchUrl = "http://www.yx520.ltd/API/kwyy/api.php?msg="
                        + URLEncoder.encode(song, "UTF-8") + "&a=10&n=1";

                String searchResult = pluginHttpGet(searchUrl, null);
                if (searchResult == null || searchResult.isEmpty()) {
                    ai_sendReplyMsg(group, msgId, "🚫 酷我音乐也未搜到: " + song);
                    return;
                }
                JSONObject json = new JSONObject(searchResult);
                if (json.has("code") && !"200".equals(json.getString("code"))) {
                    ai_sendReplyMsg(group, msgId, "🚫 酷我搜索失败: " + json.optString("name", "未知错误"));
                    return;
                }

                String songsText = json.getString("name");
                String[] songLines = songsText.split("\n");
                if (songLines.length == 0) {
                    ai_sendReplyMsg(group, msgId, "🚫 酷我音乐未搜到: " + song);
                    return;
                }

                String targetSinger = "";
                boolean foundMatch = false;

                for (String line : songLines) {
                    int splitIndex = line.indexOf("---");
                    if (splitIndex == -1) continue;

                    int numEnd = line.indexOf("．");
                    if (numEnd == -1) numEnd = line.indexOf(". ");
                    if (numEnd == -1) numEnd = -1;

                    String songNamePart = (numEnd != -1)
                        ? line.substring(numEnd + 1, splitIndex).trim()
                        : line.substring(0, splitIndex).trim();
                    String singerName = line.substring(splitIndex + 3).trim();

                    if (songNamePart.equals(song) || songNamePart.contains(song) || song.contains(songNamePart)) {
                        targetSinger = singerName;
                        foundMatch = true;
                        break;
                    }
                }

                if (!foundMatch && songLines.length > 0) {
                    String firstLine = songLines[0];
                    int splitIndex = firstLine.indexOf("---");
                    if (splitIndex != -1) {
                        targetSinger = firstLine.substring(splitIndex + 3).trim();
                    }
                }

                String mp3Url = "http://www.yx520.ltd/API/kwyy/api.php?msg="
                        + URLEncoder.encode(song, "UTF-8") + "&a=1&n=2";

                String mp3Result = pluginHttpGet(mp3Url, null);
                if (mp3Result == null || mp3Result.isEmpty()) {
                    ai_sendReplyMsg(group, msgId, "🚫 酷我获取播放地址失败: " + song);
                    return;
                }
                JSONObject mp3Json = new JSONObject(mp3Result);
                String finalMp3Url = mp3Json.optString("url", "");

                if (finalMp3Url.isEmpty()) {
                    ai_sendReplyMsg(group, msgId, "🚫 酷我播放地址为空: " + song);
                    return;
                }

                String finalSinger = targetSinger;
                if (customSinger != null && !customSinger.isEmpty()) {
                    finalSinger = customSinger;
                } else if ("on".equals(getString(KEY_MUSIC_NICKNAME, "off"))) {
                    String nick = getFriendName(senderWxid, group);
                    if (nick != null && !nick.isEmpty()) {
                        finalSinger = nick;
                        String suffix = getString(KEY_MUSIC_SINGER_SUFFIX, "");
                        if (!suffix.isEmpty()) finalSinger = finalSinger + suffix;
                    }
                } else if ("on".equals(getString(KEY_MUSIC_CUSTOM_SINGER_ENABLED, "off"))) {
                    String defaultSinger = getString(KEY_MUSIC_DEFAULT_SINGER, "");
                    if (!defaultSinger.isEmpty()) finalSinger = defaultSinger;
                }

                ai_sendProcessedMusicMsg(group, song, finalSinger, finalMp3Url, "", "", msgId, senderWxid, customSinger);

            } catch (Exception e) {
                logIf("酷我点歌异常: " + e.toString());
                ai_sendReplyMsg(group, msgId, "❌ 点歌服务暂时不可用，请稍后再试");
            }
        }
    }).start();
}

// ==================== 酷我音乐语音点歌 ====================
private void processKuwoVoiceCommandFallback(final String talker, final String songName, final String senderWxid, final String customSinger) {
    new Thread(new Runnable() {
        public void run() {
            try {
                final String encodedSong = java.net.URLEncoder.encode(songName, "UTF-8");
                String searchUrl = "http://www.yx520.ltd/API/kwyy/api.php?msg=" + encodedSong + "&a=10&n=1";
                String searchResult = pluginHttpGet(searchUrl, null);
                if (searchResult == null || searchResult.isEmpty()) {
                    logIf("酷我语音搜索失败");
                    return;
                }
                JSONObject json = new JSONObject(searchResult);
                if (json.has("code") && !"200".equals(json.getString("code"))) {
                    logIf("酷我语音搜索返回错误");
                    return;
                }
                String songsText = json.getString("name");
                if (songsText == null || songsText.isEmpty()) {
                    logIf("酷我语音搜索无结果");
                    return;
                }
                String[] songLines = songsText.split("\n");
                if (songLines.length == 0) {
                    logIf("酷我语音搜索无歌曲");
                    return;
                }

                String mp3UrlReq = "http://www.yx520.ltd/API/kwyy/api.php?msg=" + encodedSong + "&a=1&n=2";
                String mp3Result = pluginHttpGet(mp3UrlReq, null);
                if (mp3Result == null || mp3Result.isEmpty()) {
                    logIf("酷我语音获取MP3失败");
                    return;
                }
                JSONObject mp3Json = new JSONObject(mp3Result);
                String finalMp3Url = mp3Json.optString("url", "");
                if (finalMp3Url.isEmpty()) {
                    logIf("酷我语音MP3地址为空");
                    return;
                }

                logIf("酷我MP3地址: " + finalMp3Url);

                String cacheDirPath = JAVA_PATH + "/data/" + pluginId;
                File cacheDir = new File(cacheDirPath);
                if (!cacheDir.exists()) cacheDir.mkdirs();

                final String mp3Path = cacheDirPath + "/kuwo_voice_" + System.currentTimeMillis() + ".mp3";
                boolean downloadSuccess = aiDownloadFile(finalMp3Url, mp3Path);

                if (!downloadSuccess) {
                    logIf("酷我MP3下载失败");
                    return;
                }

                File mp3File = new File(mp3Path);
                if (!mp3File.exists() || mp3File.length() == 0) {
                    logIf("酷我MP3文件无效");
                    return;
                }

                logIf("酷我MP3下载完成: " + mp3Path + ", 大小: " + mp3File.length());

                String targetSinger = "";
                for (String line : songLines) {
                    int splitIndex = line.indexOf("---");
                    if (splitIndex != -1) {
                        int numEnd = line.indexOf("．");
                        if (numEnd == -1) numEnd = line.indexOf(". ");
                        if (numEnd == -1) numEnd = -1;
                        String songNamePart = (numEnd != -1)
                            ? line.substring(numEnd + 1, splitIndex).trim()
                            : line.substring(0, splitIndex).trim();
                        if (songNamePart.equals(songName) || songNamePart.contains(songName) || songName.contains(songNamePart)) {
                            targetSinger = line.substring(splitIndex + 3).trim();
                            break;
                        }
                    }
                }
                if (targetSinger.isEmpty() && songLines.length > 0) {
                    int splitIndex = songLines[0].indexOf("---");
                    if (splitIndex != -1) {
                        targetSinger = songLines[0].substring(splitIndex + 3).trim();
                    }
                }

                convertAndSendAudio(talker, mp3Path, songName, targetSinger, senderWxid, customSinger);

            } catch (Exception e) {
                logIf("酷我语音点歌异常: " + e.toString());
            }
        }
    }).start();
}

// ==================== 女生翻唱语音点歌 ====================
private void processGirlFcVoiceCommand(final String talker, final String songName, final String senderWxid, final String customSinger) {
    new Thread(new Runnable() {
        public void run() {
            HttpURLConnection conn = null;
            InputStream input = null;
            FileOutputStream output = null;
            try {
                String mp3Url = getGirlFcMp3Url(songName);
                if (mp3Url == null || mp3Url.isEmpty()) {
                    logIf("女生翻唱URL为空");
                    return;
                }

                logIf("女生翻唱MP3地址: " + mp3Url);

                String cacheDirPath = JAVA_PATH + "/data/" + pluginId;
                File cacheDir = new File(cacheDirPath);
                if (!cacheDir.exists()) cacheDir.mkdirs();

                final String mp3Path = cacheDirPath + "/girlfc_voice_" + System.currentTimeMillis() + ".mp3";
                logIf("下载路径: " + mp3Path);

                URL url = new URL(mp3Url);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
                conn.setInstanceFollowRedirects(true);
                conn.connect();

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    input = conn.getInputStream();
                    output = new FileOutputStream(mp3Path);
                    byte[] buffer = new byte[16384];
                    int len;
                    while ((len = input.read(buffer)) != -1) {
                        output.write(buffer, 0, len);
                    }
                    output.flush();
                    output.close();
                    input.close();
                    conn.disconnect();

                    File mp3File = new File(mp3Path);
                    if (!mp3File.exists() || mp3File.length() == 0) {
                        logIf("女生翻唱MP3文件无效");
                        return;
                    }

                    logIf("女生翻唱MP3下载完成: " + mp3Path + " 大小: " + mp3File.length());

                    convertAndSendAudio(talker, mp3Path, songName, "女生翻唱", senderWxid, customSinger);

                } else {
                    logIf("女生翻唱下载返回码异常: " + responseCode);
                }

            } catch (Exception e) {
                logIf("女生翻唱点歌异常: " + e.toString());
            } finally {
                try { if (input != null) input.close(); } catch (Exception e) {}
                try { if (output != null) output.close(); } catch (Exception e) {}
                if (conn != null) conn.disconnect();
            }
        }
    }).start();
}

private String getGirlFcMp3Url(String songName) {
    HttpURLConnection conn = null;
    try {
        String encodedSong = java.net.URLEncoder.encode(songName, "UTF-8");
        String apiUrl = "http://www.yx520.ltd/API/girlfc/api.php?id=" + encodedSong + "&msg=jump";

        URL url = new URL(apiUrl);
        conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        conn.setInstanceFollowRedirects(false);
        conn.connect();

        int responseCode = conn.getResponseCode();

        if (responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
            responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
            responseCode == HttpURLConnection.HTTP_SEE_OTHER ||
            responseCode == 307 || responseCode == 308) {
            String redirectUrl = conn.getHeaderField("Location");
            if (redirectUrl != null && !redirectUrl.isEmpty()) {
                return redirectUrl;
            }
        }

        if (responseCode == HttpURLConnection.HTTP_OK) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            String result = sb.toString().trim();

            if (result.startsWith("http")) {
                return result;
            }

            try {
                JSONObject json = new JSONObject(result);
                if (json.has("url")) {
                    return json.getString("url").replace("\\/", "/");
                }
            } catch (Exception e) {}
        }

        return null;
    } catch (Exception e) {
        logIf("女生翻唱获取URL异常: " + e.toString());
        return null;
    } finally {
        if (conn != null) conn.disconnect();
    }
}

private void runMusicPlugin(Object msgInfoBean, String songName) {
    String talker = callStr(msgInfoBean, "getTalker");
    if (!TextUtils.isEmpty(talker) && !TextUtils.isEmpty(songName)) {
        boolean isVoiceMode = "on".equals(getString(KEY_MUSIC_VOICE_MODE, "off"));
        if (isVoiceMode) {
            processVoiceMusicByPriority(talker, songName, myWxid, null);
        } else {
            getQQMusic(talker, songName, 0, myWxid, null);
        }
    }
}

// ==================== 识图模块（HChat onImageDownload 回调） ====================
public void onImageDownload(Object msg, String imagePath, String talker, String senderWxid) {
    try {
        if (!getBoolean(KEY_BOT_ENABLE, false)) { logIf("识图跳过(机器人基础开关关闭) talker=" + talker); return; }
        if (!recentImages.isEmpty()) {
            long nowMs = System.currentTimeMillis();
            java.util.Iterator it = recentImages.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry e = (java.util.Map.Entry) it.next();
                Object[] v = (Object[]) e.getValue();
                if (v != null && v.length > 1 && nowMs - ((Long) v[1]).longValue() > 60000L) {
                    it.remove();
                }
            }
        }
        if (!getBoolean(KEY_VISION_ENABLED, false)) return;
        if (talker == null || imagePath == null || imagePath.isEmpty()) return;
        if (!permissionOk(talker, talker != null && talker.endsWith("@chatroom"))) {
            logIf("识图跳过(不在白名单) talker=" + talker);
            return;
        }
        boolean isAtMe = callBool(msg, "isAtMe");
        long mid = getMsgIdLong(msg);
        Object cached = visionAtCache.get(talker + "_" + mid);
        if (cached != null) {
            isAtMe = "1".equals(cached);
        }
        boolean isPrivate = (talker == null || !talker.endsWith("@chatroom"));
        boolean visionPending = false;
        if (senderWxid != null && !senderWxid.isEmpty()) {
            String vKeyTmp = talker + "_" + senderWxid;
            visionPending = pendingVisionText.containsKey(vKeyTmp);
        }
        if (talker.endsWith("@chatroom")) {
            boolean shouldRecognize = false;
            if (isAtMe) {
                shouldRecognize = true;
            } else if (visionPending) {
                shouldRecognize = true;
            } else {
                int probability = getInt(KEY_PROBABILITY, 0);
                if (probability > 0 && Math.random() * 100 < probability) {
                    shouldRecognize = true;
                }
            }
            if (!shouldRecognize) {
                if (senderWxid != null && !senderWxid.isEmpty()) {
                    String vKeyTmp = talker + "_" + senderWxid;
                    recentImages.put(vKeyTmp, new Object[]{imagePath, Long.valueOf(System.currentTimeMillis()), msg});
                    addTalkerImage(talker, imagePath, senderWxid, msg);
                    if (recentImages.size() > 200) recentImages.clear();
                }
                logIf("群聊图片跳过(未@且无识图请求) talker=" + talker + " mid=" + mid + " sender=" + senderWxid);
                return;
            }
            logIf("群聊图片识别 isAtMe=" + isAtMe + " visionPending=" + visionPending + " sender=" + senderWxid);
            isAtMe = true;
        }
        final String fTalker = talker;
        final String fPath = imagePath;
        final String fSender = senderWxid;
        final Object fMsg = msg;
        final String vKey = fTalker + "_" + (senderWxid == null ? "" : senderWxid);
        if (!talker.endsWith("@chatroom") || isAtMe) {
            if (senderWxid != null && !senderWxid.isEmpty()) {
                recentImages.put(vKey, new Object[]{imagePath, Long.valueOf(System.currentTimeMillis()), msg});
                addTalkerImage(talker, imagePath, senderWxid, msg);
                if (recentImages.size() > 200) recentImages.clear();
            }
        }
        if (pendingVisionText.containsKey(vKey)) {
            visionGotImage.put(vKey, "1");
        }
        new Thread(new Runnable() {
            public void run() { sendVisionReply(fMsg, fTalker, fPath, fSender); }
        }).start();
    } catch (Exception e) {
        logIf("图片识图回调异常: " + e.toString());
    }
}

// 按会话缓存最近图片，供"隔消息后要求识图"时回溯（上限 context_length 条，过期 context_expire 分钟）
private void addTalkerImage(String talker, String imagePath, String senderWxid, Object msg) {
    try {
        if (talker == null || imagePath == null) return;
        CopyOnWriteArrayList list = (CopyOnWriteArrayList) talkerImages.get(talker);
        if (list == null) {
            list = new CopyOnWriteArrayList();
            talkerImages.put(talker, list);
        }
        HashMap rec = new HashMap();
        rec.put("path", imagePath);
        rec.put("sender", senderWxid == null ? "" : senderWxid);
        rec.put("msg", msg);
        rec.put("time", Long.valueOf(System.currentTimeMillis()));
        list.add(rec);
        int maxLen = getInt(KEY_CONTEXT_LEN, 20);
        if (maxLen < 3) maxLen = 3;
        while (list.size() > maxLen) list.remove(0);
    } catch (Exception e) {
        logIf("缓存会话图片异常: " + e.toString());
    }
}

// 回溯会话上下文内的最近图片；window 分钟内、不超过 context_length 条内找最近一张
private Object[] findRecentTalkerImage(String talker, String senderWxid) {
    try {
        if (talker == null || !talkerImages.containsKey(talker)) return null;
        CopyOnWriteArrayList list = (CopyOnWriteArrayList) talkerImages.get(talker);
        if (list == null || list.isEmpty()) return null;
        long now = System.currentTimeMillis();
        int expireMinutes = getInt(KEY_CONTEXT_EXPIRE, 30);
        long expireMs = expireMinutes * 60 * 1000L;
        int maxLen = getInt(KEY_CONTEXT_LEN, 20);
        if (maxLen < 3) maxLen = 3;
        int from = list.size() - maxLen;
        if (from < 0) from = 0;
        for (int i = list.size() - 1; i >= from; i--) {
            HashMap rec = (HashMap) list.get(i);
            Object t = rec.get("time");
            if (t == null) continue;
            if (now - ((Long) t).longValue() > expireMs) continue;
            Object[] hit = new Object[3];
            hit[0] = (String) rec.get("path");
            hit[1] = rec.get("msg");
            hit[2] = (String) rec.get("sender");
            return hit;
        }
    } catch (Exception e) {
        logIf("回溯会话图片异常: " + e.toString());
    }
    return null;
}

// 移除会话上下文中已识别的图片，避免重复回溯
private void removeTalkerImage(String talker, String imagePath) {
    try {
        if (talker == null || imagePath == null) return;
        CopyOnWriteArrayList list = (CopyOnWriteArrayList) talkerImages.get(talker);
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) {
            HashMap rec = (HashMap) list.get(i);
            Object p = rec.get("path");
            if (p != null && imagePath.equals(p)) {
                list.remove(i);
                break;
            }
        }
    } catch (Exception e) {
        logIf("移除会话图片异常: " + e.toString());
    }
}

private long getMsgIdLong(Object msg) {
    try {
        Object o = msg.getClass().getMethod("getMsgId").invoke(msg);
        if (o instanceof Number) return ((Number) o).longValue();
    } catch (Exception e) {
    }
    return 0L;
}

private void waitForVisionConsumed(String vKey) {
    long waitMs = getInt(KEY_VISION_WAIT_MS, 12000);
    long deadline = System.currentTimeMillis() + waitMs;
    while (System.currentTimeMillis() < deadline) {
        if (visionConsumed.containsKey(vKey)) return;
        try { Thread.sleep(200); } catch (Exception e) {}
    }
    if (visionGotImage.containsKey(vKey)) {
        long extraDeadline = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < extraDeadline) {
            if (visionConsumed.containsKey(vKey)) return;
            try { Thread.sleep(200); } catch (Exception e) {}
        }
    }
    visionGotImage.remove(vKey);
}

private boolean containsVisionKeyword(String text) {
    if (TextUtils.isEmpty(text)) return false;
    String kw = getString(KEY_VISION_KEYWORD, DEFAULT_VISION_KEYWORD);
    if (TextUtils.isEmpty(kw)) return false;
    String[] arr = kw.split(",");
    for (int i = 0; i < arr.length; i++) {
        String k = arr[i].trim();
        if (!TextUtils.isEmpty(k) && text.contains(k)) return true;
    }
    return false;
}

private void sendVisionReply(Object msg, String talker, String imagePath, String senderWxid) {
    try {
        if (TextUtils.isEmpty(talker) || TextUtils.isEmpty(imagePath)) return;
        String base64Data = imageToBase64(imagePath);
        if (TextUtils.isEmpty(base64Data)) {
            logIf("识图: 图片转base64失败 path=" + imagePath);
            return;
        }
        String visionKey = getString(KEY_VISION_KEY, "");
        if (TextUtils.isEmpty(visionKey)) {
            sendText(talker, "识图功能未配置API Key，请在设置中填写");
            return;
        }
        String prompt = getString(KEY_VISION_PROMPT, "请描述这张图片的内容。");
        if (TextUtils.isEmpty(prompt)) prompt = "请描述这张图片的内容。";
        String visionUrl = getString(KEY_VISION_URL, DEFAULT_VISION_URL);
        if (TextUtils.isEmpty(visionUrl)) visionUrl = DEFAULT_VISION_URL;
        String visionModel = getString(KEY_VISION_MODEL, DEFAULT_VISION_MODEL);
        if (TextUtils.isEmpty(visionModel)) visionModel = DEFAULT_VISION_MODEL;

        String mime = "image/jpeg";
        String lower = imagePath.toLowerCase();
        if (lower.endsWith(".png")) mime = "image/png";
        else if (lower.endsWith(".gif")) mime = "image/gif";
        else if (lower.endsWith(".webp")) mime = "image/webp";
        else if (lower.endsWith(".bmp")) mime = "image/bmp";

        JSONObject textPart = new JSONObject();
        textPart.put("type", "text");
        textPart.put("text", prompt);
        JSONObject imageUrlPart = new JSONObject();
        imageUrlPart.put("type", "image_url");
        JSONObject imageUrlObj = new JSONObject();
        imageUrlObj.put("url", "data:" + mime + ";base64," + base64Data);
        imageUrlPart.put("image_url", imageUrlObj);

        JSONArray contentArr = new JSONArray();
        contentArr.put(textPart);
        contentArr.put(imageUrlPart);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", contentArr);

        JSONArray messages = new JSONArray();
        messages.put(userMsg);

        JSONObject jsonBody = new JSONObject();
        jsonBody.put("model", visionModel);
        jsonBody.put("messages", messages);
        jsonBody.put("max_tokens", 800);
        jsonBody.put("temperature", 0.7);

        RequestBody body = RequestBody.create(MediaType.parse("application/json; charset=utf-8"), jsonBody.toString());
        Request request = new Request.Builder()
                .url(visionUrl)
                .post(body)
                .addHeader("Authorization", "Bearer " + visionKey)
                .addHeader("Content-Type", "application/json")
                .build();

        Response response = aiClient.newCall(request).execute();
        try {
            if (response.isSuccessful() && response.body() != null) {
                String resStr = response.body().string();
                JSONObject resJson = new JSONObject(resStr);
                JSONArray choices = resJson.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    JSONObject first = choices.optJSONObject(0);
                    if (first != null) {
                        JSONObject msgObj = first.optJSONObject("message");
                        if (msgObj != null) {
                            String result = msgObj.optString("content", "");
                            if (!TextUtils.isEmpty(result)) {
                                String finalResult = result.trim();
                                String vKey = talker + "_" + (senderWxid == null ? "" : senderWxid);
                                String userText = (String) pendingVisionText.get(vKey);
                                if (userText != null && !userText.isEmpty()) {
                                    visionConsumed.put(vKey, "1");
                                    pendingVisionText.remove(vKey);
                                    visionGotImage.remove(vKey);
                                    String mergedContent = userText + "\n[附带的图片内容识别结果] " + finalResult;
                                    long fMsgId = getMsgIdLong(msg);
                                    processAIChat(talker, senderWxid, "", mergedContent, msg, fMsgId);
                                } else {
                                    visionGotImage.remove(vKey);
                                    String nick = getFriendName(senderWxid, talker);
                                    if (TextUtils.isEmpty(nick)) nick = "";
                                    String mergedContent = "[用户发来一张图片，图片识别结果如下：] " + finalResult + "\n请结合当前聊天上下文，像朋友一样自然回应这张图片。";
                                    long fMsgId = getMsgIdLong(msg);
                                    processAIChat(talker, senderWxid, nick, mergedContent, msg, fMsgId);
                                }
                            }
                        }
                    }
                }
            } else {
                String errBody = "";
                try {
                    if (response.body() != null) errBody = response.body().string();
                } catch (Exception e) {}
                logIf("识图API调用失败: code=" + response.code() + " body=" + (errBody.length() > 200 ? errBody.substring(0, 200) : errBody));
            }
        } finally {
            try { response.close(); } catch (Exception e) {}
        }
    } catch (Exception e) {
        logIf("识图异常: " + e.toString());
    }
}

private String imageToBase64(String imagePath) {
    try {
        if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
            Request request = new Request.Builder().url(imagePath).get().build();
            Response response = aiClient.newCall(request).execute();
            try {
                if (response.isSuccessful() && response.body() != null) {
                    byte[] data = response.body().bytes();
                    if (data.length > 8388608) {
                        logIf("识图: 网络图片超过8MB限制");
                        return "";
                    }
                    return android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP);
                }
                return "";
            } finally {
                try { response.close(); } catch (Exception e) {}
            }
        }
        File file = new File(imagePath);
        if (!file.exists() || !file.isFile()) return "";
        long fLen = file.length();
        if (fLen <= 0 || fLen > 8388608) {
            logIf("识图: 图片超过8MB限制或为空 path=" + imagePath);
            return "";
        }
        byte[] data = new byte[(int) fLen];
        java.io.FileInputStream fis = new java.io.FileInputStream(file);
        try {
            int off = 0;
            while (off < data.length) {
                int n = fis.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
        } finally {
            fis.close();
        }
        return android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP);
    } catch (Exception e) {
        logIf("图片转base64异常: " + e.toString());
        return "";
    }
}

// ==================== 智能表情模块 ====================
private String analyzeEmotion(String content, String key, String model, String targetUrl) {
    try {
        String categories = String.join(", ", EMOJI_CATEGORIES);
        String prompt = "请判断以下消息表达的情绪，并仅回复一个词语的情绪分类：\n" + content +
                        "\n可选的分类有：" + categories + "。\n请直接回复分类名称（英文），不要包含其他内容。若无明显情绪或不在分类中，请回复None。";

        JSONObject jsonBody = new JSONObject();
        jsonBody.put("model", model);
        jsonBody.put("max_tokens", 20);
        jsonBody.put("temperature", 0.1);
        jsonBody.put("stream", false);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "user");
        sysMsg.put("content", prompt);
        messages.put(sysMsg);
        jsonBody.put("messages", messages);

        String url = (targetUrl == null || targetUrl.isEmpty()) ? "https://api.deepseek.com/chat/completions" : targetUrl;

        RequestBody body = RequestBody.create(MediaType.parse("application/json; charset=utf-8"), jsonBody.toString());
        Request request = new Request.Builder().url(url).post(body).addHeader("Authorization", "Bearer " + key).build();

        Response response = aiClient.newCall(request).execute();
        try {
            if (response.isSuccessful() && response.body() != null) {
                String resStr = response.body().string();
                JSONObject resJson = new JSONObject(resStr);
                JSONArray choices = resJson.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    JSONObject first = choices.optJSONObject(0);
                    if (first != null) {
                        JSONObject msgObj = first.optJSONObject("message");
                        if (msgObj != null) {
                            String result = msgObj.optString("content", "").trim();
                            if (result.contains("开心") || result.contains("高兴") || result.contains("快乐") || result.contains("喜悦") || result.contains("兴奋") || result.contains("哈哈")) {
                                result = "happy";
                            } else if (result.contains("生气") || result.contains("愤怒") || result.contains("火大") || result.contains("气") || result.contains("恼怒")) {
                                result = "angry";
                            } else if (result.contains("难过") || result.contains("伤心") || result.contains("悲伤") || result.contains("委屈") || result.contains("哭")) {
                                result = "sad";
                            } else if (result.contains("困惑") || result.contains("疑惑") || result.contains("懵逼") || result.contains("搞不懂")) {
                                result = "confused";
                            } else if (result.contains("惊讶") || result.contains("震惊") || result.contains("吃惊") || result.contains("吓")) {
                                result = "surprised";
                            } else if (result.contains("爱") || result.contains("喜欢") || result.contains("心动") || result.contains("甜蜜")) {
                                result = "loved";
                            } else if (result.contains("尴尬") || result.contains("害羞") || result.contains("不好意思") || result.contains("逃避")) {
                                result = "evasive";
                            } else if (result.contains("提醒") || result.contains("无语") || result.contains("无奈") || result.contains("白眼")) {
                                result = "reminded";
                            } else if (result.contains("累") || result.contains("疲惫") || result.contains("困") || result.contains("乏力")) {
                                result = "tired";
                            } else {
                                result = result.replaceAll("[^a-zA-Z]", "");
                            }
                            return result;
                        }
                    }
                }
            } else {
                String errBody = "";
                try {
                    if (response.body() != null) errBody = response.body().string();
                } catch (Exception e) {}
                logIf("情绪分析API失败: code=" + response.code() + " body=" + (errBody.length() > 200 ? errBody.substring(0, 200) : errBody));
            }
        } finally {
            try { response.close(); } catch (Exception e) {}
        }
    } catch (Exception e) {
        logIf("情绪分析异常: " + e.toString());
    }
    return "None";
}

private String getRandomEmojiPath(String category) {
    if (category == null || "None".equalsIgnoreCase(category)) return null;

    String targetCategory = null;
    for (String cat : EMOJI_CATEGORIES) {
        if (cat.equalsIgnoreCase(category)) {
            targetCategory = cat;
            break;
        }
    }

    if (targetCategory == null) return null;

    File folder = new File(JAVA_PATH + "/emojis/" + targetCategory);
    if (!folder.exists() || !folder.isDirectory()) {
        logIf("表情文件夹不存在: " + folder.getAbsolutePath());
        return null;
    }

    File[] files = folder.listFiles();
    if (files == null || files.length == 0) return null;

    List validFiles = new ArrayList();
    for (File file : files) {
        if (file.isFile()) validFiles.add(file);
    }

    if (validFiles.isEmpty()) return null;

    Random localRandom = new Random();
    return ((File)validFiles.get(localRandom.nextInt(validFiles.size()))).getAbsolutePath();
}

private void runEmojiPlugin(Object msgInfoBean, String textContent) {
    String talker = callStr(msgInfoBean, "getTalker");
    if (TextUtils.isEmpty(talker)) return;

    String currentApiUrl = getString(KEY_API_URL, DEFAULT_URL);
    if (TextUtils.isEmpty(currentApiUrl)) currentApiUrl = DEFAULT_URL;

    String apiKey = getString(KEY_API_KEY, "");
    if (TextUtils.isEmpty(apiKey)) {
        logIf("API Key未配置，跳过表情包");
        return;
    }

    String modelId = getString(KEY_MODEL_NAME, DEFAULT_MODEL);
    if (TextUtils.isEmpty(modelId)) modelId = DEFAULT_MODEL;

    String category = analyzeEmotion(textContent, apiKey, normalizeModelName(modelId), currentApiUrl);

    boolean wxEmojiEnabled = getBoolean(KEY_EMOJI_WX, false);
    if (wxEmojiEnabled && Math.random() < 0.5) {
        String emojiChar = getRandomEmojiChar(category);
        if (emojiChar != null) {
            try { Thread.sleep(300); } catch (Exception e) {}
            try {
                sendText(talker, emojiChar);
                return;
            } catch (Exception e) {
                logIf("发送微信表情异常: " + e.toString());
            }
        }
    }

    String imagePath = getRandomEmojiPath(category);

    if (imagePath != null) {
        try { Thread.sleep(500); } catch (Exception e) {}
        try {
            this.sendEmoji(talker, imagePath);
        } catch (Exception e) {
            logIf("发送表情异常: " + e.toString());
        }
    }
}

private String getRandomEmojiChar(String category) {
    if (category == null) return null;
    for (int i = 0; i < EMOJI_CHARS.length; i++) {
        if (EMOJI_CHARS[i][0].equalsIgnoreCase(category)) {
            String[] arr = EMOJI_CHARS[i];
            if (arr.length < 2) return null;
            int idx = 1 + new Random().nextInt(arr.length - 1);
            return arr[idx];
        }
    }
    return null;
}

// ==================== UI 界面 ====================
private void showAISettingDialog(final Runnable onBack) {
    if (!verifyAuthor()) {
        toast("作者验证失败，功能已禁用");
        return;
    }
    final Activity activity = getTopActivity();
    if (activity == null) return;
    new Handler(Looper.getMainLooper()).post(new Runnable() {
        public void run() { try { buildAndShowMainDialog(activity, onBack); } catch (Exception e) {
            logIf("显示设置界面异常: " + e.toString());
        } }
    });
}

private void buildAndShowMainDialog(final Activity activity, final Runnable onBack) {
    final Dialog dlg = new Dialog(activity);
    styleDialog(dlg);
    final LinearLayout root = new LinearLayout(activity);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), dp(12), dp(16), dp(12));
    root.setBackgroundDrawable(roundedBg(32, -1));
    root.addView(dialogTitle("AI助手"));
    root.addView(SP(activity, 4));

    ScrollView scrollView = new ScrollView(activity);
    LinearLayout contentLayout = new LinearLayout(activity);
    contentLayout.setOrientation(LinearLayout.VERTICAL);
    contentLayout.setPadding(0, 0, 0, 0);
    scrollView.addView(contentLayout);

    addMenuButton(activity, contentLayout, "基础设置", "Api Url、Api Key、Ai人设、名字…", new View.OnClickListener() {
        public void onClick(View v) { showBasicSettingDialog(activity); }
    });

    addMenuButton(activity, contentLayout, "行为控制", "消息合并、概率、延迟、记忆条数…", new View.OnClickListener() {
        public void onClick(View v) { showBehaviorSettingDialog(activity); }
    });

    addMenuButton(activity, contentLayout, "插件管理", "点歌、表情发送…", new View.OnClickListener() {
        public void onClick(View v) { showPluginSettingDialog(activity); }
    });

    addMenuButton(activity, contentLayout, "TTS 配置", "引擎选择、悟声/魔方密钥与音色", new View.OnClickListener() {
        public void onClick(View v) { showTTSSettingDialog(activity); }
    });

    addMenuButton(activity, contentLayout, "识图设置", "图片识别开关、视觉API配置", new View.OnClickListener() {
        public void onClick(View v) { showVisionSettingDialog(activity); }
    });

    LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0);
    scrollParams.weight = 1;
    root.addView(scrollView, scrollParams);

    LinearLayout footer = new LinearLayout(activity);
    footer.setGravity(Gravity.CENTER);
    footer.setPadding(0, dp(8), 0, dp(2));
    Button btnClose = new Button(activity);
    btnClose.setText("关闭");
    btnClose.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { dlg.dismiss(); }
    });
    footer.addView(btnClose);
    root.addView(footer);

    dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
        public void onDismiss(DialogInterface d) {
            if (onBack != null) { try { onBack.run(); } catch (Throwable e) { } }
        }
    });

    dlg.setContentView(root);
    int[] ss = screenSize(activity);
    int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
    if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);
    dlg.show();
}

private void showBasicSettingDialog(Activity activity) {
    LinearLayout content = createDialogContent(activity);

    addLabel(activity, content, "API 接口地址 (URL)");
    final EditText urlEdit = createInput(activity, getString(KEY_API_URL, DEFAULT_URL));
    urlEdit.setHint("例如: " + DEFAULT_URL);
    content.addView(urlEdit);

    addLabel(activity, content, "API Key (密钥)");
    final EditText keyEdit = createInput(activity, getString(KEY_API_KEY, ""));
    keyEdit.setHint("sk-xxxxxx");
    content.addView(keyEdit);

    addLabel(activity, content, "模型名称 (Model Name)");
    final EditText modelEdit = createInput(activity, getString(KEY_MODEL_NAME, DEFAULT_MODEL));
    modelEdit.setHint("例如: " + DEFAULT_MODEL);
    content.addView(modelEdit);

    TextView divide = new TextView(activity);
    divide.setText("--- 个性化设定 ---");
    divide.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divide.setGravity(Gravity.CENTER);
    divide.setPadding(0, 20, 0, 20);
    content.addView(divide);

    addLabel(activity, content, "机器人称呼 (叫这个名字会自动回复)");
    final EditText nameEdit = createInput(activity, getString(KEY_BOT_NAME, ""));
    nameEdit.setHint("例如：小智 (留空则必须@才回复)");
    content.addView(nameEdit);

    addLabel(activity, content, "具体人设补充");
    final EditText personaEdit = createInput(activity, getString(KEY_CUSTOM_PERSONA, ""));
    personaEdit.setMinLines(5);
    personaEdit.setGravity(Gravity.TOP | Gravity.START);
    personaEdit.setHint("例如：我是一个二次元死宅，平时喜欢吐槽...");
    content.addView(personaEdit);

    showSubDialog(activity, "基础设置", content, new Runnable() {
        public void run() {
            String url = urlEdit.getText().toString().trim();
            if (TextUtils.isEmpty(url)) url = DEFAULT_URL;

            String model = modelEdit.getText().toString().trim();
            if (TextUtils.isEmpty(model)) model = DEFAULT_MODEL;

            putString(KEY_API_URL, url);
            putString(KEY_API_KEY, keyEdit.getText().toString().trim());
            putString(KEY_MODEL_NAME, model);
            putString(KEY_BOT_NAME, nameEdit.getText().toString().trim());
            putString(KEY_CUSTOM_PERSONA, personaEdit.getText().toString().trim());

            toast("基础设置已保存");
        }
    });
}

private void showBehaviorSettingDialog(Activity activity) {
    LinearLayout content = createDialogContent(activity);

    final Switch quoteSwitch = createSwitchItem(activity, content, "开启引用回复", "回复时引用对方的消息", getBoolean(KEY_ENABLE_QUOTE, false));

    final Switch ttsSwitch = createSwitchItem(activity, content, "TTS 语音回复", "AI 回复时同时发送语音消息", getBoolean(KEY_TTS_ENABLED, false));

    addLabel(activity, content, "引用触发概率 (0-100%)");
    final EditText quoteProbEdit = createInput(activity, String.valueOf(getInt(KEY_QUOTE_PROB, 50)));
    quoteProbEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(quoteProbEdit);

    addLabel(activity, content, "随机插话概率 (0-100%)");
    final EditText probEdit = createInput(activity, String.valueOf(getInt(KEY_PROBABILITY, 0)));
    probEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(probEdit);

    addLabel(activity, content, "多句连发概率 (0-200, 模拟气泡)");
    final EditText multiProbEdit = createInput(activity, String.valueOf(getInt(KEY_MULTI_PROB, 0)));
    multiProbEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(multiProbEdit);

    addLabel(activity, content, "打字模拟延迟 (毫秒/字)");
    final EditText delayEdit = createInput(activity, String.valueOf(getInt(KEY_TYPING_DELAY, 300)));
    delayEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(delayEdit);

    addLabel(activity, content, "上下文记忆条数 (默认20)");
    final EditText contextLenEdit = createInput(activity, String.valueOf(getInt(KEY_CONTEXT_LEN, 20)));
    contextLenEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(contextLenEdit);

    addLabel(activity, content, "上下文过期时间 (分钟，默认30)");
    final EditText contextExpireEdit = createInput(activity, String.valueOf(getInt(KEY_CONTEXT_EXPIRE, 30)));
    contextExpireEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(contextExpireEdit);

    TextView divide = new TextView(activity);
    divide.setText("--- 记忆管理 ---");
    divide.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divide.setGravity(Gravity.CENTER);
    divide.setPadding(0, 40, 0, 30);
    content.addView(divide);

    Button btnClear = new Button(activity);
    btnClear.setText("清空所有对话记忆");
    btnClear.setTextSize(15);
    try { btnClear.getPaint().setFakeBoldText(true); } catch(Exception e){}

    LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(-1, 130);
    clearParams.setMargins(40, 10, 40, 30);
    btnClear.setLayoutParams(clearParams);

    btnClear.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { showClearMemoryConfirmDialog(activity); }
    });
    content.addView(btnClear);

    showSubDialog(activity, "行为控制", content, new Runnable() {
        public void run() {
            try {
                putBoolean(KEY_ENABLE_QUOTE, quoteSwitch.isChecked());
                putBoolean(KEY_TTS_ENABLED, ttsSwitch.isChecked());
                putInt(KEY_QUOTE_PROB, Integer.parseInt(quoteProbEdit.getText().toString().trim()));
                putInt(KEY_PROBABILITY, Integer.parseInt(probEdit.getText().toString().trim()));
                putInt(KEY_MULTI_PROB, Integer.parseInt(multiProbEdit.getText().toString().trim()));
                putInt(KEY_TYPING_DELAY, Integer.parseInt(delayEdit.getText().toString().trim()));

                int ctxLen = Integer.parseInt(contextLenEdit.getText().toString().trim());
                putInt(KEY_CONTEXT_LEN, ctxLen < 1 ? 1 : ctxLen);

                int ctxExpire = Integer.parseInt(contextExpireEdit.getText().toString().trim());
                putInt(KEY_CONTEXT_EXPIRE, ctxExpire < 1 ? 1 : ctxExpire);

                toast("行为参数已保存");
            } catch (Exception e) {
                toast("请输入有效的数字");
            }
        }
    });
}

private void showClearMemoryConfirmDialog(final Activity activity) {
    AlertDialog.Builder builder = new AlertDialog.Builder(activity);
    builder.setTitle("提示");
    builder.setMessage("您确定要清空 AI 的所有短期记忆吗？\n\n这将导致 AI 忘记之前的聊天上下文，且无法恢复。");
    builder.setPositiveButton("确认清空", new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface dialog, int which) {
            messageHistory.clear();
            assistantHistory.clear();
            toast("已清空所有上下文记忆");
        }
    });
    builder.setNegativeButton("取消", null);
    final AlertDialog dialog = builder.create();
    dialog.setOnShowListener(new DialogInterface.OnShowListener() {
        public void onShow(DialogInterface d) {
            ai_setupUnifiedDialog(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#7C3AED"));
        }
    });
    dialog.show();
}

// ==================== TTS 配置面板 ====================
private EditText _ttsMfKeyEdit;
private EditText _ttsWsKeyEdit;
private EditText _ttsFaKeyEdit;
private RadioButton _ttsRbSystem;
private RadioButton _ttsRbMofang;
private RadioButton _ttsRbWusheng;
private RadioButton _ttsRbFa;
private RadioButton _ttsRbMs;

void onTtsEngineChanged() {
    if (_ttsRbMofang != null && _ttsRbMofang.isChecked()) ttsEngine = "mofang";
    else if (_ttsRbWusheng != null && _ttsRbWusheng.isChecked()) ttsEngine = "wusheng";
    else if (_ttsRbFa != null && _ttsRbFa.isChecked()) ttsEngine = "fa";
    else if (_ttsRbMs != null && _ttsRbMs.isChecked()) ttsEngine = "ms";
    else ttsEngine = "system";
}

private void showTTSSettingDialog(final Activity activity) {
    LinearLayout content = createDialogContent(activity);

    addLabel(activity, content, "TTS 引擎选择");

    _ttsRbSystem = new RadioButton(activity);
    _ttsRbSystem.setText("系统 TTS");
    _ttsRbSystem.setTextColor(Color.parseColor(UI_COLOR_TEXT));
    _ttsRbSystem.setPadding(10, 10, 0, 10);
    _ttsRbSystem.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            _ttsRbSystem.setChecked(true); _ttsRbMofang.setChecked(false); _ttsRbWusheng.setChecked(false); _ttsRbFa.setChecked(false); _ttsRbMs.setChecked(false);
        }
    });
    content.addView(_ttsRbSystem);

    _ttsRbMofang = new RadioButton(activity);
    _ttsRbMofang.setText("配音魔方");
    _ttsRbMofang.setTextColor(Color.parseColor(UI_COLOR_TEXT));
    _ttsRbMofang.setPadding(10, 10, 0, 10);
    _ttsRbMofang.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            _ttsRbMofang.setChecked(true); _ttsRbSystem.setChecked(false); _ttsRbWusheng.setChecked(false); _ttsRbFa.setChecked(false); _ttsRbMs.setChecked(false);
        }
    });
    content.addView(_ttsRbMofang);

    _ttsRbWusheng = new RadioButton(activity);
    _ttsRbWusheng.setText("悟声");
    _ttsRbWusheng.setTextColor(Color.parseColor(UI_COLOR_TEXT));
    _ttsRbWusheng.setPadding(10, 10, 0, 10);
    _ttsRbWusheng.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            _ttsRbWusheng.setChecked(true); _ttsRbSystem.setChecked(false); _ttsRbMofang.setChecked(false); _ttsRbFa.setChecked(false); _ttsRbMs.setChecked(false);
        }
    });
    content.addView(_ttsRbWusheng);

    _ttsRbFa = new RadioButton(activity);
    _ttsRbFa.setText("轩心云");
    _ttsRbFa.setTextColor(Color.parseColor(UI_COLOR_TEXT));
    _ttsRbFa.setPadding(10, 10, 0, 10);
    _ttsRbFa.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            _ttsRbFa.setChecked(true); _ttsRbSystem.setChecked(false); _ttsRbMofang.setChecked(false); _ttsRbWusheng.setChecked(false); _ttsRbMs.setChecked(false);
        }
    });
    content.addView(_ttsRbFa);

    _ttsRbMs = new RadioButton(activity);
    _ttsRbMs.setText("微软 Edge TTS");
    _ttsRbMs.setTextColor(Color.parseColor(UI_COLOR_TEXT));
    _ttsRbMs.setPadding(10, 10, 0, 10);
    _ttsRbMs.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            _ttsRbMs.setChecked(true); _ttsRbSystem.setChecked(false); _ttsRbMofang.setChecked(false); _ttsRbWusheng.setChecked(false); _ttsRbFa.setChecked(false);
        }
    });
    content.addView(_ttsRbMs);

    if ("mofang".equals(ttsEngine)) _ttsRbMofang.setChecked(true);
    else if ("wusheng".equals(ttsEngine)) _ttsRbWusheng.setChecked(true);
    else if ("fa".equals(ttsEngine)) _ttsRbFa.setChecked(true);
    else if ("ms".equals(ttsEngine)) _ttsRbMs.setChecked(true);
    else _ttsRbSystem.setChecked(true);

    TextView divide = new TextView(activity);
    divide.setText("--- 配音魔方 ---");
    divide.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divide.setGravity(Gravity.CENTER);
    divide.setPadding(0, 30, 0, 15);
    content.addView(divide);

    addLabel(activity, content, "魔方 Key（Bearer Token）");
    _ttsMfKeyEdit = createInput(activity, mfBearer);
    content.addView(_ttsMfKeyEdit);

    addLabel(activity, content, "当前音色: " + mfVoiceName);
    TextView tvMfVoice = new TextView(activity);
    tvMfVoice.setText("加载魔方音色列表");
    tvMfVoice.setTextSize(14);
    tvMfVoice.setGravity(Gravity.CENTER);
    tvMfVoice.setPadding(30, 20, 30, 20);
    tvMfVoice.setClickable(true);
    tvMfVoice.setFocusable(true);
    tvMfVoice.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { ttsLoadMfVoices(); }
    });
    content.addView(tvMfVoice);

    TextView divide2 = new TextView(activity);
    divide2.setText("--- 悟声 ---");
    divide2.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divide2.setGravity(Gravity.CENTER);
    divide2.setPadding(0, 30, 0, 15);
    content.addView(divide2);

    addLabel(activity, content, "悟声 Key（Bearer Token）");
    _ttsWsKeyEdit = createInput(activity, wsBearer);
    content.addView(_ttsWsKeyEdit);

    addLabel(activity, content, "当前音色: " + wsVoiceName);
    TextView tvWsVoice = new TextView(activity);
    tvWsVoice.setText("加载悟声音色列表");
    tvWsVoice.setTextSize(14);
    tvWsVoice.setGravity(Gravity.CENTER);
    tvWsVoice.setPadding(30, 20, 30, 20);
    tvWsVoice.setClickable(true);
    tvWsVoice.setFocusable(true);
    tvWsVoice.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { ttsLoadWsVoices(); }
    });
    content.addView(tvWsVoice);

    TextView divide3 = new TextView(activity);
    divide3.setText("--- 轩心云 ---");
    divide3.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divide3.setGravity(Gravity.CENTER);
    divide3.setPadding(0, 30, 0, 15);
    content.addView(divide3);

    addLabel(activity, content, "轩心云 API Key");
    _ttsFaKeyEdit = createInput(activity, faApiKey);
    content.addView(_ttsFaKeyEdit);

    addLabel(activity, content, "当前音色: " + faVoiceName);
    TextView tvFaVoice = new TextView(activity);
    tvFaVoice.setText("加载轩心云音色列表");
    tvFaVoice.setTextSize(14);
    tvFaVoice.setGravity(Gravity.CENTER);
    tvFaVoice.setPadding(30, 20, 30, 20);
    tvFaVoice.setClickable(true);
    tvFaVoice.setFocusable(true);
    tvFaVoice.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { ttsLoadFaVoices(); }
    });
    content.addView(tvFaVoice);

    TextView divide4 = new TextView(activity);
    divide4.setText("--- 微软 Edge TTS ---");
    divide4.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divide4.setGravity(Gravity.CENTER);
    divide4.setPadding(0, 30, 0, 15);
    content.addView(divide4);

    addLabel(activity, content, "当前音色: " + msVoiceName);
    TextView tvMsVoice = new TextView(activity);
    tvMsVoice.setText("加载微软音色列表");
    tvMsVoice.setTextSize(14);
    tvMsVoice.setGravity(Gravity.CENTER);
    tvMsVoice.setPadding(30, 20, 30, 20);
    tvMsVoice.setClickable(true);
    tvMsVoice.setFocusable(true);
    tvMsVoice.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { ttsLoadMsVoices(); }
    });
    content.addView(tvMsVoice);

    showSubDialog(activity, "TTS 配置", content, new Runnable() {
        public void run() {
            onTtsEngineChanged();
            wsBearer = _ttsWsKeyEdit.getText().toString().trim();
            mfBearer = _ttsMfKeyEdit.getText().toString().trim();
            faApiKey = _ttsFaKeyEdit.getText().toString().trim();

            if ("mofang".equals(ttsEngine) && mfBearer.isEmpty()) { toast("选择魔方引擎，请填写 Key"); return; }
            if ("wusheng".equals(ttsEngine) && wsBearer.isEmpty()) { toast("选择悟声引擎，请填写 Key"); return; }
            if ("fa".equals(ttsEngine) && faApiKey.isEmpty()) { toast("选择轩心云引擎，请填写 Key"); return; }

            putString(KEY_TTS_ENGINE, ttsEngine);
            putString(KEY_WS_BEARER, wsBearer);
            putString(KEY_MF_BEARER, mfBearer);
            putString(KEY_WS_VOICE_ID, wsVoiceId);
            putString(KEY_WS_VOICE_NAME, wsVoiceName);
            putString(KEY_MF_VOICE_ID, mfVoiceId);
            putString(KEY_MF_VOICE_NAME, mfVoiceName);
            putString(KEY_FA_APIKEY, faApiKey);
            putString(KEY_FA_VOICE_ID, faVoiceId);
            putString(KEY_FA_VOICE_NAME, faVoiceName);
            putString(KEY_MS_VOICE_ID, msVoiceId);
            putString(KEY_MS_VOICE_NAME, msVoiceName);

            initTTS();
            toast("TTS 配置已保存");
        }
    });
}

private void showVisionSettingDialog(final Activity activity) {
    LinearLayout content = createDialogContent(activity);

    final Switch swVision = createSwitchItem(activity, content, "启用识图", "跟随AI回复触发；群聊设称呼需含称呼+明确要求，未设称呼需@；随机概率跟随插话率", getBoolean(KEY_VISION_ENABLED, false));

    addLabel(activity, content, "视觉API地址 (URL)");
    final EditText urlEdit = createInput(activity, getString(KEY_VISION_URL, DEFAULT_VISION_URL));
    urlEdit.setHint("例如: " + DEFAULT_VISION_URL);
    content.addView(urlEdit);

    addLabel(activity, content, "API Key (密钥)");
    final EditText keyEdit = createInput(activity, getString(KEY_VISION_KEY, ""));
    keyEdit.setHint("sk-xxxxxx（如智谱开放平台key）");
    content.addView(keyEdit);

    addLabel(activity, content, "视觉模型名称 (Model)");
    final EditText modelEdit = createInput(activity, getString(KEY_VISION_MODEL, DEFAULT_VISION_MODEL));
    modelEdit.setHint("例如: " + DEFAULT_VISION_MODEL + "（免费）");
    content.addView(modelEdit);

    addLabel(activity, content, "识别提示词");
    final EditText promptEdit = createInput(activity, getString(KEY_VISION_PROMPT, "请描述这张图片的内容。"));
    promptEdit.setHint("例如: 请描述这张图片的内容。");
    content.addView(promptEdit);

    addLabel(activity, content, "等待图片时长 (秒)");
    final EditText waitEdit = createInput(activity, String.valueOf(getInt(KEY_VISION_WAIT_MS, 12000) / 1000));
    waitEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    waitEdit.setHint("发文本后等待图片的秒数，超时按普通文本回复");
    content.addView(waitEdit);

    addLabel(activity, content, "识图触发关键词 (逗号分隔)");
    final EditText keywordEdit = createInput(activity, getString(KEY_VISION_KEYWORD, DEFAULT_VISION_KEYWORD));
    keywordEdit.setHint("含这些词的@/消息会等待图片并合并识别");
    content.addView(keywordEdit);

    TextView tip = new TextView(activity);
    tip.setText("提示：默认指向智谱GLM-4V-Flash（免费），需自行到 open.bigmodel.cn 注册获取Key；也支持任意OpenAI兼容视觉端点");
    tip.setTextSize(11);
    tip.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    tip.setPadding(0, 10, 0, 10);
    content.addView(tip);

    showSubDialog(activity, "识图设置", content, new Runnable() {
        public void run() {
            putBoolean(KEY_VISION_ENABLED, swVision.isChecked());
            String url = urlEdit.getText().toString().trim();
            if (TextUtils.isEmpty(url)) url = DEFAULT_VISION_URL;
            putString(KEY_VISION_URL, url);
            putString(KEY_VISION_KEY, keyEdit.getText().toString().trim());
            String model = modelEdit.getText().toString().trim();
            if (TextUtils.isEmpty(model)) model = DEFAULT_VISION_MODEL;
            putString(KEY_VISION_MODEL, model);
            String prompt = promptEdit.getText().toString().trim();
            if (TextUtils.isEmpty(prompt)) prompt = "请描述这张图片的内容。";
            putString(KEY_VISION_PROMPT, prompt);
            try {
                int waitSec = Integer.parseInt(waitEdit.getText().toString().trim());
                if (waitSec < 1) waitSec = 12;
                putInt(KEY_VISION_WAIT_MS, waitSec * 1000);
            } catch (Exception e) {
                putInt(KEY_VISION_WAIT_MS, 12000);
            }
            String kw = keywordEdit.getText().toString().trim();
            if (TextUtils.isEmpty(kw)) kw = DEFAULT_VISION_KEYWORD;
            putString(KEY_VISION_KEYWORD, kw);
            toast("识图设置已保存");
        }
    });
}

private void showPluginSettingDialog(Activity activity) {
    LinearLayout content = createDialogContent(activity);

    final Switch swMusic = createSwitchItem(activity, content, "QQ音乐点歌", "智能识别：仅在用户明确求歌/点歌时触发", getBoolean(KEY_ENABLE_MUSIC, false));

    addLabel(activity, content, "点歌冷却时间 (秒)");
    final EditText musicCdEdit = createInput(activity, String.valueOf(getLong(KEY_CD_MUSIC, 10000L) / 1000L));
    musicCdEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(musicCdEdit);

    addLabel(activity, content, "点歌延迟回复 (秒)");
    final EditText musicDelayEdit = createInput(activity, String.valueOf(getLong(KEY_DELAY_MUSIC, 0L)));
    musicDelayEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(musicDelayEdit);

    final Switch swSelfClick = createSwitchItem(activity, content, "自己点歌(隐藏指令)", "点击发送按钮时也触发点歌", "on".equals(getString(KEY_MUSIC_SELF_CLICK, "off")));
    final Switch swVoiceMode = createSwitchItem(activity, content, "语音点歌模式", "开启后发送语音消息而非音乐卡片", "on".equals(getString(KEY_MUSIC_VOICE_MODE, "off")));
    final Switch swAvatar = createSwitchItem(activity, content, "封面改为头像", "点歌卡片封面使用发送者头像", "on".equals(getString(KEY_MUSIC_AVATAR, "off")));
    final Switch swNickname = createSwitchItem(activity, content, "歌手改为昵称", "歌手名显示为发送者昵称", "on".equals(getString(KEY_MUSIC_NICKNAME, "off")));

    addLabel(activity, content, "昵称后缀（在昵称后追加）");
    final EditText suffixEdit = createInput(activity, getString(KEY_MUSIC_SINGER_SUFFIX, ""));
    suffixEdit.setHint("例如：点歌、推荐");
    content.addView(suffixEdit);

    final Switch swCustomSinger = createSwitchItem(activity, content, "自定义歌手名", "允许通过指令自定义歌手（格式：点歌 歌名&歌手名）", "on".equals(getString(KEY_MUSIC_CUSTOM_SINGER_ENABLED, "off")));

    addLabel(activity, content, "默认歌手名（留空则使用原歌手）");
    final EditText defaultSingerEdit = createInput(activity, getString(KEY_MUSIC_DEFAULT_SINGER, ""));
    content.addView(defaultSingerEdit);

    addLabel(activity, content, "触发指令（逗号分隔）");
    final EditText triggerEdit = createInput(activity, getString(KEY_MUSIC_TRIGGER, DEFAULT_TRIGGER));
    triggerEdit.setHint("例如：点歌,我要听,播放");
    content.addView(triggerEdit);

    addLabel(activity, content, "自定义 AppID");
    final EditText appidEdit = createInput(activity, getString(KEY_MUSIC_APPID, DEFAULT_APPID));
    content.addView(appidEdit);

    TextView divideVoice = new TextView(activity);
    divideVoice.setText("--- 语音点歌优先级 ---");
    divideVoice.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divideVoice.setGravity(Gravity.CENTER);
    divideVoice.setPadding(0, 20, 0, 20);
    content.addView(divideVoice);

    String currentPriority = getString(KEY_VOICE_PRIORITY, "1");

    final LinearLayout priorityLayout = new LinearLayout(activity);
    priorityLayout.setOrientation(LinearLayout.VERTICAL);
    priorityLayout.setBackground(getRoundedBg(Color.parseColor(UI_COLOR_CARD), 30));
    priorityLayout.setPadding(30, 20, 30, 20);
    LinearLayout.LayoutParams priorityParams = new LinearLayout.LayoutParams(-1, -2);
    priorityParams.setMargins(0, 0, 0, 25);
    priorityLayout.setLayoutParams(priorityParams);

    final String[] priorityOptions = {"QQ音乐优先", "酷我音乐优先", "女生翻唱优先"};
    final String[] priorityValues = {"1", "2", "3"};

    for (int i = 0; i < priorityOptions.length; i++) {
        final int index = i;
        LinearLayout itemLayout = new LinearLayout(activity);
        itemLayout.setOrientation(LinearLayout.HORIZONTAL);
        itemLayout.setGravity(Gravity.CENTER_VERTICAL);
        itemLayout.setPadding(10, 15, 10, 15);

        final TextView optionText = new TextView(activity);
        optionText.setText(priorityOptions[i]);
        optionText.setTextSize(15);
        optionText.setTextColor(Color.parseColor(UI_COLOR_TEXT));
        optionText.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));

        final RadioButton radioBtn = new RadioButton(activity);
        radioBtn.setChecked(currentPriority.equals(priorityValues[i]));
        radioBtn.setTag(priorityValues[i]);

        itemLayout.addView(optionText);
        itemLayout.addView(radioBtn);
        itemLayout.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selectPriority(priorityLayout, priorityValues[index]);
            }
        });

        priorityLayout.addView(itemLayout);

        if (i < priorityOptions.length - 1) {
            View divider = new View(activity);
            divider.setBackgroundColor(Color.parseColor("#E8E0F0"));
            LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(-1, 1);
            divParams.setMargins(10, 5, 10, 5);
            divider.setLayoutParams(divParams);
            priorityLayout.addView(divider);
        }
    }

    content.addView(priorityLayout);

    TextView divideGirl = new TextView(activity);
    divideGirl.setText("--- 女生翻唱设置 ---");
    divideGirl.setTextColor(Color.parseColor(UI_COLOR_PRIMARY));
    divideGirl.setGravity(Gravity.CENTER);
    divideGirl.setPadding(0, 20, 0, 20);
    content.addView(divideGirl);

    final Switch swGirlFc = createSwitchItem(activity, content, "启用女生翻唱", "优先使用女生翻唱API（yx520.ltd）", "on".equals(getString(KEY_ENABLE_GIRLFC, "off")));
    final Switch swGirlFcDefault = createSwitchItem(activity, content, "默认女生翻唱", "语音点歌默认使用女生翻唱版本", "on".equals(getString(KEY_GIRLFC_DEFAULT, "off")));

    addLabel(activity, content, "女生翻唱触发词（逗号分隔，歌名包含即触发）");
    final EditText girlFcTriggerEdit = createInput(activity, getString(KEY_GIRLFC_TRIGGER, "女声,女生,女版,翻唱"));
    girlFcTriggerEdit.setHint("例如：女声,女生,女版,翻唱");
    content.addView(girlFcTriggerEdit);

    final Switch swEmoji = createSwitchItem(activity, content, "智能表情包", "自动分析情绪并发送表情", getBoolean(KEY_ENABLE_EMOJI, false));
    final Switch swWxEmoji = createSwitchItem(activity, content, "微信原生表情", "随机使用微信原生emoji字符（与本地gif各占50%）", getBoolean(KEY_EMOJI_WX, false));
    addLabel(activity, content, "表情包触发概率 (0-100%)");
    final EditText emojiProbEdit = createInput(activity, String.valueOf(getInt(KEY_EMOJI_PROB, 10)));
    emojiProbEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
    content.addView(emojiProbEdit);

    showSubDialog(activity, "插件管理", content, new Runnable() {
        public void run() {
            putBoolean(KEY_ENABLE_MUSIC, swMusic.isChecked());
            try {
                long cdSec = Long.parseLong(musicCdEdit.getText().toString().trim());
                putLong(KEY_CD_MUSIC, cdSec * 1000L);
                long delaySec = Long.parseLong(musicDelayEdit.getText().toString().trim());
                putLong(KEY_DELAY_MUSIC, delaySec);
            } catch (Exception e) {
                toast("请输入有效的数字");
            }
            putString(KEY_MUSIC_SELF_CLICK, swSelfClick.isChecked() ? "on" : "off");
            putString(KEY_MUSIC_VOICE_MODE, swVoiceMode.isChecked() ? "on" : "off");
            putString(KEY_MUSIC_AVATAR, swAvatar.isChecked() ? "on" : "off");
            putString(KEY_MUSIC_NICKNAME, swNickname.isChecked() ? "on" : "off");
            putString(KEY_MUSIC_SINGER_SUFFIX, suffixEdit.getText().toString().trim());
            putString(KEY_MUSIC_CUSTOM_SINGER_ENABLED, swCustomSinger.isChecked() ? "on" : "off");
            putString(KEY_MUSIC_DEFAULT_SINGER, defaultSingerEdit.getText().toString().trim());
            String trigger = triggerEdit.getText().toString().trim();
            if (TextUtils.isEmpty(trigger)) trigger = DEFAULT_TRIGGER;
            putString(KEY_MUSIC_TRIGGER, trigger);
            String appid = appidEdit.getText().toString().trim();
            if (TextUtils.isEmpty(appid)) appid = DEFAULT_APPID;
            putString(KEY_MUSIC_APPID, appid);

            String selectedPriority = getSelectedPriority(priorityLayout);
            if (!TextUtils.isEmpty(selectedPriority)) {
                putString(KEY_VOICE_PRIORITY, selectedPriority);
            }

            putString(KEY_ENABLE_GIRLFC, swGirlFc.isChecked() ? "on" : "off");
            putString(KEY_GIRLFC_DEFAULT, swGirlFcDefault.isChecked() ? "on" : "off");
            String girlFcTrigger = girlFcTriggerEdit.getText().toString().trim();
            if (TextUtils.isEmpty(girlFcTrigger)) girlFcTrigger = "女声,女生,女版,翻唱";
            putString(KEY_GIRLFC_TRIGGER, girlFcTrigger);

            putBoolean(KEY_ENABLE_EMOJI, swEmoji.isChecked());
            putBoolean(KEY_EMOJI_WX, swWxEmoji.isChecked());
            try {
                putInt(KEY_EMOJI_PROB, Integer.parseInt(emojiProbEdit.getText().toString().trim()));
            } catch(Exception e) {
                toast("请输入有效的数字");
            }
            toast("插件设置已保存");
        }
    });
}

private void selectPriority(LinearLayout layout, String value) {
    for (int i = 0; i < layout.getChildCount(); i++) {
        View child = layout.getChildAt(i);
        if (child instanceof LinearLayout) {
            LinearLayout item = (LinearLayout) child;
            for (int j = 0; j < item.getChildCount(); j++) {
                View view = item.getChildAt(j);
                if (view instanceof RadioButton) {
                    RadioButton rb = (RadioButton) view;
                    rb.setChecked(rb.getTag().equals(value));
                }
            }
        }
    }
}

private String getSelectedPriority(LinearLayout layout) {
    for (int i = 0; i < layout.getChildCount(); i++) {
        View child = layout.getChildAt(i);
        if (child instanceof LinearLayout) {
            LinearLayout item = (LinearLayout) child;
            for (int j = 0; j < item.getChildCount(); j++) {
                View view = item.getChildAt(j);
                if (view instanceof RadioButton) {
                    RadioButton rb = (RadioButton) view;
                    if (rb.isChecked()) {
                        return (String) rb.getTag();
                    }
                }
            }
        }
    }
    return "1";
}

// ==================== 权限管理 ====================
private void showScopeSettingDialog(Activity activity) {
    LinearLayout content = createDialogContent(activity);

    Button btnGroups = createButton(activity, "群聊开关");
    btnGroups.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showScopeDialog(false); } });
    content.addView(btnGroups);

    Button btnFriends = createButton(activity, "好友开关");
    btnFriends.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showScopeDialog(true); } });
    content.addView(btnFriends);

    showSubDialog(activity, "权限管理", content, null);
}

private void showScopeDialog(final boolean isFriend) {
    String title = isFriend ? "好友开关" : "群聊开关";
    ai_showLoadingDialog(title, "正在加载列表...", new Runnable() {
        public void run() {
            if (isFriend) { if (aiSCachedFriendList == null) aiSCachedFriendList = getFriendList(); }
            else { if (aiSCachedGroupList == null) aiSCachedGroupList = getGroupList(); }

            new Handler(Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    List rawList = isFriend ? aiSCachedFriendList : aiSCachedGroupList;
                    if (rawList == null || rawList.isEmpty()) { toast("列表为空"); return; }

                    final List allNames = new ArrayList();
                    final List allIds = new ArrayList();
                    final Set enabledIds = new HashSet();

                    for (int i = 0; i < rawList.size(); i++) {
                        try {
                            Object item = rawList.get(i);
                            String name = "";
                            String id = "";

                            if (isFriend) {
                                try {
                                    java.lang.reflect.Method getNickname = item.getClass().getMethod("getNickname");
                                    java.lang.reflect.Method getWxid = item.getClass().getMethod("getWxid");
                                    String nickname = (String) getNickname.invoke(item);
                                    name = TextUtils.isEmpty(nickname) ? "未知" : nickname;
                                    id = (String) getWxid.invoke(item);
                                    try {
                                        java.lang.reflect.Method getRemark = item.getClass().getMethod("getRemarkName");
                                        String remark = (String) getRemark.invoke(item);
                                        if (!TextUtils.isEmpty(remark) && !remark.equals(id)) name = remark;
                                    } catch (Exception eR) {}
                                } catch (Exception e) {
                                    try {
                                        java.lang.reflect.Field field = item.getClass().getField("nickname");
                                        name = String.valueOf(field.get(item));
                                        field = item.getClass().getField("wxid");
                                        id = String.valueOf(field.get(item));
                                        try {
                                            java.lang.reflect.Field fieldRemark = item.getClass().getField("remarkName");
                                            String remark = String.valueOf(fieldRemark.get(item));
                                            if (!TextUtils.isEmpty(remark) && !remark.equals(id)) name = remark;
                                        } catch (Exception eR2) {}
                                    } catch (Exception e2) {
                                        continue;
                                    }
                                }
                            } else {
                                try {
                                    java.lang.reflect.Method getName = item.getClass().getMethod("getName");
                                    java.lang.reflect.Method getRoomId = item.getClass().getMethod("getRoomId");
                                    String groupName = (String) getName.invoke(item);
                                    name = TextUtils.isEmpty(groupName) ? "未知群聊" : groupName;
                                    id = (String) getRoomId.invoke(item);
                                    try {
                                        java.lang.reflect.Method getRemark = item.getClass().getMethod("getRemarkName");
                                        String remark = (String) getRemark.invoke(item);
                                        if (!TextUtils.isEmpty(remark)) name = remark;
                                        else {
                                            java.lang.reflect.Method getDisplay = item.getClass().getMethod("getDisplayName");
                                            String disp = (String) getDisplay.invoke(item);
                                            if (!TextUtils.isEmpty(disp)) name = disp;
                                        }
                                    } catch (Exception eR) {}
                                } catch (Exception e) {
                                    try {
                                        java.lang.reflect.Field field = item.getClass().getField("name");
                                        name = String.valueOf(field.get(item));
                                        field = item.getClass().getField("roomId");
                                        id = String.valueOf(field.get(item));
                                    } catch (Exception e2) {
                                        continue;
                                    }
                                }
                            }

                            if (!TextUtils.isEmpty(id)) {
                                allNames.add(name + "\nID:" + id);
                                allIds.add(id);
                                if (aiGetInt(id, "ai_switch", 0) == 1) enabledIds.add(id);
                            }
                        } catch (Exception e) {
                            logIf("处理列表项异常: " + e.toString());
                        }
                    }

                    if (allIds.isEmpty()) {
                        toast("没有有效数据");
                        return;
                    }

                    ai_showMultiSelectDialog(title, allNames, allIds, enabledIds, "搜索...", new Runnable() {
                        public void run() {
                            new Thread(new Runnable() {
                                public void run() {
                                    for (int i=0; i< allIds.size(); i++) {
                                        String currentId = (String) allIds.get(i);
                                        int newState = enabledIds.contains(currentId) ? 1 : 0;
                                        int newState2 = aiGetInt(currentId, "ai_switch", 0);
                                        if (newState != newState2) aiPutInt(currentId, "ai_switch", newState);
                                    }
                                }
                            }).start();
                        }
                    }, null);
                }
            });
        }
    });
}

private void ai_showMultiSelectDialog(String title, final List allNames, final List allIds, final Set selectedIds, String hint, final Runnable onConfirm, Runnable unused) {
    final Activity topActivity = getTopActivity();
    if (topActivity == null) return;
    final Set tempSelected = new HashSet(selectedIds);
    ScrollView sv = new ScrollView(topActivity);
    LinearLayout main = new LinearLayout(topActivity);
    main.setOrientation(LinearLayout.VERTICAL);
    main.setPadding(50, 40, 50, 40);
    main.setBackgroundColor(Color.parseColor(UI_COLOR_BG));
    sv.addView(main);
    main.addView(createHeaderView(title));
    LinearLayout card = createCard(topActivity);
    card.setBackground(getRoundedBg(Color.WHITE, 40));
    card.setPadding(20, 20, 20, 20);
    final EditText search = new EditText(topActivity);
    search.setHint(hint);
    GradientDrawable shape = new GradientDrawable();
    shape.setCornerRadius(30);
    shape.setColor(Color.parseColor("#F5F5F5"));
    search.setBackground(shape);
    search.setPadding(32, 28, 32, 28);
    search.setTextColor(Color.parseColor(UI_COLOR_TEXT));
    LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, -2);
    searchParams.setMargins(0, 0, 0, 20);
    search.setLayoutParams(searchParams);
    card.addView(search);
    final ListView lv = new ListView(topActivity);
    card.addView(lv);
    main.addView(card);
    final List showNames = new ArrayList();
    final List showIds = new ArrayList();
    final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return showNames.size(); }
        public Object getItem(int position) { return showNames.get(position); }
        public long getItemId(int position) { return position; }
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout layout; CheckBox checkBox; TextView textView;
            if (convertView == null) {
                layout = new LinearLayout(parent.getContext());
                layout.setOrientation(LinearLayout.HORIZONTAL);
                layout.setGravity(Gravity.CENTER_VERTICAL);
                layout.setPadding(10, 20, 10, 20);
                checkBox = new CheckBox(parent.getContext());
                checkBox.setFocusable(false); checkBox.setClickable(false);
                textView = new TextView(parent.getContext());
                textView.setTextSize(16);
                textView.setTextColor(Color.parseColor(UI_COLOR_TEXT));
                textView.setPadding(20, 0, 0, 0);
                layout.addView(checkBox); layout.addView(textView);
                convertView = layout; convertView.setTag(new View[]{checkBox, textView});
            } else {
                layout = (LinearLayout) convertView;
                View[] views = (View[]) convertView.getTag();
                checkBox = (CheckBox) views[0]; textView = (TextView) views[1];
            }
            String name = (String) showNames.get(position);
            String id = (String) showIds.get(position);
            textView.setText(name);
            checkBox.setChecked(tempSelected.contains(id));
            return convertView;
        }
    };
    lv.setAdapter(adapter);
    final Runnable updateList = new Runnable() {
        public void run() {
            String k = search.getText().toString().toLowerCase();
            showNames.clear(); showIds.clear();
            for(int i=0; i<allNames.size(); i++) {
                String name = (String) allNames.get(i);
                String id = (String) allIds.get(i);
                if(k.isEmpty() || name.toLowerCase().contains(k)) { showNames.add(name); showIds.add(id); }
            }
            adapter.notifyDataSetChanged();
            int h = 0; if (showNames.size() > 0) h = Math.min(showNames.size() * 150, 800);
            lv.setLayoutParams(new LinearLayout.LayoutParams(-1, h));
            updateSelectAllBtnText(search, tempSelected, showIds);
        }
    };
    lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
        public void onItemClick(AdapterView parent, View view, int position, long id) {
            String rid = (String) showIds.get(position);
            if (tempSelected.contains(rid)) tempSelected.remove(rid); else tempSelected.add(rid);
            adapter.notifyDataSetChanged(); updateSelectAllBtnText(search, tempSelected, showIds);
        }
    });
    search.addTextChangedListener(new TextWatcher() {
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        public void onTextChanged(CharSequence s, int start, int before, int count) {}
        public void afterTextChanged(Editable s) { updateList.run(); }
    });
    AlertDialog dialog = ai_buildCommonAlertDialog(topActivity, "", sv, "保存", new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface d, int w) { selectedIds.clear(); selectedIds.addAll(tempSelected); if(onConfirm!=null) onConfirm.run(); }
    }, "取消", null, "全选", null);
    search.setTag(dialog);
    dialog.setOnShowListener(new DialogInterface.OnShowListener() {
        public void onShow(DialogInterface d) {
            ai_setupUnifiedDialog((AlertDialog)d);
            final Button neutralBtn = ((AlertDialog)d).getButton(AlertDialog.BUTTON_NEUTRAL);
            neutralBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    boolean isAllSelected = true; if (showIds.isEmpty()) isAllSelected = false;
                    for (int i=0; i<showIds.size(); i++) { if (!tempSelected.contains(showIds.get(i))) { isAllSelected = false; break; } }
                    if (isAllSelected) { for (int i=0; i<showIds.size(); i++) tempSelected.remove(showIds.get(i)); neutralBtn.setText("全选"); }
                    else { for (int i=0; i<showIds.size(); i++) tempSelected.add(showIds.get(i)); neutralBtn.setText("取消全选"); }
                    adapter.notifyDataSetChanged();
                }
            });
        }
    });
    dialog.show(); updateList.run();
}

private void updateSelectAllBtnText(View tagHolder, Set selected, List currentList) {
    try {
        AlertDialog dialog = (AlertDialog) tagHolder.getTag();
        if(dialog == null) return;
        Button btn = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if(btn == null) return;
        boolean isAllSelected = true; if(currentList.isEmpty()) isAllSelected = false;
        for (int i=0; i<currentList.size(); i++) { if (!selected.contains(currentList.get(i))) { isAllSelected = false; break; } }
        btn.setText(isAllSelected ? "取消全选" : "全选");
    } catch(Exception e) {}
}

private void addMenuButton(Context ctx, LinearLayout parent, String title, String subTitle, View.OnClickListener listener) {
    LinearLayout btnLayout = new LinearLayout(ctx);
    btnLayout.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(c("FFF6F6F6"));
    bg.setCornerRadius(dp(10));
    bg.setStroke(dp(1), c("FFE8E8E8"));
    btnLayout.setBackgroundDrawable(bg);
    btnLayout.setPadding(dp(14), dp(10), dp(14), dp(10));
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.setMargins(0, 0, 0, dp(8));
    btnLayout.setLayoutParams(params);
    btnLayout.setClickable(true);
    btnLayout.setOnClickListener(listener);

    btnLayout.addView(T(ctx, title, 15, c("333333"), true));
    if (subTitle != null && !subTitle.isEmpty()) {
        btnLayout.addView(T(ctx, subTitle, 11, c("999999"), false));
    }

    parent.addView(btnLayout);
}

private void showSubDialog(Context ctx, String titleStr, View contentView, final Runnable onSave) {
    final Dialog dialog = new Dialog(ctx);
    styleDialog(dialog);

    LinearLayout root = new LinearLayout(ctx);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), dp(12), dp(16), dp(12));
    root.setBackgroundDrawable(roundedBg(32, -1));
    root.addView(dialogTitle(titleStr));
    root.addView(SP(ctx, 4));

    ScrollView sv = new ScrollView(ctx);
    LinearLayout container = new LinearLayout(ctx);
    container.setOrientation(LinearLayout.VERTICAL);
    container.setPadding(0, 0, 0, 0);
    container.addView(contentView);
    sv.addView(container);

    LinearLayout.LayoutParams svParams = new LinearLayout.LayoutParams(-1, 0);
    svParams.weight = 1;
    root.addView(sv, svParams);

    LinearLayout btnBar = new LinearLayout(ctx);
    btnBar.setOrientation(LinearLayout.HORIZONTAL);
    btnBar.setGravity(Gravity.CENTER);

    Button btnCancel = new Button(ctx);
    btnCancel.setText("返回");
    btnCancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dialog.dismiss(); } });
    btnBar.addView(btnCancel);

    if (onSave != null) {
        Button btnSave = new Button(ctx);
        btnSave.setText("保存");
        btnSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onSave.run();
                dialog.dismiss();
            }
        });
        btnBar.addView(btnSave);
    }

    root.addView(SP(ctx, 6));
    root.addView(btnBar);
    dialog.setContentView(root);
    try {
        android.app.Activity act = (android.app.Activity) ctx;
        int[] ss = screenSize(act);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (dialog.getWindow() != null) dialog.getWindow().setLayout(pw, -2);
    } catch (Throwable e) { }
    dialog.show();
}

private Switch createSwitchItem(Context ctx, LinearLayout parent, String title, String subTitle, boolean initialChecked) {
    Switch sw = new Switch(ctx);
    sw.setChecked(initialChecked);
    parent.addView(swRow(title, subTitle, sw));
    return sw;
}

private LinearLayout createCard(Context ctx) {
    LinearLayout l = new LinearLayout(ctx);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(40, 40, 40, 40);
    l.setBackground(getRoundedBg(Color.parseColor(UI_COLOR_CARD), 40));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, 30);
    l.setLayoutParams(p);
    return l;
}

private LinearLayout createHeaderView(String title) {
    LinearLayout header = new LinearLayout(getTopActivity());
    header.setOrientation(LinearLayout.VERTICAL);
    header.setGravity(Gravity.CENTER);
    header.setPadding(0, 10, 0, 20);
    TextView titleTv = new TextView(getTopActivity());
    titleTv.setText(title);
    titleTv.setTextSize(20);
    titleTv.setTextColor(Color.parseColor(UI_COLOR_TITLE));
    try { titleTv.getPaint().setFakeBoldText(true); } catch (Exception e) {}
    titleTv.setGravity(Gravity.CENTER);
    header.addView(titleTv);
    return header;
}

private void addLabel(Context ctx, LinearLayout parent, String text) {
    parent.addView(T(ctx, text, 13, c("666666"), true));
    parent.addView(SP(ctx, 2));
}

private LinearLayout createDialogContent(Context ctx) {
    LinearLayout l = new LinearLayout(ctx);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(0, 0, 0, 0);
    return l;
}

private EditText createInput(Context ctx, String defaultVal) {
    EditText et = new EditText(ctx);
    et.setText(defaultVal);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(c("FFFFFFFF"));
    bg.setCornerRadius(dp(8));
    bg.setStroke(dp(1), c("FFD0D0D0"));
    et.setBackgroundDrawable(bg);
    et.setTextColor(c("FF333333"));
    et.setPadding(dp(10), dp(8), dp(10), dp(8));
    et.setTextSize(14);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(8));
    et.setLayoutParams(p);
    return et;
}

private Button createButton(Context ctx, String text) {
    Button btn = new Button(ctx);
    btn.setText(text);
    btn.setTextSize(14);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 110);
    p.setMargins(0, 10, 0, 20);
    btn.setLayoutParams(p);
    return btn;
}

private Button createRoundButton(Context ctx, String text, String bgColor, String textColor) {
    Button btn = new Button(ctx);
    btn.setText(text);
    btn.setTextColor(Color.parseColor(textColor));
    btn.setTextSize(14);
    try { btn.getPaint().setFakeBoldText(true); } catch(Exception e){}

    if (bgColor.equalsIgnoreCase("#FFFFFF")) {
        bgColor = UI_COLOR_BTN_SEC;
        if (textColor.equalsIgnoreCase("#FFFFFF")) {
             btn.setTextColor(Color.parseColor("#888888"));
        }
    }

    GradientDrawable shape = getRoundedBg(Color.parseColor(bgColor), 30);
    btn.setBackground(shape);
    btn.setStateListAnimator(null);
    return btn;
}

private GradientDrawable getRoundedBg(int color, int radius) {
    GradientDrawable gd = new GradientDrawable();
    gd.setColor(color);
    gd.setCornerRadius(radius);
    return gd;
}

private void ai_styleDialogButtons(AlertDialog dialog) {
    int[] buttonTypes = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL};
    for (int i=0; i<buttonTypes.length; i++) {
        int type = buttonTypes[i];
        Button btn = dialog.getButton(type);
        if (btn != null) {
            btn.setTextSize(14);
            try { btn.getPaint().setFakeBoldText(true); } catch (Exception e) {}
            btn.setPadding(30, 0, 30, 0);
            btn.setGravity(Gravity.CENTER);
            btn.setAllCaps(false);
            try { btn.setElevation(0f); } catch(Exception e) {}
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, 100);
            params.gravity = Gravity.CENTER;
            params.setMargins(15, 0, 15, 0);
            btn.setLayoutParams(params);
        }
    }
}

private AlertDialog ai_buildCommonAlertDialog(Context context, String title, View view, String positiveBtnText, DialogInterface.OnClickListener positiveListener, String negativeBtnText, DialogInterface.OnClickListener negativeListener, String neutralBtnText, DialogInterface.OnClickListener neutralListener) {
    AlertDialog.Builder builder = new AlertDialog.Builder(context);
    builder.setTitle(title);
    builder.setView(view);
    if (positiveBtnText != null) builder.setPositiveButton(positiveBtnText, positiveListener);
    if (negativeBtnText != null) builder.setNegativeButton(negativeBtnText, negativeListener);
    if (neutralBtnText != null) builder.setNeutralButton(neutralBtnText, neutralListener);
    final AlertDialog dialog = builder.create();
    dialog.setOnShowListener(new DialogInterface.OnShowListener() { public void onShow(DialogInterface d) { ai_setupUnifiedDialog(dialog); } });
    return dialog;
}

private void ai_setupUnifiedDialog(AlertDialog dialog) {
    GradientDrawable dialogBg = new GradientDrawable();
    dialogBg.setCornerRadius(48);
    dialogBg.setColor(Color.parseColor(UI_COLOR_BG));
    dialog.getWindow().setBackgroundDrawable(dialogBg);
    ai_styleDialogButtons(dialog);
}

private void ai_showLoadingDialog(String title, String message, final Runnable dataLoadTask) {
    Activity act = getTopActivity();
    if (act == null) {
        if (dataLoadTask != null) dataLoadTask.run();
        return;
    }
    LinearLayout initialLayout = new LinearLayout(act);
    initialLayout.setOrientation(LinearLayout.HORIZONTAL);
    initialLayout.setPadding(50, 50, 50, 50);
    initialLayout.setGravity(Gravity.CENTER_VERTICAL);
    ProgressBar progressBar = new ProgressBar(act);
    initialLayout.addView(progressBar);
    TextView loadingText = new TextView(act);
    loadingText.setText(message);
    loadingText.setPadding(20, 0, 0, 0);
    initialLayout.addView(loadingText);
    final AlertDialog loadingDialog = ai_buildCommonAlertDialog(act, title, initialLayout, null, null, "取消", new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface d, int w) { d.dismiss(); }
    }, null, null);
    loadingDialog.setCancelable(false);
    loadingDialog.show();
    new Thread(new Runnable() {
        public void run() {
            try { dataLoadTask.run(); }
            finally { new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() { try { loadingDialog.dismiss(); } catch (Exception e) {} } }); }
        }
    }).start();
}

// ==================== 存储与工具方法 ====================
private void updateAssistantHistory(String talker, String role, String content) {
    assistantHistory.putIfAbsent(talker, new CopyOnWriteArrayList());
    CopyOnWriteArrayList list = (CopyOnWriteArrayList) assistantHistory.get(talker);

    HashMap map = new HashMap();
    map.put("role", role);
    map.put("content", content);
    list.add(map);

    while (list.size() > ASSISTANT_MAX_HISTORY) list.remove(0);
}

private void updateMessageHistory(String talker, String sender, String content, String role, String name) {
    messageHistory.putIfAbsent(talker, new CopyOnWriteArrayList());
    HashMap record = new HashMap();
    record.put("sender", sender);
    record.put("content", content);
    record.put("role", role);
    record.put("name", name);
    record.put("timestamp", System.currentTimeMillis());

    CopyOnWriteArrayList list = (CopyOnWriteArrayList) messageHistory.get(talker);
    list.add(record);

    int maxLen = getInt(KEY_CONTEXT_LEN, 20);
    while (list.size() > maxLen) list.remove(0);
}

private String getGroupContext(String talker) {
    if (!messageHistory.containsKey(talker)) return "";
    StringBuilder sb = new StringBuilder();
    CopyOnWriteArrayList list = (CopyOnWriteArrayList) messageHistory.get(talker);

    long currentTime = System.currentTimeMillis();
    int expireMinutes = getInt(KEY_CONTEXT_EXPIRE, 30);
    long expireMs = expireMinutes * 60 * 1000L;

    for (int i=0; i<list.size(); i++) {
        HashMap map = (HashMap) list.get(i);

        if (map.containsKey("timestamp")) {
            long msgTime = (long) map.get("timestamp");
            if (currentTime - msgTime > expireMs) {
                continue;
            }
        }

        String c = (String) map.get("content");
        String name = (String) map.get("name");
        String senderId = (String) map.get("sender");

        if (myWxid.equals(senderId)) {
            sb.append("我: ").append(c).append("\n");
        } else {
            sb.append(name).append(": ").append(c).append("\n");
        }
    }
    return sb.toString();
}

private boolean hasRecentMessageFromMe(String talker) {
    if (!messageHistory.containsKey(talker)) return false;
    CopyOnWriteArrayList list = (CopyOnWriteArrayList) messageHistory.get(talker);
    if (list.isEmpty()) return false;
    HashMap last = (HashMap) list.get(list.size() - 1);
    return myWxid.equals(last.get("sender"));
}

private String filterAtContent(String content) {
    if (TextUtils.isEmpty(content)) return "";
    String temp = content.trim();
    try {
        String self = null;
        try { self = getLoginWxid(); } catch (Throwable e) { }
        String[] mine = new String[3];
        try { mine[0] = getFriendNickName(self); } catch (Throwable e) { }
        try { mine[1] = getFriendRemarkName(self); } catch (Throwable e) { }
        mine[2] = getString(KEY_BOT_NAME, "");
        for (int i = 0; i < mine.length; i++) {
            String nm = mine[i];
            if (TextUtils.isEmpty(nm) || "null".equals(nm)) continue;
            String escaped = java.util.regex.Pattern.quote(nm.trim());
            java.util.regex.Pattern p = java.util.regex.Pattern.compile("^\\s*@\\s*" + escaped + "[\\s\\u00A0\\u2005，。：！？、；,.;:!?]*");
            temp = p.matcher(temp).replaceFirst("").trim();
        }
        if (!temp.isEmpty()) {
            temp = PATTERN_AT_PREFIX.matcher(temp).replaceAll("").trim();
        }
        if (!temp.isEmpty() && temp.matches("^@\\S+$")) {
            temp = "";
        }
        return temp;
    } catch (Exception e) {
        return temp;
    }
}

private String buildEmptyAtPrompt() {
    String[] prompts = {
        "（对方只@了你，但没有发送具体内容。请自然地主动开启对话：先结合当前时间和近期聊天氛围说一句贴合场景的问候或回应，再温和地问一句对方想让你做什么。语气像熟悉的朋友，简短自然，不要说'有什么可以帮您'这类客服腔，也不要逐条罗列功能。）",
        "（对方@了你但没发文字。请主动关心一下：依据当前时间段和群里的聊天语境，自然地打个招呼，再轻声询问有什么需要帮忙的。回复要有人情味、不套路，两三句话即可。）",
        "（对方只是@了你，没有具体话题。请像朋友见面一样主动起个话头：可以结合今天的时间点、群里的气氛或最近聊到的事寒暄一句，然后友好地问对方找你是不是有事。保持自然活泼，切忌机械复读。）"
    };
    try {
        return prompts[(int) (Math.random() * prompts.length)];
    } catch (Exception e) {
        return prompts[0];
    }
}

private boolean callBool(Object obj, String method) { try { return (boolean) obj.getClass().getMethod(method).invoke(obj); } catch(Exception e) { return false; } }
private String callStr(Object obj, String method) { try { Object r = obj.getClass().getMethod(method).invoke(obj); return r == null ? "" : (String) r; } catch(Exception e) { return ""; } }
private long callLong(Object obj, String method) { try { return (long) obj.getClass().getMethod(method).invoke(obj); } catch(Exception e) { return 0L; } }

private String safeHost(String urlStr) {
    try {
        URL u = new URL(urlStr);
        return u.getHost();
    } catch (Exception e) {
        return "unknown";
    }
}

public void NewFile(String Path) {
    File file = new File(Path);
    if (!file.exists()) {
        File parentDir = file.getParentFile();
        if (parentDir != null && !parentDir.exists()) parentDir.mkdirs();
        try { file.createNewFile(); } catch (IOException e) {}
    }
}

public String Read(String Path) {
    try {
        File file = new File(Path);
        if (!file.exists()) return null;
        BufferedReader bf = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String str;
        while ((str = bf.readLine()) != null) sb.append("\n").append(str);
        bf.close();
        if (sb.length() == 0) return null;
        return sb.substring(1);
    } catch (IOException ioe) { return null; }
}

public void Write(String Path, String WriteData) {
    try {
        File file = new File(Path);
        File parentDir = file.getParentFile();
        if (parentDir != null && !parentDir.exists()) parentDir.mkdirs();
        File tmp = new File(Path + ".tmp");
        FileOutputStream fos = new FileOutputStream(tmp);
        OutputStreamWriter osw = new OutputStreamWriter(fos, "UTF-8");
        osw.write(WriteData);
        osw.flush();
        osw.close();
        fos = null;
        if (file.exists()) file.delete();
        if (!tmp.renameTo(file)) {
            FileOutputStream fos2 = new FileOutputStream(file);
            OutputStreamWriter osw2 = new OutputStreamWriter(fos2, "UTF-8");
            osw2.write(WriteData);
            osw2.flush();
            osw2.close();
            tmp.delete();
        }
    } catch (IOException e) {}
}

public void aiPutString(String setName, String itemName, String value) {
    try {
        synchronized (cfgCache) {
            String filePath = JAVA_PATH + "/data/" + pluginId + "/" + setName;
            NewFile(filePath);
            String userData = readCachedConfig(setName);
            JSONObject json = (userData == null || userData.isEmpty()) ? new JSONObject() : new JSONObject(userData);
            json.put(itemName, value);
            writeCachedConfig(setName, json.toString());
        }
    } catch (Exception e) {}
}

public String aiGetString(String setName, String itemName, String defaultValue) {
    try {
        String userData = readCachedConfig(setName);
        if (userData == null || userData.isEmpty()) return defaultValue;
        JSONObject userDataJson = new JSONObject(userData);
        return userDataJson.has(itemName) ? userDataJson.getString(itemName) : defaultValue;
    } catch (Exception e) { return defaultValue; }
}

public void aiPutInt(String setName, String itemName, int value) {
    try {
        synchronized (cfgCache) {
            String filePath = JAVA_PATH + "/data/" + pluginId + "/" + setName;
            NewFile(filePath);
            String userData = readCachedConfig(setName);
            JSONObject json = (userData == null || userData.isEmpty()) ? new JSONObject() : new JSONObject(userData);
            json.put(itemName, value);
            writeCachedConfig(setName, json.toString());
        }
    } catch (Exception e) {}
}

public int aiGetInt(String setName, String itemName, int defaultValue) {
    try {
        String userData = readCachedConfig(setName);
        if (userData == null || userData.isEmpty()) return defaultValue;
        JSONObject userDataJson = new JSONObject(userData);
        return userDataJson.has(itemName) ? userDataJson.getInt(itemName) : defaultValue;
    } catch (Exception e) { return defaultValue; }
}

public void aiPutBoolean(String setName, String key, boolean value) {
    try {
        synchronized (cfgCache) {
            String filePath = JAVA_PATH + "/data/" + pluginId + "/" + setName;
            NewFile(filePath);
            String userData = readCachedConfig(setName);
            JSONObject json = (userData == null || userData.isEmpty()) ? new JSONObject() : new JSONObject(userData);
            json.put(key, value);
            writeCachedConfig(setName, json.toString());
        }
    } catch (Exception e) {}
}

public boolean aiGetBoolean(String setName, String key, boolean defaultValue) {
    try {
        String userData = readCachedConfig(setName);
        if (userData == null || userData.isEmpty()) return defaultValue;
        JSONObject userDataJson = new JSONObject(userData);
        return userDataJson.has(key) ? userDataJson.getBoolean(key) : defaultValue;
    } catch (Exception e) { return defaultValue; }
}

public void aiPutLong(String setName, String key, long value) {
    try {
        synchronized (cfgCache) {
            String filePath = JAVA_PATH + "/data/" + pluginId + "/" + setName;
            NewFile(filePath);
            String userData = readCachedConfig(setName);
            JSONObject json = (userData == null || userData.isEmpty()) ? new JSONObject() : new JSONObject(userData);
            json.put(key, value);
            writeCachedConfig(setName, json.toString());
        }
    } catch (Exception e) {}
}

public long aiGetLong(String setName, String key, long defaultValue) {
    try {
        String userData = readCachedConfig(setName);
        if (userData == null || userData.isEmpty()) return defaultValue;
        JSONObject userDataJson = new JSONObject(userData);
        return userDataJson.has(key) ? userDataJson.getLong(key) : defaultValue;
    } catch (Exception e) { return defaultValue; }
}

private String readCachedConfig(String setName) {
    Object cached = cfgCache.get(setName);
    if (cached != null) return (String) cached;
    String filePath = JAVA_PATH + "/data/" + pluginId + "/" + setName;
    String data = Read(filePath);
    if (data == null) data = "";
    cfgCache.put(setName, data);
    return data;
}

private void writeCachedConfig(String setName, String data) {
    String filePath = JAVA_PATH + "/data/" + pluginId + "/" + setName;
    Write(filePath, data);
    cfgCache.put(setName, data);
}
