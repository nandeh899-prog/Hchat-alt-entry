// ============================================================
// 微信关键词自动回复插件 v1.2.30
// 适配环境：WA / HChat 框架（BeanShell / Java，Android 微信插件）
// 原生框架 API，无第三方依赖，可直接编译运行
//
// 功能：主设置弹窗(含通用/机器人/AI/点歌) / 关键词规则管理页面
//       新增关键词弹窗 / 导入导出 / 消息监听核心逻辑
//       防刷屏冷却 / 多类型消息回复 / 前后台判定 / 排除名单
// ============================================================

import android.app.Dialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.widget.Switch;
import android.widget.ScrollView;
import android.view.Gravity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import java.io.InputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;
import com.alibaba.fastjson2.JSON;

// ==================== 引擎加载 ====================
// 加载 AI 助手引擎（DeepSeek 对话）与多平台点歌引擎（六平台+API替换）
// 引擎代码分别位于 ai_engine.java / diange_engine.java
loadJava("ai_engine.java");
loadJava("diange_engine.java");

// ==================== 配置键 ====================
String KEY_LOG_ENABLE = "kr_log_enable";               // 日志输出总开关(控制kr_selflog.txt写入,默认关)
String KEY_MASTER = "kr_master";                 // 自动回复总开关
String KEY_BG_ONLY = "kr_bg_only";               // 退出微信界面才自动回复(后台)
String KEY_NONFRIEND = "kr_non_friend";          // 非好友自动回复
String KEY_SHOW_TIP = "kr_show_tip";             // 显示自动回复状态提示
String KEY_EXCLUDE_LIST = "kr_exclude_list";     // 排除名单(JSON数组,旧版保留用于迁移)
String KEY_WL_MODE = "kr_wl_mode";               // 权限控制模式: include仅生效/exclude仅排除
String KEY_WL_GROUPS = "kr_wl_groups";           // 群聊白名单(逗号分隔)
String KEY_WL_FRIENDS = "kr_wl_friends";         // 好友白名单(逗号分隔)
String KEY_PC_CANCEL = "kr_pc_cancel";           // 电脑端回复时取消自动回复
String KEY_MAX_DAILY = "kr_max_daily";           // 全局最大回复次数(0=不限)
String KEY_MAX_ENABLE = "kr_max_enable";         // 全局最大回复次数开关
String KEY_GROUP_AT_ONLY = "kr_group_at_only";   // 群聊仅被@时回复
String KEY_AUTO_AT = "kr_auto_at";               // 自动@回复对象
String KEY_TIME_ENABLE = "kr_time_enable";       // 定时时间段回复开关
String KEY_TIME_RANGE = "kr_time_range";         // 定时时间段 "HH:mm-HH:mm"
String KEY_DELAY_ENABLE = "kr_delay_enable";     // 随机延迟回复开关
String KEY_DELAY_RANGE = "kr_delay_range";       // 随机延迟区间 "min-max"毫秒
String KEY_SIGN_ENABLE = "kr_sign_enable";       // 自动回复签名开关
String KEY_SIGN = "kr_sign";                     // 签名文本
String KEY_LAST_LOCAL_DIR = "kr_last_local_dir"; // 本地文件选择器上次目录(下次优先打开)
String KEY_BOT_ENABLE = "kr_bot_enable";         // 聊天机器人基础开关
String KEY_MUSIC_ENABLE = "kr_music_enable";     // 点歌机器人开关
String KEY_AI_ENABLE = "kr_ai_enable";           // ai消息自动回复开关
String KEY_RULES = "kr_rules";                   // 关键词规则JSON
String KEY_RULES_MASTER = "kr_rules_master";     // 关键词页面独立总开关
String KEY_DAILY_CNT = "kr_daily_";              // 每日回复计数前缀

// ==================== 回复类型表 ====================
String[][] REPLY_TYPES = {
    {"text", "文字回复"},
    {"localAudio", "本地音频回复"},
    {"image1", "本地图片回复"},
    {"video", "本地视频回复"},
    {"gif", "GIF动态图回复"},
    {"favorite", "微信收藏回复"},
    {"groupCard", "邀请加入群聊"},
    {"card", "联系人名片回复"},
    {"file", "本地文件回复"},
    {"netText", "网络文本回复"},
    {"netImage", "网络图片回复"},
    {"netGif", "网络GIF回复"},
    {"netVideo", "网络视频回复"},
    {"netAudio", "网络音频回复"}
};

// ==================== 全局状态 ====================
boolean krLoaded = false;
Handler scheduleHandler;
Object plusMenuHandle;
long ruleSeq = 0;                                // 规则id自增
Map<String, Long> coolMap = java.util.Collections.synchronizedMap(new HashMap<String, Long>());   // 规则冷却(key=规则id,线程安全Map防并发扩容竞态)
List<com.alibaba.fastjson2.JSONObject> rulesCache = null;                             // 规则列表缓存
long friendCacheTs = 0;
Set<String> friendCache = null;
android.media.MediaPlayer mpPlayer = null;        // 本地音频试听播放器
String mpPlayingPath = "";                        // 当前试听文件路径
String mpPlayingSrc = "";                          // 当前试听源文件路径(用于再次点击停止)
int FILE_PICK_REQ = 9528;                          // 系统文件管理器选择请求码
java.util.function.Consumer filePickCallback = null;   // 系统文件管理器选择回调
String pendingPickType = "";                       // 待选择文件的回复类型
boolean filePickHookInstalled = false;             // onActivityResult Hook 安装标志
Object filePickHookHandle = null;                  // onActivityResult Hook 句柄
long lastFavCacheClean = 0L;                       // 插件 cache/ 目录上次清理时刻
java.util.concurrent.ExecutorService thumbPoolField = null;   // 缩略图/GIF下载线程池
java.util.concurrent.atomic.AtomicBoolean audioBusy = new java.util.concurrent.atomic.AtomicBoolean(false);   // 媒体转码互斥：任意时刻仅一个音频转码+发送任务，避免并发大转码内存叠加引发微信闪退
java.util.concurrent.ConcurrentHashMap dlUrlCache = new java.util.concurrent.ConcurrentHashMap();    // 网络下载URL去重缓存(url->[path,下载时刻]) 60s内同URL复用避免高频重复下载
Object replyLock = new Object();                                                                   // 关键词回复发送串行锁：任意时刻仅一个规则回复在发送，防同词多规则/多消息并发发送撞微信崩溃
java.util.concurrent.atomic.AtomicInteger pendingReplies = new java.util.concurrent.atomic.AtomicInteger(0);  // 排队/执行中的回复线程计数
int MAX_PENDING_REPLIES = 20;                                                                       // 回复线程并发上限，洪泛时丢弃多余触发避免线程爆炸
long lastPluginCacheClean = 0L;                        // Hchat/Cache 插件临时文件上次清理时刻(节流用)
boolean favTextDiagDone = false;                       // 收藏文字正文来源诊断只输出一次
boolean favDataHookInstalled = false;             // 收藏hook安装标志
boolean favDiagLogged = false;                    // 收藏运行期诊断只输出一次
java.util.Set favGetFailLog = new java.util.HashSet();  // 收藏get失败的lid去重，避免刷屏
java.lang.reflect.Method favGetMethodCache = null;      // 收藏get已命中的原生方法缓存
Object favStorageCache = null;                          // 收藏storage实例缓存
boolean favGetHitLogged = false;                        // 收藏get命中方法日志只输出一次
boolean favDeepDiagDone = false;                        // 收藏深度诊断（路径扫描）只执行一次
Object favFavoriteDirCache = null;                      // 微信收藏文件根目录缓存
boolean favXmlDiagDone = false;                         // 收藏XML元数据解析诊断只输出一次
Object favMediaIndexCache = null;                       // 收藏媒体文件名(dataId)->路径 索引缓存，避免每行都全目录扫描
java.util.Map favItemPathsCache = new java.util.HashMap();  // favItemPaths结果缓存(key=lid*10+type)，避免重复反射
java.util.List favListCache = null;                     // 收藏列表内存缓存，再次打开面板秒开
long favListCacheAt = 0L;                               // 收藏列表缓存时间戳
java.util.List favHookItems = new java.util.ArrayList();      // 收藏列表hook缓存
long draftLocalId = 0;                            // 当前选中收藏localId
String draftLocalIdLabel = "";                    // 当前选中收藏标签
String draftPickId = null;                        // 文件选择回调携带id
String draftPickName = null;                      // 文件选择回调携带名称

// ==================== 工具函数 ====================
int dp(int d) {
    if (hostContext == null) return d * 3;
    return (int) (d * hostContext.getResources().getDisplayMetrics().density + 0.5f);
}

int c(String hex) {
    try { return Color.parseColor("#" + hex); } catch (Throwable e) { return Color.parseColor("#4C9AFF"); }
}

TextView T(Context ctx, String text, int size, int color, boolean bold) {
    TextView tv = new TextView(ctx);
    tv.setText(text);
    tv.setTextSize(size);
    tv.setTextColor(color);
    if (bold) tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    return tv;
}

View SP(Context ctx, int h) {
    View v = new View(ctx);
    v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(h)));
    return v;
}

void safeDismiss(Dialog dg) {
    try { if (dg != null && dg.isShowing()) dg.dismiss(); } catch (Throwable e) {}
}

int[] screenSize(android.app.Activity act) {
    int[] out = {0, 0};
    try {
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        android.view.WindowManager wm = act.getWindowManager();
        if (wm != null) {
            android.view.Display d = wm.getDefaultDisplay();
            if (d != null) d.getMetrics(dm);
            if (dm.widthPixels > 0) {
                out[0] = dm.widthPixels;
                out[1] = dm.heightPixels;
            }
        }
    } catch (Throwable e) {}
    return out;
}

android.app.Activity uiAct() {
    try { return getTopActivity(); } catch (Throwable e) { return null; }
}

GradientDrawable roundedBg(int radiusDp, int color) {
    GradientDrawable gd = new GradientDrawable();
    gd.setColor(color);
    gd.setCornerRadius(dp(radiusDp));
    return gd;
}

void styleDialog(Dialog dlg) {
    try { dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); } catch (Throwable e) {}
    try { if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000)); } catch (Throwable e) {}
}

TextView dialogTitle(String text) {
    TextView tv = new TextView(hostContext);
    tv.setText(text);
    tv.setTextSize(16);
    tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    tv.setTextColor(c("1F1F1F"));
    return tv;
}

// 宿主框架 log() 的门控包装: 日志输出开关(默认关)关闭时不产生 log.txt 输出
void logIf(String msg) {
    try {
        if (!getBoolean(KEY_LOG_ENABLE, false)) return;
        log(msg);
    } catch (Throwable e) {}
}

void selfLog(String msg) {
    try {
        if (!getBoolean(KEY_LOG_ENABLE, false)) return;
        if (pluginDir == null || pluginDir.isEmpty()) return;
        java.io.File dir = new java.io.File(pluginDir);
        if (!dir.exists()) dir.mkdirs();
        java.io.File f = new java.io.File(pluginDir + "/kr_selflog.txt");
        if (f.length() > 1024L * 1024L) {
            java.io.File old = new java.io.File(pluginDir + "/kr_selflog.old.txt");
            try { if (old.exists()) old.delete(); } catch (Throwable e) {}
            try { f.renameTo(old); } catch (Throwable e) {}
        }
        java.io.FileWriter fw = new java.io.FileWriter(f, true);
        String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new java.util.Date());
        fw.write(ts + " " + msg + "\n");
        fw.close();
    } catch (Throwable e) {
        try { logIf("[kr] " + msg); } catch (Throwable e2) {}
    }
}

// 同步GET请求(子线程调用)
String httpGet(String urlStr, long timeoutMs) {
    String current = urlStr;
    for (int redirect = 0; redirect <= 5; redirect++) {
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(current);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout((int) timeoutMs);
            conn.setReadTimeout((int) timeoutMs);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.connect();
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                if (loc == null || loc.isEmpty()) return null;
                current = new URL(url, loc).toString();
                continue;
            }
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (in == null) return null;
            reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            return sb.toString();
        } catch (Throwable e) {
            selfLog("httpGet异常:" + e.getMessage());
            return null;
        } finally {
            try { if (reader != null) reader.close(); } catch (Throwable e) {}
            if (conn != null) { try { conn.disconnect(); } catch (Throwable e) {} }
        }
    }
    return null;
}

// 同步下载文件(子线程调用)
String downloadFile(String urlStr, String savePath, long timeoutMs) {
    String current = urlStr;
    for (int redirect = 0; redirect <= 5; redirect++) {
        HttpURLConnection conn = null;
        InputStream in = null;
        FileOutputStream fos = null;
        try {
            URL url = new URL(current);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout((int) timeoutMs);
            conn.setReadTimeout((int) timeoutMs);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; SM-G981B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.120 Mobile Safari/537.36");
            conn.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
            conn.connect();
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                if (loc == null || loc.isEmpty()) return null;
                current = new URL(url, loc).toString();
                continue;
            }
            if (code >= 400) {
                String emsg = "";
                try {
                    InputStream es = conn.getErrorStream();
                    if (es != null) {
                        byte[] eb = new byte[256];
                        int en = es.read(eb);
                        if (en > 0) emsg = new String(eb, 0, en, "UTF-8").replace('\n', ' ').replace('\r', ' ');
                        try { es.close(); } catch (Throwable e2) {}
                    }
                } catch (Throwable e2) {}
                selfLog("downloadFile HTTP错误 code=" + code + " url=" + current + " body=" + (emsg.length() > 120 ? emsg.substring(0, 120) : emsg));
                return null;
            }
            in = conn.getInputStream();
            if (in == null) return null;
            java.io.File pf = new java.io.File(savePath);
            java.io.File pdir = pf.getParentFile();
            if (pdir != null && !pdir.exists()) pdir.mkdirs();
            fos = new FileOutputStream(pf);
            byte[] buf = new byte[8192];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                total += n;
                if (total > 100L * 1024 * 1024) {
                    selfLog("downloadFile 超过100MB上限 中止 url=" + urlStr);
                    try { fos.close(); } catch (Throwable e2) {}
                    fos = null;
                    try { pf.delete(); } catch (Throwable e2) {}
                    return null;
                }
            }
            fos.flush();
            if (total <= 0) {
                selfLog("downloadFile 空响应(0字节) code=" + code + " url=" + current);
                try { fos.close(); } catch (Throwable e2) {}
                fos = null;
                try { pf.delete(); } catch (Throwable e2) {}
                return null;
            }
            return savePath;
        } catch (Throwable e) {
            selfLog("downloadFile异常:" + e.getMessage() + " url=" + urlStr);
            try { java.io.File df = new java.io.File(savePath); if (df.exists()) df.delete(); } catch (Throwable e2) {}
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable e) {}
            try { if (fos != null) fos.close(); } catch (Throwable e) {}
            if (conn != null) { try { conn.disconnect(); } catch (Throwable e) {} }
        }
    }
    return null;
}

String extForType(String type) {
    if ("localAudio".equals(type)) return "mp3,wav,amr,m4a,aac,silk,mp4,ogg,flac,opus,wma,pcm,3gp,aiff,ape";
    if ("image1".equals(type)) return "jpg,jpeg,png,gif,bmp,webp";
    if ("gif".equals(type)) return "gif";
    if ("video".equals(type)) return "mp4,mov,avi,mkv,3gp,wmv";
    if ("file".equals(type)) return "";
    return "";
}

boolean matchExt(String type, String name) {
    String exts = extForType(type);
    if (exts.isEmpty()) return true;
    String n = name == null ? "" : name.toLowerCase();
    String[] arr = exts.split(",");
    for (int i = 0; i < arr.length; i++) {
        if (n.endsWith("." + arr[i])) return true;
    }
    return false;
}

// ==================== 主入口 ====================
void onLoad() {
    selfLog("onLoad 进入");
    selfLog("版本标识: 关键词回复 v1.2.30");
    try {
        scheduleHandler = new Handler(Looper.getMainLooper());
        longPressHandler = new Handler(Looper.getMainLooper());
        longPressCheck = new Runnable() {
            public void run() { longPressedThisTouch = true; }
        };
        longPressPopup = new Runnable() {
            public void run() {
                try { showRuleActions(longPressPendingId); } catch (Throwable e) { selfLog("延迟弹窗异常:" + e); }
            }
        };
        loadRules();
        migrateOldExclude();
        krLoaded = true;
        selfLog("onLoad 完成, 规则数=" + (rulesCache == null ? 0 : rulesCache.size()));
    } catch (Throwable e) {
        selfLog("onLoad异常:" + e.getMessage());
    }
    try {
        lastFavCacheClean = System.currentTimeMillis();
        cleanFavCache(lastFavCacheClean);
        selfLog("插件缓存目录已清理");
    } catch (Throwable e) {
        selfLog("插件缓存清理异常:" + e.getMessage());
    }
    try {
        installFavoriteDataHook();
        selfLog("收藏数据hook初始化完成");
    } catch (Throwable e) {
        selfLog("收藏数据hook异常:" + e.getMessage());
    }
    try {
        aiOnLoad();
        selfLog("AI引擎初始化完成");
    } catch (Throwable e) {
        selfLog("aiOnLoad异常:" + e.getMessage());
    }
    // 内置功能由模块设置入口管理。
}

// 注册微信 + 号菜单入口（参考定时任务插件）
void registerPlusMenu() {
    try {
        if (plusMenuHandle != null) {
            try { removeMenu(plusMenuHandle); } catch (Throwable e) {}
            plusMenuHandle = null;
        }
        boolean main = true;
        try { main = isMainProcess(); } catch (Throwable e) { main = true; }
        if (!main) return;
        plusMenuHandle = registerPlusMenu("关键词回复", "icons/关键词回复.png", true, new java.util.function.Consumer() {
            public void accept(Object activity) {
                try {
                    if (scheduleHandler == null) scheduleHandler = new Handler(Looper.getMainLooper());
                    scheduleHandler.post(new Runnable() {
                        public void run() { openSettings(); }
                    });
                } catch (Throwable e) {
                    logIf("加号菜单打开面板异常:" + e.getMessage());
                }
            }
        });
        logIf("加号菜单已注册: " + (plusMenuHandle != null));
    } catch (Throwable e) {
        logIf("registerPlusMenu异常:" + e.getMessage());
    }
}

void onUnload() {
    krLoaded = false;
    try { if (scheduleHandler != null) scheduleHandler.removeCallbacksAndMessages(null); } catch (Throwable e) {}
    selfLog("onUnload 进入");
    try {
        try { removeMenu(plusMenuHandle); } catch (Throwable e) {}
        plusMenuHandle = null;
        if (filePickHookHandle != null) { try { unhook(filePickHookHandle); } catch (Throwable e) {} filePickHookHandle = null; filePickHookInstalled = false; }
        aiOnUnLoad();
        selfLog("AI引擎已卸载");
    } catch (Throwable e) {
        selfLog("aiOnUnLoad异常:" + e.getMessage());
    }
}

// 发送按钮点击拦截（转发点歌引擎处理点歌指令）
boolean onClickSendBtn(String text) {
    try {
        if (text != null) {
            String cmd = text.trim();
            if (cmd.equals("/关键词设置") || cmd.equals("关键词设置")) {
                openSettings();
                return true;
            }
        }
        String tt = getTargetTalker();
        boolean g = tt != null && tt.endsWith("@chatroom");
        if (!permissionOk(tt, g)) return false;
        if (text != null && dgOnClickSendBtn(text)) return true;
    } catch (Throwable e) {
        selfLog("onClickSendBtn异常:" + e.getMessage());
    }
    return false;
}

// 插件设置图标入口
void openSettings() {
    try {
        final android.app.Activity act = uiAct();
        if (act == null) {
            toast("当前无可用窗口");
            return;
        }
        if (scheduleHandler != null) {
            scheduleHandler.post(new Runnable() {
                public void run() {
                    showMainDialog();
                }
            });
        } else {
            showMainDialog();
        }
    } catch (Throwable e) {
        logIf("openSettings异常:" + e.getMessage());
    }
}

// ==================== 主设置弹窗 ====================
Dialog mainDlg = null;
EditText arKw = null;
EditText arContent = null;
EditText arCool = null;
Switch arFull = null;
Switch arCoolSw = null;
Switch arEnSw = null;
Object arEdit = null;
Dialog arDlg = null;
List<com.alibaba.fastjson2.JSONObject> draftContents = new ArrayList<com.alibaba.fastjson2.JSONObject>();   // 规则内容草稿
int draftCurContent = 0;                                                                            // 当前编辑内容下标
com.alibaba.fastjson2.JSONObject ceItem = null;                                                     // 单条内容编辑对象
String ceType = "text";                                                                             // 单条内容编辑类型
String ceDraftContent = null;                                                                       // 单条内容编辑草稿
String[] ceCurType = {"text"};                                                                      // 单条内容编辑类型引用
Handler longPressHandler = null;
Runnable longPressCheck = null;
Runnable longPressPopup = null;
boolean longPressedThisTouch = false;
long touchDownRuleId = -1;
long longPressPendingId = -1;
float touchDownX = 0;
float touchDownY = 0;
void showMainDialog() {
    try {
        if (mainDlg != null && mainDlg.isShowing()) { safeDismiss(mainDlg); return; }
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        mainDlg = dlg;

        final LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("关键词自动回复"));
        TextView tvAuthor = T(hostContext, "v1.2.30 · 作者：难得糊涂 คิดถึง", 11, c("999999"), false);
        tvAuthor.setGravity(Gravity.CENTER);
        root.addView(tvAuthor);
        root.addView(SP(hostContext, 4));

        // ---------- 基础项 ----------
        final Switch swMaster = new Switch(hostContext);
        swMaster.setChecked(getBoolean(KEY_MASTER, false));
        root.addView(swRow("自动回复总开关", "全局启停所有功能（已合并原总开启开关）", swMaster));

        final Switch swBg = new Switch(hostContext);
        swBg.setChecked(getBoolean(KEY_BG_ONLY, false));
        root.addView(swRow("退出微信界面才自动回复(后台)", "仅微信后台运行触发回复，前台聊天不触发", swBg));

        final Switch swNonFriend = new Switch(hostContext);
        swNonFriend.setChecked(getBoolean(KEY_NONFRIEND, false));
        root.addView(swRow("非好友自动回复", "控制陌生人私聊消息是否触发关键词回复", swNonFriend));

        final Switch swTip = new Switch(hostContext);
        swTip.setChecked(getBoolean(KEY_SHOW_TIP, false));
        root.addView(swRow("显示自动回复状态提示", "触发回复时弹出提示", swTip));

        final Switch swPc = new Switch(hostContext);
        swPc.setChecked(getBoolean(KEY_PC_CANCEL, false));
        root.addView(swRow("电脑端回复时取消自动回复", "检测到消息来自电脑端时不回复", swPc));

        final Switch swMax = new Switch(hostContext);
        swMax.setChecked(getBoolean(KEY_MAX_ENABLE, false));
        root.addView(swRow("全局最大回复次数", "开启后按下方数字限制每日回复次数", swMax));
        final EditText etMax = new EditText(hostContext);
        etMax.setHint("全局最大回复次数(0=不限)");
        etMax.setText(String.valueOf(getInt(KEY_MAX_DAILY, 0)));
        etMax.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        root.addView(etMax);

        final Switch swAtOnly = new Switch(hostContext);
        swAtOnly.setChecked(getBoolean(KEY_GROUP_AT_ONLY, false));
        root.addView(swRow("群聊仅被@时回复", "开启后群消息只响应@我的消息", swAtOnly));

        final Switch swAutoAt = new Switch(hostContext);
        swAutoAt.setChecked(getBoolean(KEY_AUTO_AT, false));
        root.addView(swRow("自动@回复对象", "群聊回复时自动@触发者", swAutoAt));

        final Switch swTime = new Switch(hostContext);
        swTime.setChecked(getBoolean(KEY_TIME_ENABLE, false));
        root.addView(swRow("定时时间段回复", "仅指定时间段内回复", swTime));
        final EditText etTime = new EditText(hostContext);
        etTime.setHint("时间段 如 22:00-07:00");
        etTime.setText(getString(KEY_TIME_RANGE, ""));
        root.addView(etTime);

        final Switch swDelay = new Switch(hostContext);
        swDelay.setChecked(getBoolean(KEY_DELAY_ENABLE, false));
        root.addView(swRow("随机延迟回复", "模拟真人打字延迟", swDelay));
        final EditText etDelay = new EditText(hostContext);
        etDelay.setHint("随机延迟毫秒区间 如 1000-3000");
        etDelay.setText(getString(KEY_DELAY_RANGE, ""));
        root.addView(etDelay);

        final Switch swSign = new Switch(hostContext);
        swSign.setChecked(getBoolean(KEY_SIGN_ENABLE, false));
        root.addView(swRow("自动回复签名", "文本回复末尾自动拼接签名", swSign));
        final EditText etSign = new EditText(hostContext);
        etSign.setHint("签名文本");
        etSign.setText(getString(KEY_SIGN, ""));
        root.addView(etSign);

        // ---------- 机器人 / AI 分区 ----------
        root.addView(SP(hostContext, 6));
        root.addView(T(hostContext, "—— 机器人 / AI ——", 13, c("666666"), true));

        final Switch swBot = new Switch(hostContext);
        swBot.setChecked(getBoolean(KEY_BOT_ENABLE, false));
        root.addView(swRow("聊天机器人基础开关", "机器人功能总开关", swBot));

        final Button btnAi = new Button(hostContext);
        btnAi.setText("AI助手设置");
        root.addView(btnAi);

        // ---------- 点歌分区 ----------
        root.addView(SP(hostContext, 6));
        root.addView(T(hostContext, "—— 点歌 ——", 13, c("666666"), true));

        final Switch swMusic = new Switch(hostContext);
        swMusic.setChecked(getBoolean(KEY_MUSIC_ENABLE, false));
        root.addView(swRow("点歌机器人开关", "消息含点歌关键词时自动回复", swMusic));

        final Button btnDg = new Button(hostContext);
        btnDg.setText("点歌设置");
        root.addView(btnDg);

        // ---------- AI 兜底 ----------
        root.addView(SP(hostContext, 6));
        root.addView(T(hostContext, "—— AI 消息自动回复 ——", 13, c("666666"), true));

        final Switch swAi = new Switch(hostContext);
        swAi.setChecked(getBoolean(KEY_AI_ENABLE, false));
        root.addView(swRow("AI消息自动回复", "未命中关键词的消息走AI对话回复", swAi));

        // ---------- 工具按钮 ----------
        root.addView(SP(hostContext, 6));
        Button btnExclude = new Button(hostContext);
        btnExclude.setText("权限控制");
        root.addView(btnExclude);
        Button btnRules = new Button(hostContext);
        btnRules.setText("关键词规则管理");
        root.addView(btnRules);

        // ---------- 日志管理(位于关键词规则管理下方) ----------
        root.addView(SP(hostContext, 6));
        root.addView(T(hostContext, "—— 日志 ——", 13, c("666666"), true));
        final Switch swLog = new Switch(hostContext);
        swLog.setChecked(getBoolean(KEY_LOG_ENABLE, false));
        root.addView(swRow("日志输出", "插件与框架日志写入 kr_selflog.txt / log.txt（排查问题开、平时关）", swLog));
        Button btnCleanLog = new Button(hostContext);
        btnCleanLog.setText("清理日志文件");
        root.addView(btnCleanLog);

        int[] ss = screenSize(act);
        int ph = ss[1] > 0 ? (int) (ss[1] * 0.8) : dp(560);
        final ScrollView sv = new ScrollView(hostContext);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, ph));
        sv.addView(root);

        LinearLayout btnRow = new LinearLayout(hostContext);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnSave = new Button(hostContext);
        btnSave.setText("保存");
        Button btnClose = new Button(hostContext);
        btnClose.setText("关闭");
        btnRow.addView(btnSave, new LinearLayout.LayoutParams(0, -2, 1));
        btnRow.addView(btnClose, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout outer = new LinearLayout(hostContext);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(12), dp(8), dp(12), dp(8));
        outer.setBackgroundDrawable(roundedBg(32, -1));
        outer.addView(sv);
        outer.addView(SP(hostContext, 6));
        outer.addView(btnRow);
        dlg.setContentView(outer);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);

        // ---------- 开关实时保存 ----------
        swLog.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                putBoolean(KEY_LOG_ENABLE, on);
                if (on) selfLog("日志输出开关已开启");
            }
        });
        swMaster.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_MASTER, on); }
        });
        swBg.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_BG_ONLY, on); }
        });
        swNonFriend.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_NONFRIEND, on); }
        });
        swTip.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_SHOW_TIP, on); }
        });
        swPc.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_PC_CANCEL, on); }
        });
        swMax.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_MAX_ENABLE, on); }
        });
        swAtOnly.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_GROUP_AT_ONLY, on); }
        });
        swAutoAt.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_AUTO_AT, on); }
        });
        swTime.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_TIME_ENABLE, on); }
        });
        swDelay.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_DELAY_ENABLE, on); }
        });
        swSign.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_SIGN_ENABLE, on); }
        });
        swBot.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_BOT_ENABLE, on); }
        });
        swMusic.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_MUSIC_ENABLE, on); }
        });
        swAi.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_AI_ENABLE, on); }
        });

        // ---------- 按钮 ----------
        btnExclude.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showPermissionDialog(); }
        });
        btnRules.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.hide();
                showRulesDialog(new Runnable() {
                    public void run() {
                        try { dlg.show(); } catch (Throwable e) { }
                    }
                });
            }
        });
        btnAi.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.hide();
                aiOpenSettings(new Runnable() {
                    public void run() {
                        try { dlg.show(); } catch (Throwable e) { }
                    }
                });
            }
        });
        btnDg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.hide();
                dgOpenSettings(new Runnable() {
                    public void run() {
                        try { dlg.show(); } catch (Throwable e) { }
                    }
                });
            }
        });
        btnCleanLog.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { clearLogFiles(); }
        });
        final EditText[] ets = {etMax, etTime, etDelay, etSign};
        btnSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { saveMainInputs(ets); }
        });
        btnClose.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(dlg); }
        });
        dlg.show();
    } catch (Throwable e) {
        logIf("showMainDialog异常:" + e.getMessage());
    }
}

// 一键清理插件日志文件: 插件目录的 kr_selflog.txt(.old) 与 Hchat/Cache 的宿主日志 log.txt, 不依赖日志开关状态
void clearLogFiles() {
    try {
        int n = 0;
        String[] dirs = {pluginDir, cacheDir};
        String[] names = {"kr_selflog.txt", "kr_selflog.old.txt", "log.txt"};
        java.util.HashSet done = new java.util.HashSet();
        for (int i = 0; i < dirs.length; i++) {
            String dir = dirs[i];
            if (dir == null || dir.isEmpty()) continue;
            if (!done.add(dir)) continue;
            for (int j = 0; j < names.length; j++) {
                java.io.File f = new java.io.File(dir + "/" + names[j]);
                if (f.exists()) {
                    try { if (f.delete()) n++; } catch (Throwable e) {}
                }
            }
        }
        toast(n > 0 ? ("已清理 " + n + " 个日志文件") : "日志文件已清理");
    } catch (Throwable e) {
        toast("清理日志异常:" + e.getMessage());
    }
}

void saveMainInputs(EditText[] ets) {
    try {
        try { putInt(KEY_MAX_DAILY, Integer.parseInt(ets[0].getText().toString().trim())); } catch (Throwable e) {}
        putString(KEY_TIME_RANGE, ets[1].getText().toString().trim());
        putString(KEY_DELAY_RANGE, ets[2].getText().toString().trim());
        putString(KEY_SIGN, ets[3].getText().toString().trim());
        toast("设置已保存");
    } catch (Throwable e) {
        logIf("saveMainInputs异常:" + e.getMessage());
        toast("保存失败:" + e.getMessage());
    }
}

View swRow(String title, String sub, Switch sw) {
    LinearLayout row = new LinearLayout(hostContext);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(2), dp(4), dp(2), dp(4));
    LinearLayout txt = new LinearLayout(hostContext);
    txt.setOrientation(LinearLayout.VERTICAL);
    txt.addView(T(hostContext, title, 14, c("333333"), false));
    if (sub != null && !sub.isEmpty()) {
        txt.addView(T(hostContext, sub, 11, c("999999"), false));
    }
    row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
    row.addView(sw);
    return row;
}

// ==================== 权限控制数据(迁移兼容) ====================
// ==================== 权限控制管理 ====================

void showPermissionDialog() {
    try {
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("权限控制"));
        root.addView(SP(hostContext, 4));
        root.addView(T(hostContext, "仅生效：仅名单内群聊/好友可触发本插件", 12, c("666666"), false));
        root.addView(T(hostContext, "仅排除：名单内群聊/好友不触发，其余全部生效", 12, c("666666"), false));
        root.addView(SP(hostContext, 6));

        final android.widget.RadioButton rbIn = new android.widget.RadioButton(hostContext);
        rbIn.setText("仅生效");
        rbIn.setTextSize(14);
        final android.widget.RadioButton rbEx = new android.widget.RadioButton(hostContext);
        rbEx.setText("仅排除");
        rbEx.setTextSize(14);
        final android.widget.RadioGroup rg = new android.widget.RadioGroup(hostContext);
        rg.setOrientation(android.widget.RadioGroup.HORIZONTAL);
        rg.addView(rbIn);
        rg.addView(rbEx);
        if ("include".equals(wlMode())) rbIn.setChecked(true); else rbEx.setChecked(true);
        rg.setOnCheckedChangeListener(new android.widget.RadioGroup.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.RadioGroup g, int checkedId) {
                putString(KEY_WL_MODE, rbIn.isChecked() ? "include" : "exclude");
                refreshPermInfo.run();
            }
        });
        root.addView(rg);
        root.addView(SP(hostContext, 8));

        final TextView tvInfo = T(hostContext, "", 13, c("333333"), false);
        root.addView(tvInfo);
        final Runnable refreshPermInfo = new Runnable() {
            public void run() {
                try {
                    tvInfo.setText("模式: " + ("include".equals(wlMode()) ? "仅生效" : "仅排除") + " | 群聊白名单 " + wlList(KEY_WL_GROUPS).size() + " 项 | 好友白名单 " + wlList(KEY_WL_FRIENDS).size() + " 项");
                } catch (Throwable e) { }
            }
        };
        refreshPermInfo.run();

        final Button btnGroups = new Button(hostContext);
        btnGroups.setText("群聊白名单 (" + wlList(KEY_WL_GROUPS).size() + ")");
        btnGroups.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.hide();
                showWlPicker("选择群聊白名单", true, KEY_WL_GROUPS, new Runnable() {
                    public void run() {
                        refreshPermInfo.run();
                        btnGroups.setText("群聊白名单 (" + wlList(KEY_WL_GROUPS).size() + ")");
                        btnFriends.setText("好友白名单 (" + wlList(KEY_WL_FRIENDS).size() + ")");
                        try { dlg.show(); } catch (Throwable e) { }
                    }
                });
            }
        });
        root.addView(btnGroups);

        final Button btnFriends = new Button(hostContext);
        btnFriends.setText("好友白名单 (" + wlList(KEY_WL_FRIENDS).size() + ")");
        btnFriends.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.hide();
                showWlPicker("选择好友白名单", false, KEY_WL_FRIENDS, new Runnable() {
                    public void run() {
                        refreshPermInfo.run();
                        btnGroups.setText("群聊白名单 (" + wlList(KEY_WL_GROUPS).size() + ")");
                        btnFriends.setText("好友白名单 (" + wlList(KEY_WL_FRIENDS).size() + ")");
                        try { dlg.show(); } catch (Throwable e) { }
                    }
                });
            }
        });
        root.addView(btnFriends);

        Button btnClearG = new Button(hostContext);
        btnClearG.setText("清空群聊白名单");
        btnClearG.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                putString(KEY_WL_GROUPS, "");
                toast("已清空群聊白名单");
                refreshPermInfo.run();
                btnGroups.setText("群聊白名单 (0)");
            }
        });
        root.addView(btnClearG);

        Button btnClearF = new Button(hostContext);
        btnClearF.setText("清空好友白名单");
        btnClearF.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                putString(KEY_WL_FRIENDS, "");
                toast("已清空好友白名单");
                refreshPermInfo.run();
                btnFriends.setText("好友白名单 (0)");
            }
        });
        root.addView(btnClearF);

        Button btnClose = new Button(hostContext);
        btnClose.setText("完成");
        btnClose.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(dlg); }
        });
        root.addView(btnClose);
        dlg.setContentView(root);
        int[] ss = screenSize(act);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);

        new Thread(new Runnable() {
            public void run() {
                try {
                    List<String> validIds = new ArrayList<String>();
                    try {
                        Object gl = getGroupList();
                        if (gl != null) {
                            for (Object obj : (List) gl) {
                                try {
                                    String gid = resolveGroupWxid(obj);
                                    if (gid == null || gid.isEmpty()) continue;
                                    String cnt = resolveGroupCount(obj);
                                    if (cnt != null && !cnt.isEmpty()) {
                                        String num = cnt.replace("人", "").trim();
                                        try {
                                            if (Long.parseLong(num) <= 0) continue;
                                        } catch (Throwable e) { }
                                    }
                                    validIds.add(gid);
                                } catch (Throwable e) { }
                            }
                        }
                    } catch (Throwable e) { }
                    if (validIds.isEmpty()) return;
                    List<String> cur = wlList(KEY_WL_GROUPS);
                    List<String> keep = new ArrayList<String>();
                    for (int i = 0; i < cur.size(); i++) {
                        if (validIds.contains(cur.get(i))) keep.add(cur.get(i));
                    }
                    if (keep.size() != cur.size()) {
                        saveWlList(KEY_WL_GROUPS, keep);
                        scheduleHandler.post(new Runnable() {
                            public void run() {
                                try { refreshPermInfo.run(); } catch (Throwable e) { }
                                try { btnGroups.setText("群聊白名单 (" + wlList(KEY_WL_GROUPS).size() + ")"); } catch (Throwable e) { }
                                toast("已自动清理退出/解散的无效群聊白名单");
                            }
                        });
                    }
                } catch (Throwable e) { }
            }
        }).start();

        dlg.show();
    } catch (Throwable e) {
        logIf("showPermissionDialog异常:" + e.getMessage());
    }
}

void showWlPicker(final String title, final boolean isGroup, final String storeKey, final Runnable onDone) {
    try {
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle(title));
        root.addView(SP(hostContext, 6));

        final List<String> current = wlList(storeKey);
        final EditText etSearch = new EditText(hostContext);
        etSearch.setHint("搜索名称或ID");
        etSearch.setSingleLine(true);
        root.addView(etSearch);
        root.addView(SP(hostContext, 6));

        final TextView statsTv = T(hostContext, "共 0 个，已选 0 个", 12, c("888888"), false);
        root.addView(statsTv);
        root.addView(SP(hostContext, 4));

        final android.widget.ListView lv = new android.widget.ListView(hostContext);
        lv.setChoiceMode(android.widget.ListView.CHOICE_MODE_MULTIPLE);
        lv.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(420)));
        root.addView(lv);

        final List<String> allIds = new ArrayList<String>();
        final List<String> allNames = new ArrayList<String>();
        final List<String> curIds = new ArrayList<String>();
        final List<String> curNames = new ArrayList<String>();

        final Runnable render = new Runnable() {
            public void run() {
                String search = etSearch.getText().toString().toLowerCase();
                curIds.clear();
                curNames.clear();
                for (int i = 0; i < allIds.size(); i++) {
                    String n = allNames.get(i);
                    String id = allIds.get(i);
                    if (!search.isEmpty() && n != null && !n.toLowerCase().contains(search)
                        && !id.toLowerCase().contains(search)) continue;
                    if (current.contains(id)) { curIds.add(id); curNames.add(n); }
                }
                for (int i = 0; i < allIds.size(); i++) {
                    String n = allNames.get(i);
                    String id = allIds.get(i);
                    if (!search.isEmpty() && n != null && !n.toLowerCase().contains(search)
                        && !id.toLowerCase().contains(search)) continue;
                    if (!current.contains(id)) { curIds.add(id); curNames.add(n); }
                }
                int selCount = 0;
                for (int i = 0; i < curIds.size(); i++) {
                    if (current.contains(curIds.get(i))) selCount++;
                }
                statsTv.setText("共 " + curIds.size() + " 个，已选 " + selCount + " 个");
                lv.setAdapter(new android.widget.ArrayAdapter<String>(hostContext, android.R.layout.simple_list_item_multiple_choice, curNames));
                for (int i = 0; i < curIds.size(); i++) {
                    lv.setItemChecked(i, current.contains(curIds.get(i)));
                }
            }
        };

        etSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int cc) {}
            public void onTextChanged(CharSequence s, int a, int b, int cc) { render.run(); }
            public void afterTextChanged(android.text.Editable s) {}
        });

        lv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                if (pos < curIds.size()) {
                    String itemId = curIds.get(pos);
                    if (lv.isItemChecked(pos)) { if (!current.contains(itemId)) current.add(itemId); }
                    else current.remove(itemId);
                    render.run();
                }
            }
        });

        LinearLayout btnBar = new LinearLayout(hostContext);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        btnBar.setGravity(Gravity.CENTER);
        Button btnAll = new Button(hostContext);
        btnAll.setText("全选");
        btnAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean hasUnsel = false;
                for (int i = 0; i < curIds.size(); i++) {
                    if (!current.contains(curIds.get(i))) { hasUnsel = true; break; }
                }
                for (int i = 0; i < curIds.size(); i++) {
                    String id = curIds.get(i);
                    if (hasUnsel) { if (!current.contains(id)) current.add(id); }
                    else current.remove(id);
                }
                render.run();
            }
        });
        btnBar.addView(btnAll);
        Button btnOk = new Button(hostContext);
        btnOk.setText("保存");
        btnOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (allIds.isEmpty()) { toast("列表加载中，请稍后再保存"); return; }
                List<String> valid = new ArrayList<String>();
                for (int i = 0; i < current.size(); i++) {
                    if (allIds.contains(current.get(i))) valid.add(current.get(i));
                }
                saveWlList(storeKey, valid);
                toast("已保存 " + valid.size() + " 项");
                safeDismiss(dlg);
                if (onDone != null) { try { onDone.run(); } catch (Throwable e) { } }
            }
        });
        btnBar.addView(btnOk);
        Button btnCancel = new Button(hostContext);
        btnCancel.setText("取消");
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                safeDismiss(dlg);
                if (onDone != null) { try { onDone.run(); } catch (Throwable e) { } }
            }
        });
        btnBar.addView(btnCancel);
        root.addView(SP(hostContext, 8));
        root.addView(btnBar);

        dlg.setContentView(root);
        int[] ss = screenSize(act);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);
        dlg.show();

        new Thread(new Runnable() {
            public void run() {
                try {
                    Object pl = isGroup ? getGroupList() : getFriendList();
                    if (pl != null) {
                        for (Object obj : (List) pl) {
                            try {
                                String wxid = isGroup ? resolveGroupWxid(obj) : resolveWxid(obj);
                                if (wxid == null || wxid.isEmpty()) continue;
                                String name = resolveName(obj);
                                String remark = resolveRemark(obj);
                                if (name == null || name.isEmpty()) name = getFriendName(wxid);
                                if (name == null || name.isEmpty()) name = getFriendNickName(wxid);
                                if (remark == null || remark.isEmpty()) remark = getFriendRemarkName(wxid);
                                if (name == null || name.isEmpty()) name = remark;
                                if (name == null || name.isEmpty()) name = wxid;
                                StringBuilder sb = new StringBuilder(name);
                                StringBuilder line2 = new StringBuilder();
                                if (remark != null && !remark.isEmpty() && !remark.equals(name)) line2.append(remark);
                                if (isGroup) {
                                    String cnt = resolveGroupCount(obj);
                                    if (cnt != null && !cnt.isEmpty()) {
                                        String num = cnt.replace("人", "").trim();
                                        try {
                                            if (Long.parseLong(num) <= 0) continue;
                                        } catch (Throwable e) { }
                                        if (line2.length() > 0) line2.append(" · ").append(num);
                                        else line2.append(num);
                                    }
                                }
                                if (line2.length() > 0) sb.append("\n").append(line2.toString());
                                allIds.add(wxid);
                                allNames.add(sb.toString());
                            } catch (Throwable e) { }
                        }
                    }
                } catch (Throwable e) {
                    logIf("加载列表异常: " + e.getMessage());
                }
                scheduleHandler.post(new Runnable() {
                    public void run() { render.run(); }
                });
            }
        }).start();
    } catch (Throwable e) {
        logIf("showWlPicker异常:" + e.getMessage());
    }
}

void showCardPicker(final boolean isGroup, final String currentStr, final Runnable onDone) {
    try {
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle(isGroup ? "选择群聊（多选）" : "选择名片好友（多选）"));
        root.addView(SP(hostContext, 6));

        final List<String> current = new ArrayList<String>();
        if (currentStr != null && !currentStr.isEmpty()) {
            String[] ps = currentStr.split(";;;");
            for (int i = 0; i < ps.length; i++) {
                String p = ps[i].trim();
                if (!p.isEmpty() && !current.contains(p)) current.add(p);
            }
        }
        final EditText etSearch = new EditText(hostContext);
        etSearch.setHint("搜索名称或ID");
        etSearch.setSingleLine(true);
        root.addView(etSearch);
        root.addView(SP(hostContext, 6));

        final TextView statsTv = T(hostContext, "共 0 个，已选 0 个", 12, c("888888"), false);
        root.addView(statsTv);
        root.addView(SP(hostContext, 4));

        final android.widget.ListView lv = new android.widget.ListView(hostContext);
        lv.setChoiceMode(android.widget.ListView.CHOICE_MODE_MULTIPLE);
        lv.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(420)));
        root.addView(lv);

        final List<String> allIds = new ArrayList<String>();
        final List<String> allNames = new ArrayList<String>();

        final Runnable render = new Runnable() {
            public void run() {
                String search = etSearch.getText().toString().toLowerCase();
                final List<String> fIds = new ArrayList<String>();
                final List<String> fNames = new ArrayList<String>();
                int selCount = 0;
                for (int i = 0; i < allIds.size(); i++) {
                    String n = allNames.get(i);
                    String id = allIds.get(i);
                    if (!search.isEmpty() && n != null && !n.toLowerCase().contains(search)
                        && !id.toLowerCase().contains(search)) continue;
                    fIds.add(id);
                    fNames.add(n);
                    if (current.contains(id)) selCount++;
                }
                statsTv.setText("共 " + fIds.size() + " 个，已选 " + selCount + " 个");
                lv.setAdapter(new android.widget.ArrayAdapter<String>(hostContext, android.R.layout.simple_list_item_multiple_choice, fNames));
                for (int i = 0; i < fIds.size(); i++) {
                    lv.setItemChecked(i, current.contains(fIds.get(i)));
                }
            }
        };

        etSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int cc) {}
            public void onTextChanged(CharSequence s, int a, int b, int cc) { render.run(); }
            public void afterTextChanged(android.text.Editable s) {}
        });

        lv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                String search = etSearch.getText().toString().toLowerCase();
                List<String> fIds = new ArrayList<String>();
                for (int i = 0; i < allIds.size(); i++) {
                    String n = allNames.get(i);
                    if (!search.isEmpty() && n != null && !n.toLowerCase().contains(search)
                        && !allIds.get(i).toLowerCase().contains(search)) continue;
                    fIds.add(allIds.get(i));
                }
                if (pos < fIds.size()) {
                    String itemId = fIds.get(pos);
                    if (lv.isItemChecked(pos)) { if (!current.contains(itemId)) current.add(itemId); }
                    else current.remove(itemId);
                }
            }
        });

        LinearLayout btnBar = new LinearLayout(hostContext);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        btnBar.setGravity(Gravity.CENTER);
        Button btnAll = new Button(hostContext);
        btnAll.setText("全选");
        btnAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String search = etSearch.getText().toString().toLowerCase();
                boolean hasUnsel = false;
                for (int i = 0; i < allIds.size(); i++) {
                    String n = allNames.get(i);
                    if (!search.isEmpty() && n != null && !n.toLowerCase().contains(search)
                        && !allIds.get(i).toLowerCase().contains(search)) continue;
                    if (!current.contains(allIds.get(i))) { hasUnsel = true; break; }
                }
                for (int i = 0; i < allIds.size(); i++) {
                    String n = allNames.get(i);
                    if (!search.isEmpty() && n != null && !n.toLowerCase().contains(search)
                        && !allIds.get(i).toLowerCase().contains(search)) continue;
                    String id = allIds.get(i);
                    if (hasUnsel) { if (!current.contains(id)) current.add(id); }
                    else current.remove(id);
                }
                render.run();
            }
        });
        btnBar.addView(btnAll);
        Button btnOk = new Button(hostContext);
        btnOk.setText("确定");
        btnOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (allIds.isEmpty()) { toast("列表加载中，请稍后再选"); return; }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < current.size(); i++) {
                    if (current.get(i).isEmpty()) continue;
                    if (sb.length() > 0) sb.append(";;;");
                    sb.append(current.get(i));
                }
                draftPickedCards = sb.toString();
                safeDismiss(dlg);
                if (onDone != null) {
                    try { onDone.run(); } catch (Throwable e) { }
                }
            }
        });
        btnBar.addView(btnOk);
        Button btnCancel = new Button(hostContext);
        btnCancel.setText("取消");
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(dlg); }
        });
        btnBar.addView(btnCancel);
        root.addView(SP(hostContext, 8));
        root.addView(btnBar);

        dlg.setContentView(root);
        int[] ss = screenSize(act);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);
        dlg.show();

        new Thread(new Runnable() {
            public void run() {
                try {
                    Object pl = isGroup ? getGroupList() : getFriendList();
                    if (pl != null) {
                        for (Object obj : (List) pl) {
                            try {
                                String wxid = isGroup ? resolveGroupWxid(obj) : resolveWxid(obj);
                                if (wxid == null || wxid.isEmpty()) continue;
                                String name = resolveName(obj);
                                String remark = resolveRemark(obj);
                                if (name == null || name.isEmpty()) name = getFriendName(wxid);
                                if (name == null || name.isEmpty()) name = getFriendNickName(wxid);
                                if (remark == null || remark.isEmpty()) remark = getFriendRemarkName(wxid);
                                if (name == null || name.isEmpty()) name = remark;
                                if (name == null || name.isEmpty()) name = wxid;
                                StringBuilder sb = new StringBuilder(name);
                                StringBuilder line2 = new StringBuilder();
                                if (remark != null && !remark.isEmpty() && !remark.equals(name)) line2.append(remark);
                                if (isGroup) {
                                    String cnt = resolveGroupCount(obj);
                                    if (cnt != null && !cnt.isEmpty()) {
                                        String num = cnt.replace("人", "").trim();
                                        try {
                                            if (Long.parseLong(num) <= 0) continue;
                                        } catch (Throwable e) { }
                                        if (line2.length() > 0) line2.append(" · ").append(num);
                                        else line2.append(num);
                                    }
                                }
                                if (line2.length() > 0) sb.append("\n").append(line2.toString());
                                allIds.add(wxid);
                                allNames.add(sb.toString());
                            } catch (Throwable e) { }
                        }
                    }
                } catch (Throwable e) {
                    logIf("加载列表异常: " + e.getMessage());
                }
                scheduleHandler.post(new Runnable() {
                    public void run() { render.run(); }
                });
            }
        }).start();
    } catch (Throwable e) {
        logIf("showCardPicker异常:" + e.getMessage());
    }
}

String resolveWxid(Object obj) {
    try {
        if (obj == null) return null;
        if (obj instanceof String) return (String) obj;
        try {
            Object s = obj.getClass().getMethod("getWxid", new Class[0]).invoke(obj, new Object[0]);
            if (s != null && !s.toString().isEmpty()) return s.toString();
        } catch (Throwable e) { }
        try {
            Object s = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"wxid"});
            if (s != null && !s.toString().isEmpty()) return s.toString();
        } catch (Throwable e) { }
        try {
            Object s = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"userName"});
            if (s != null && !s.toString().isEmpty()) return s.toString();
        } catch (Throwable e) { }
        try {
            Object u = obj.getClass().getMethod("getUin", new Class[0]).invoke(obj, new Object[0]);
            if (u != null && !u.toString().isEmpty()) return u.toString();
        } catch (Throwable e) { }
        try {
            Object r = obj.getClass().getMethod("getRoomId", new Class[0]).invoke(obj, new Object[0]);
            if (r != null && !r.toString().isEmpty()) return r.toString();
        } catch (Throwable e) { }
        return obj.toString();
    } catch (Throwable e) {
        return null;
    }
}

String resolveGroupWxid(Object obj) {
    if (obj == null) return null;
    try {
        Object s = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"userName"});
        if (s != null && !s.toString().isEmpty()) return s.toString();
    } catch (Throwable e) { }
    try {
        Object r = obj.getClass().getMethod("getRoomId", new Class[0]).invoke(obj, new Object[0]);
        if (r != null && !r.toString().isEmpty()) return r.toString();
    } catch (Throwable e) { }
    return resolveWxid(obj);
}

String resolveName(Object obj) {
    if (obj == null) return null;
    try {
        Object v = obj.getClass().getMethod("getName", new Class[0]).invoke(obj, new Object[0]);
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    try {
        Object v = obj.getClass().getMethod("getNickname", new Class[0]).invoke(obj, new Object[0]);
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    try {
        Object v = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"name"});
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    try {
        Object v = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"nickname"});
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    return null;
}

String resolveRemark(Object obj) {
    if (obj == null) return null;
    try {
        Object v = obj.getClass().getMethod("getRemarkName", new Class[0]).invoke(obj, new Object[0]);
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    try {
        Object v = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"remarkName"});
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    try {
        Object v = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"remark"});
        if (v != null && !v.toString().isEmpty()) return v.toString();
    } catch (Throwable e) { }
    return null;
}

String resolveGroupCount(Object obj) {
    if (obj == null) return null;
    try {
        Object v = obj.getClass().getMethod("getMemberCount", new Class[0]).invoke(obj, new Object[0]);
        if (v != null && !v.toString().isEmpty()) return v.toString() + "人";
    } catch (Throwable e) { }
    try {
        Object v = obj.getClass().getMethod("getString", new Class[]{String.class}).invoke(obj, new Object[]{"memberCount"});
        if (v != null && !v.toString().isEmpty()) return v.toString() + "人";
    } catch (Throwable e) { }
    return null;
}

void migrateOldExclude() {
    try {
        String cur = getString(KEY_WL_MODE, "");
        if (cur != null && !cur.isEmpty()) return;
        List<String> old = loadExcludeList();
        if (old.isEmpty()) {
            putString(KEY_WL_MODE, "exclude");
            return;
        }
        List<String> g = wlList(KEY_WL_GROUPS);
        List<String> f = wlList(KEY_WL_FRIENDS);
        for (int i = 0; i < old.size(); i++) {
            String t = old.get(i);
            if (t == null || t.isEmpty()) continue;
            if (t.endsWith("@chatroom")) { if (!g.contains(t)) g.add(t); }
            else { if (!f.contains(t)) f.add(t); }
        }
        saveWlList(KEY_WL_GROUPS, g);
        saveWlList(KEY_WL_FRIENDS, f);
        putString(KEY_WL_MODE, "exclude");
        logIf("权限控制迁移完成: 群=" + g.size() + " 好友=" + f.size());
    } catch (Throwable e) {
        logIf("migrateOldExclude异常:" + e.getMessage());
    }
}

String wlMode() {
    String m = getString(KEY_WL_MODE, "");
    if (!"include".equals(m) && !"exclude".equals(m)) return "exclude";
    return m;
}

List<String> wlList(String key) {
    List<String> out = new ArrayList<String>();
    try {
        String s = getString(key, "");
        if (s == null || s.isEmpty()) return out;
        String[] arr = s.split(",");
        for (int i = 0; i < arr.length; i++) {
            String t = arr[i].trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
    } catch (Throwable e) { }
    return out;
}

void saveWlList(String key, List<String> list) {
    try {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(list.get(i));
        }
        putString(key, sb.toString());
    } catch (Throwable e) { }
}

String normId(String s) {
    if (s == null) return "";
    if (s.endsWith("@chatroom")) return s.substring(0, s.length() - "@chatroom".length());
    return s;
}

boolean applyWhitelist(String id, List<String> wl) {
    if (id == null) return true;
    if (wl.isEmpty()) return true;
    boolean hit = false;
    String nick = null;
    String nid = normId(id);
    for (int i = 0; i < wl.size(); i++) {
        String t = wl.get(i);
        if (t == null || t.isEmpty()) continue;
        if (normId(t).equals(nid)) { hit = true; break; }
        if (nick == null) {
            try { nick = friendName(id); } catch (Throwable e) { nick = null; }
        }
        if (nick != null && !nick.isEmpty() && (nick.equals(t) || nick.contains(t) || t.contains(nick))) {
            hit = true; break;
        }
    }
    if ("include".equals(wlMode())) return hit;
    return !hit;
}

boolean permissionOk(String talker, boolean isGroup) {
    if (talker == null || talker.isEmpty()) return true;
    if (isGroup) return applyWhitelist(talker, wlList(KEY_WL_GROUPS));
    return applyWhitelist(talker, wlList(KEY_WL_FRIENDS));
}

// @我检测：框架 isAtMe 反射 + 内容特征兜底（框架 isAtMe 在部分群昵称场景误判）
boolean atMeDetect(Object msg, String content, String talker) {
    try {
        Object v = msg.getClass().getMethod("isAtMe").invoke(msg, new Object[0]);
        if (v != null && Boolean.TRUE.equals(v)) return true;
    } catch (Throwable e) { }
    return atMeByContent(content, talker);
}

boolean atMeByContent(String content, String talker) {
    try {
        if (content == null || content.isEmpty()) return false;
        if (content.contains("@所有人") || content.contains("@All") || content.contains("@all")) return true;
        String self = null;
        try { self = getLoginWxid(); } catch (Throwable e) { }
        if (self != null && !self.isEmpty() && content.contains("@" + self)) return true;
        String[] names = new String[0];
        try {
            String d = getFriendDisplayName(self, talker);
            String r = getFriendRemarkName(self);
            String n = getFriendNickName(self);
            names = new String[]{d, r, n};
        } catch (Throwable e) { }
        for (int i = 0; i < names.length; i++) {
            String nm = names[i];
            if (nm != null && !nm.isEmpty() && !"null".equals(nm) && content.contains("@" + nm)) return true;
        }
    } catch (Throwable e) { }
    return false;
}

List<String> loadExcludeList() {
    List<String> out = new ArrayList<String>();
    try {
        String s = getString(KEY_EXCLUDE_LIST, "");
        if (s == null || s.isEmpty()) return out;
        com.alibaba.fastjson2.JSONArray arr = JSON.parseArray(s);
        if (arr != null) {
            for (int i = 0; i < arr.size(); i++) {
                Object o = arr.get(i);
                if (o != null) out.add(o.toString());
            }
        }
    } catch (Throwable e) { }
    return out;
}

void saveExcludeList(List<String> list) {
    try {
        com.alibaba.fastjson2.JSONArray arr = new com.alibaba.fastjson2.JSONArray();
        for (int i = 0; i < list.size(); i++) arr.add(list.get(i));
        putString(KEY_EXCLUDE_LIST, arr.toJSONString());
    } catch (Throwable e) { }
}

// ==================== 关键词规则管理页面 ====================
Dialog rulesDlg = null;
LinearLayout curRuleBox = null;
String[] curRuleQuery = {""};
void showRulesDialog(final Runnable onBack) {
    try {
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        if (rulesDlg != null && rulesDlg.isShowing()) { safeDismiss(rulesDlg); return; }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        rulesDlg = dlg;
        dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface d) {
                if (onBack != null) { try { onBack.run(); } catch (Throwable e) { } }
            }
        });
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));

        LinearLayout topRow = new LinearLayout(hostContext);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.addView(dialogTitle("关键词规则管理"), new LinearLayout.LayoutParams(0, -2, 1));
        Button btnMenu = new Button(hostContext);
        btnMenu.setText("⋮");
        topRow.addView(btnMenu);
        root.addView(topRow);

        final Switch swMaster = new Switch(hostContext);
        swMaster.setChecked(getBoolean(KEY_RULES_MASTER, true));
        root.addView(swRow("关键词自动回复独立总开关", "", swMaster));

        final EditText etSearch = new EditText(hostContext);
        etSearch.setHint("搜索关键词");
        root.addView(etSearch);

        final ScrollView sv = new ScrollView(hostContext);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(420)));
        final LinearLayout listBox = new LinearLayout(hostContext);
        listBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listBox);
        root.addView(sv);

        final Runnable render = new Runnable() {
            public void run() { refreshRuleList(); }
        };
        curRuleBox = listBox;
        curRuleQuery[0] = "";

        swMaster.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { putBoolean(KEY_RULES_MASTER, on); }
        });
        etSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                curRuleQuery[0] = s.toString();
                refreshRuleList();
            }
        });
        btnMenu.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showRuleMenu(dlg);
            }
        });

        dlg.setContentView(root);
        int[] ss = screenSize(act);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);
        render.run();
        dlg.show();
    } catch (Throwable e) {
        logIf("showRulesDialog异常:" + e.getMessage());
    }
}

String typeNameOf(String id) {
    for (int i = 0; i < REPLY_TYPES.length; i++) {
        if (REPLY_TYPES[i][0].equals(id)) return REPLY_TYPES[i][1];
    }
    return id;
}

// 规则内容数组（兼容旧版单条 replyType/replyContent）
List<com.alibaba.fastjson2.JSONObject> ruleContents(com.alibaba.fastjson2.JSONObject rule) {
    List<com.alibaba.fastjson2.JSONObject> list = new ArrayList<com.alibaba.fastjson2.JSONObject>();
    try {
        com.alibaba.fastjson2.JSONArray arr = rule.getJSONArray("contents");
        if (arr != null) {
            for (int i = 0; i < arr.size(); i++) {
                com.alibaba.fastjson2.JSONObject c = arr.getJSONObject(i);
                if (c != null) list.add(c);
            }
        }
    } catch (Throwable e) {}
    return list;
}

// 旧版单条规则 → contents 数组
void migrateRuleContents(com.alibaba.fastjson2.JSONObject rule) {
    try {
        if (rule.getJSONArray("contents") != null) return;
        String type = rule.getString("replyType");
        if (type == null || type.isEmpty()) type = "text";
        String content = rule.getString("replyContent");
        if (content == null) content = "";
        com.alibaba.fastjson2.JSONObject one = new com.alibaba.fastjson2.JSONObject();
        one.put("type", type);
        one.put("content", content);
        one.put("enabled", true);
        com.alibaba.fastjson2.JSONArray arr = new com.alibaba.fastjson2.JSONArray();
        arr.add(one);
        rule.put("contents", arr);
    } catch (Throwable e) {}
}

// 单条内容摘要（列表展示用）
String contentSummary(com.alibaba.fastjson2.JSONObject c) {
    try {
        String t = c.getString("type");
        if (t == null) t = "text";
        String s = c.getString("content");
        if (s == null) s = "";
        if (s.length() > 20) s = s.substring(0, 20) + "…";
        return s;
    } catch (Throwable e) {
        return "";
    }
}

void refreshRuleList() {
    try {
        if (curRuleBox == null) { selfLog("refreshRuleList: curRuleBox=null"); return; }
        curRuleBox.removeAllViews();
        List<com.alibaba.fastjson2.JSONObject> rules = getAllRules();
        selfLog("refreshRuleList: rules=" + (rules == null ? -1 : rules.size()));
        if (rules == null || rules.isEmpty()) {
            curRuleBox.addView(T(hostContext, "暂无规则，右上角菜单添加", 13, c("999999"), false));
            return;
        }
        String q = curRuleQuery[0] == null ? "" : curRuleQuery[0].trim();
        int shown = 0;
        for (int i = 0; i < rules.size(); i++) {
            com.alibaba.fastjson2.JSONObject rule = rules.get(i);
            String kw = rule.getString("keyword");
            if (kw == null) kw = "";
            if (!q.isEmpty() && !kw.contains(q)) continue;
            shown++;
            curRuleBox.addView(ruleCard(rule));
            curRuleBox.addView(SP(hostContext, 6));
        }
        selfLog("refreshRuleList: 显示 " + shown + " 条");
        if (shown == 0 && !rules.isEmpty()) {
            curRuleBox.addView(T(hostContext, "无匹配规则", 13, c("999999"), false));
        }
    } catch (Throwable e) {
        selfLog("refreshRuleList异常:" + e.getMessage());
        logIf("refreshRuleList异常:" + e.getMessage());
    }
}

View ruleCard(final com.alibaba.fastjson2.JSONObject rule) {
    LinearLayout card = new LinearLayout(hostContext);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(10), dp(8), dp(10), dp(8));
    card.setBackgroundDrawable(roundedBg(12, c("F5F7FA")));
    String kw = rule.getString("keyword");
    if (kw == null) kw = "";
    List<com.alibaba.fastjson2.JSONObject> rcs = ruleContents(rule);
    StringBuilder subSb = new StringBuilder();
    if (rcs.isEmpty()) {
        subSb.append(typeNameOf("text"));
    } else {
        for (int ci = 0; ci < rcs.size(); ci++) {
            com.alibaba.fastjson2.JSONObject rc = rcs.get(ci);
            if (rc == null) continue;
            String rtp = rc.getString("type");
            if (rtp == null || rtp.isEmpty()) rtp = "text";
            if (ci > 0) subSb.append(" / ");
            subSb.append(typeNameOf(rtp));
            if (rc.containsKey("enabled") && !rc.getBooleanValue("enabled")) subSb.append("(停)");
        }
    }
    String sub = subSb.toString();
    boolean full = rule.getBooleanValue("fullMatch");
    boolean cool = rule.getBooleanValue("coolEnable");
    long coolT = rule.getLongValue("coolTime");
    StringBuilder subSb2 = new StringBuilder(sub);
    if (full) subSb2.append(" | 全匹配");
    if (cool) subSb2.append(" | 冷却" + coolT + "s");
    if (rule.containsKey("enabled") && !rule.getBooleanValue("enabled")) subSb2.append(" | 已停用");
    card.addView(T(hostContext, kw, 15, c("1F1F1F"), true));
    card.addView(T(hostContext, subSb2.toString(), 12, c("666666"), false));
    String shown = "";
    if (!rcs.isEmpty() && rcs.get(0) != null) {
        String first = rcs.get(0).getString("content");
        if (first == null) first = "";
        shown = first.length() > 40 ? first.substring(0, 40) + "…" : first;
    }
    card.addView(T(hostContext, shown, 12, c("999999"), false));
    card.setTag(Long.valueOf(rule.getLongValue("id")));
    card.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            try {
                long id = ((Long) v.getTag()).longValue();
                selfLog("卡片单击 id=" + id);
                com.alibaba.fastjson2.JSONObject r = findRuleById(id);
                if (r != null) showAddRuleDialog(null, r);
                else selfLog("卡片单击 未找到 id=" + id);
            } catch (Throwable e) {
                selfLog("卡片单击异常:" + e);
            }
        }
    });
    card.setOnTouchListener(new View.OnTouchListener() {
        public boolean onTouch(View v, android.view.MotionEvent ev) {
            try {
                int act = ev.getAction();
                if (act == android.view.MotionEvent.ACTION_DOWN) {
                    touchDownRuleId = ((Long) v.getTag()).longValue();
                    longPressedThisTouch = false;
                    touchDownX = ev.getRawX();
                    touchDownY = ev.getRawY();
                    if (longPressHandler != null && longPressCheck != null) longPressHandler.removeCallbacks(longPressCheck);
                    if (longPressHandler != null) longPressHandler.postDelayed(longPressCheck, 500);
                } else if (act == android.view.MotionEvent.ACTION_UP) {
                    if (longPressHandler != null && longPressCheck != null) longPressHandler.removeCallbacks(longPressCheck);
                    if (longPressedThisTouch) {
                        longPressedThisTouch = false;
                        longPressPendingId = touchDownRuleId;
                        selfLog("卡片长按 id=" + longPressPendingId);
                        if (longPressHandler != null && longPressPopup != null) longPressHandler.post(longPressPopup);
                        return true;
                    }
                } else if (act == android.view.MotionEvent.ACTION_MOVE) {
                    try {
                        float dx = ev.getRawX() - touchDownX;
                        float dy = ev.getRawY() - touchDownY;
                        if (dx * dx + dy * dy > dp(20) * dp(20)) {
                            if (longPressHandler != null && longPressCheck != null) longPressHandler.removeCallbacks(longPressCheck);
                        }
                    } catch (Throwable e) { }
                } else {
                    if (longPressHandler != null && longPressCheck != null) longPressHandler.removeCallbacks(longPressCheck);
                }
            } catch (Throwable e) {
                selfLog("卡片触摸异常:" + e);
            }
            return false;
        }
    });
    return card;
}

// 三点菜单：全部删除 / 导出 / 导入 / 添加
void showRuleMenu(final Dialog parent) {
    try {
        final Dialog m = new Dialog(uiAct());
        styleDialog(m);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(8), dp(14), dp(8));
        root.setBackgroundDrawable(roundedBg(16, -1));
        String[] items = {"添加新回复语", "导出规则", "导入规则", "全部删除"};
        for (int i = 0; i < items.length; i++) {
            final int pos = i;
            TextView tv = T(hostContext, items[i], 14, c("333333"), false);
            tv.setPadding(dp(6), dp(10), dp(6), dp(10));
            tv.setTag(Integer.valueOf(pos));
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int p = ((Integer) v.getTag()).intValue();
                    safeDismiss(m);
                    if (p == 0) { showAddRuleDialog(parent); }
                    else if (p == 1) { exportRules(); }
                    else if (p == 2) { importRules(); }
                    else if (p == 3) { confirmClearAll(parent); }
                }
            });
            root.addView(tv);
        }
        m.setContentView(root);
        if (m.getWindow() != null) m.getWindow().setLayout(dp(180), -2);
        m.show();
    } catch (Throwable e) {
        logIf("showRuleMenu异常:" + e.getMessage());
    }
}

void showRuleActions(long id) {
    try {
        com.alibaba.fastjson2.JSONObject rule = findRuleById(id);
        if (rule == null) { toast("规则不存在"); return; }
        boolean en = !rule.containsKey("enabled") || rule.getBooleanValue("enabled");
        final Dialog a = new Dialog(uiAct());
        styleDialog(a);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(8), dp(14), dp(8));
        root.setBackgroundDrawable(roundedBg(16, -1));
        String[] items = { en ? "停用该规则" : "启用该规则", "删除该规则" };
        for (int i = 0; i < items.length; i++) {
            LinearLayout row = new LinearLayout(hostContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setTag(Long.valueOf(id));
            TextView tv = T(hostContext, items[i], 14, c("333333"), false);
            tv.setPadding(dp(6), dp(10), dp(6), dp(10));
            tv.setTag(Integer.valueOf(i));
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        int act = ((Integer) v.getTag()).intValue();
                        LinearLayout prow = (LinearLayout) v.getParent();
                        long rid = ((Long) prow.getTag()).longValue();
                        safeDismiss(a);
                        if (act == 0) { toggleRuleEnabled(rid); }
                        else if (act == 1) { doDeleteRule(rid); }
                    } catch (Throwable e) {
                        selfLog("操作窗点击异常:" + e);
                    }
                }
            });
            row.addView(tv);
            root.addView(row);
        }
        a.setContentView(root);
        if (a.getWindow() != null) a.getWindow().setLayout(dp(180), -2);
        a.show();
    } catch (Throwable e) {
        selfLog("showRuleActions异常:" + e);
    }
}

void toggleRuleEnabled(long id) {
    try {
        com.alibaba.fastjson2.JSONObject r = findRuleById(id);
        if (r == null) return;
        boolean cur = !r.containsKey("enabled") || r.getBooleanValue("enabled");
        r.put("enabled", Boolean.valueOf(!cur));
        saveRules();
        refreshRuleList();
        toast(cur ? "已停用" : "已启用");
    } catch (Throwable e) {
        selfLog("toggleRuleEnabled异常:" + e);
    }
}

void doDeleteRule(long id) {
    try {
        com.alibaba.fastjson2.JSONObject r = findRuleById(id);
        if (r != null) { deleteRule(r); }
        refreshRuleList();
        toast("已删除");
    } catch (Throwable e) {
        selfLog("doDeleteRule异常:" + e);
    }
}

void confirmClearAll(final Dialog parent) {
    try {
        final Dialog c = new Dialog(uiAct());
        styleDialog(c);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(24, -1));
        root.addView(T(hostContext, "确定清空所有关键词规则？", 15, c("333333"), true));
        root.addView(SP(hostContext, 10));
        LinearLayout row = new LinearLayout(hostContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button btnOk = new Button(hostContext);
        btnOk.setText("清空");
        Button btnNo = new Button(hostContext);
        btnNo.setText("取消");
        row.addView(btnOk, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(btnNo, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row);
        btnOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                clearAllRules();
                safeDismiss(c);
                refreshRuleList();
                toast("已清空全部规则");
            }
        });
        btnNo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(c); }
        });
        c.setContentView(root);
        if (c.getWindow() != null) c.getWindow().setLayout(dp(260), -2);
        c.show();
    } catch (Throwable e) { }
}

// ==================== 新增/编辑规则弹窗 ====================
void showAddRuleDialog(final Dialog parent) {
    showAddRuleDialog(parent, null);
}

void showAddRuleDialog(final Dialog parent, final com.alibaba.fastjson2.JSONObject edit) {
    try {
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle(edit == null ? "添加新回复语" : "编辑规则"));
        root.addView(SP(hostContext, 4));

        final Switch swEnable = new Switch(hostContext);
        boolean defEn = (edit == null) || !edit.containsKey("enabled") || edit.getBooleanValue("enabled");
        swEnable.setChecked(defEn);
        root.addView(swRow("启用该规则", "关闭后该关键词暂停回复（规则保留，可随时开启）", swEnable));

        final Switch swFull = new Switch(hostContext);
        swFull.setChecked(edit == null ? false : edit.getBooleanValue("fullMatch"));
        root.addView(swRow("全匹配", "开启=消息完全一致才触发；关闭=包含关键词即触发", swFull));

        final Switch swCool = new Switch(hostContext);
        swCool.setChecked(edit == null ? false : edit.getBooleanValue("coolEnable"));
        root.addView(swRow("关键词冷却", "单条规则防重复刷屏", swCool));

        final EditText etCool = new EditText(hostContext);
        etCool.setHint("自定义冷却时间(秒)，默认60");
        etCool.setText(edit == null ? "60" : String.valueOf(edit.getLongValue("coolTime")));
        etCool.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        root.addView(etCool);

        final EditText etKw = new EditText(hostContext);
        etKw.setHint("关键词(多词逗号分隔)");
        if (edit != null) etKw.setText(edit.getString("keyword"));
        root.addView(etKw);

        root.addView(T(hostContext, "回复内容(可多条，依次发送)", 13, c("333333"), false));
        final LinearLayout contentListBox = new LinearLayout(hostContext);
        contentListBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentListBox);
        Button btnAddContent = new Button(hostContext);
        btnAddContent.setText("＋ 添加回复内容");
        root.addView(btnAddContent);

        // 初始化内容草稿（编辑时从规则加载）
        draftContents = new ArrayList<com.alibaba.fastjson2.JSONObject>();
        if (edit != null) {
            List<com.alibaba.fastjson2.JSONObject> ex = ruleContents(edit);
            if (ex.isEmpty() && edit.getString("replyContent") != null) {
                com.alibaba.fastjson2.JSONObject c0 = new com.alibaba.fastjson2.JSONObject();
                c0.put("type", edit.getString("replyType"));
                c0.put("content", edit.getString("replyContent"));
                c0.put("enabled", true);
                ex = new ArrayList<com.alibaba.fastjson2.JSONObject>();
                ex.add(c0);
            }
            for (int i = 0; i < ex.size(); i++) {
                com.alibaba.fastjson2.JSONObject c = new com.alibaba.fastjson2.JSONObject();
                c.put("type", ex.get(i).getString("type"));
                c.put("content", ex.get(i).getString("content"));
                c.put("enabled", ex.get(i).containsKey("enabled") ? ex.get(i).getBooleanValue("enabled") : true);
                draftContents.add(c);
            }
        }
        if (draftContents.isEmpty()) {
            com.alibaba.fastjson2.JSONObject one = new com.alibaba.fastjson2.JSONObject();
            one.put("type", "text");
            one.put("content", "");
            one.put("enabled", true);
            draftContents.add(one);
        }
        draftCurContent = 0;

        final Runnable renderContents = new Runnable() {
            public void run() {
                try {
                    contentListBox.removeAllViews();
                    for (int i = 0; i < draftContents.size(); i++) {
                        final com.alibaba.fastjson2.JSONObject c = draftContents.get(i);
                        LinearLayout row = new LinearLayout(hostContext);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        String tp = c.getString("type");
                        if (tp == null) tp = "text";
                        boolean en = c.containsKey("enabled") ? c.getBooleanValue("enabled") : true;
                        TextView tvC = T(hostContext, (i + 1) + ". [" + typeNameOf(tp) + "] " + contentSummary(c) + (en ? "" : "  (停用)"), 13, en ? c("1F1F1F") : c("999999"), false);
                        row.addView(tvC, new LinearLayout.LayoutParams(0, -2, 1));
                        if (i == draftCurContent) tvC.setTextColor(c("4C9AFF"));
                        Button btnDel = new Button(hostContext);
                        btnDel.setText("删除");
                        btnDel.setTextSize(12);
                        row.addView(btnDel, new LinearLayout.LayoutParams(dp(52), -2));
                        contentListBox.addView(row);
                        row.setTag(Integer.valueOf(i));
                        row.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                Object tag = v.getTag();
                                int idx = tag instanceof Integer ? ((Integer) tag).intValue() : 0;
                                if (idx >= draftContents.size()) return;
                                draftCurContent = idx;
                                renderContents.run();
                                showContentEditDialog(act, draftContents.get(idx), new Runnable() {
                                    public void run() {
                                        try { renderContents.run(); } catch (Throwable e) {}
                                    }
                                });
                            }
                        });
                        btnDel.setTag(Integer.valueOf(i));
                        btnDel.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                Object tag = v.getTag();
                                int idx = tag instanceof Integer ? ((Integer) tag).intValue() : 0;
                                if (idx < 0 || idx >= draftContents.size()) return;
                                draftContents.remove(idx);
                                if (draftCurContent > idx) draftCurContent--;
                                if (draftCurContent >= draftContents.size()) draftCurContent = draftContents.size() - 1;
                                renderContents.run();
                            }
                        });
                    }
                } catch (Throwable e) {
                    logIf("renderContents异常:" + e.getMessage());
                }
            }
        };

        btnAddContent.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showContentTypePicker(act, new Runnable() {
                    public void run() {
                        com.alibaba.fastjson2.JSONObject nf = new com.alibaba.fastjson2.JSONObject();
                        nf.put("type", ceType);
                        nf.put("content", "");
                        nf.put("enabled", true);
                        draftContents.add(nf);
                        draftCurContent = draftContents.size() - 1;
                        renderContents.run();
                        showContentEditDialog(act, draftContents.get(draftCurContent), new Runnable() {
                            public void run() {
                                try { renderContents.run(); } catch (Throwable e) {}
                            }
                        });
                    }
                });
            }
        });
        renderContents.run();

        LinearLayout btnRow = new LinearLayout(hostContext);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnOk = new Button(hostContext);
        btnOk.setText("确定");
        Button btnCancel = new Button(hostContext);
        btnCancel.setText("取消");
        btnRow.addView(btnOk, new LinearLayout.LayoutParams(0, -2, 1));
        btnRow.addView(btnCancel, new LinearLayout.LayoutParams(0, -2, 1));

        int[] ss = screenSize(act);
        final ScrollView sv = new ScrollView(hostContext);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        sv.addView(root);

        final Dialog outer = new Dialog(act);
        styleDialog(outer);
        LinearLayout outerRoot = new LinearLayout(hostContext);
        outerRoot.setOrientation(LinearLayout.VERTICAL);
        outerRoot.setPadding(dp(12), dp(8), dp(12), dp(8));
        outerRoot.setBackgroundDrawable(roundedBg(32, -1));
        outerRoot.addView(sv);
        outerRoot.addView(SP(hostContext, 6));
        outerRoot.addView(btnRow);
        outer.setContentView(outerRoot);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (outer.getWindow() != null) outer.getWindow().setLayout(pw, -2);

        arKw = etKw;
        arCool = etCool;
        arFull = swFull;
        arCoolSw = swCool;
        arEnSw = swEnable;
        arEdit = edit;
        arDlg = outer;
        btnOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    selfLog("确定键被点击, arKw=" + (arKw == null ? "null" : "ok") + ", 内容数=" + (draftContents == null ? -1 : draftContents.size()));
                    saveAddRuleNow();
                    selfLog("saveAddRuleNow 调用返回");
                } catch (Throwable e) {
                    selfLog("确定键onClick异常: " + e);
                    try { toast("保存操作异常:" + e.getMessage()); } catch (Throwable e2) { }
                }
            }
        });
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { arDlg.dismiss(); } catch (Throwable e) {} }
        });
        outer.show();
    } catch (Throwable e) {
        logIf("showAddRuleDialog异常:" + e.getMessage());
    }
}

void saveAddRuleNow() {
    try {
        selfLog("saveAddRuleNow 进入, arKw=" + (arKw == null ? "null" : "ok") + ", 内容数=" + (draftContents == null ? -1 : draftContents.size()));
        if (arKw == null) { toast("控件未就绪，请关闭重试"); return; }
        String kw = arKw.getText().toString().trim();
        if (kw.isEmpty()) { toast("请填写关键词"); return; }
        com.alibaba.fastjson2.JSONArray contents = new com.alibaba.fastjson2.JSONArray();
        if (draftContents != null) {
            for (int i = 0; i < draftContents.size(); i++) {
                com.alibaba.fastjson2.JSONObject c = draftContents.get(i);
                if (c == null) continue;
                String tp = c.getString("type");
                if (tp == null || tp.isEmpty()) tp = "text";
                String cc = c.getString("content");
                if (cc == null) cc = "";
                if (cc.isEmpty()) continue;
                com.alibaba.fastjson2.JSONObject out = new com.alibaba.fastjson2.JSONObject();
                out.put("type", tp);
                out.put("content", cc);
                out.put("enabled", c.containsKey("enabled") ? c.getBooleanValue("enabled") : true);
                contents.add(out);
            }
        }
        if (contents.isEmpty()) { toast("请填写回复内容"); return; }
        long coolT = 60;
        try { coolT = Long.parseLong(arCool.getText().toString().trim()); } catch (Throwable e) { }
        com.alibaba.fastjson2.JSONObject rule = new com.alibaba.fastjson2.JSONObject();
        com.alibaba.fastjson2.JSONObject editObj = (com.alibaba.fastjson2.JSONObject) arEdit;
        if (editObj != null && editObj.containsKey("id")) rule.put("id", editObj.getLongValue("id"));
        else rule.put("id", nextRuleId());
        rule.put("keyword", kw);
        rule.put("fullMatch", arFull.isChecked());
        rule.put("coolEnable", arCoolSw.isChecked());
        rule.put("coolTime", coolT);
        rule.put("contents", contents);
        rule.put("replyType", contents.getJSONObject(0).getString("type"));
        rule.put("replyContent", contents.getJSONObject(0).getString("content"));
        rule.put("enabled", arEnSw != null ? arEnSw.isChecked() : true);
        if (arEdit != null) updateRule(rule);
        else addRule(rule);
        saveRules();
        toast("已保存");
        selfLog("saveAddRuleNow OK: kw=" + kw + " 内容数=" + contents.size() + " rules=" + (rulesCache == null ? -1 : rulesCache.size()));
        try { arDlg.dismiss(); } catch (Throwable e) {}
        refreshRuleList();
    } catch (Throwable e) {
        logIf("saveAddRuleNow异常:" + e.getMessage());
        toast("保存失败:" + e.getMessage());
        selfLog("saveAddRuleNow异常:" + e.getMessage());
    }
}

boolean isLocalType(String type) {
    return "localAudio".equals(type) || "image1".equals(type)
        || "video".equals(type) || "gif".equals(type) || "file".equals(type);
}

String draftPickedPath = null;
String draftPickedCards = null;
String arDraftContent = null;

boolean isNetType(String type) {
    return "netText".equals(type) || "netImage".equals(type) || "netGif".equals(type)
        || "netVideo".equals(type) || "netAudio".equals(type);
}

// 内容输入区随回复类型动态重建（参考定时任务 本地/网络任务编辑规则）
void rebuildContentBox(final LinearLayout box, String type, final com.alibaba.fastjson2.JSONObject edit) {
    try {
        box.removeAllViews();
        String t = (type == null || type.isEmpty()) ? "text" : type;
        String draft = null;
        if (edit != null) {
            if (edit.getString("content") != null) draft = edit.getString("content");
            else if (edit.getString("replyContent") != null) draft = edit.getString("replyContent");
        } else if (arDraftContent != null) draft = arDraftContent;
        if (isLocalType(t)) {
            final EditText etPath = new EditText(hostContext);
            etPath.setHint("本地文件绝对路径");
            etPath.setMinLines(2);
            if (draft != null) etPath.setText(draft);
            box.addView(etPath);
            arContent = etPath;
            LinearLayout pickRow = new LinearLayout(hostContext);
            pickRow.setOrientation(LinearLayout.HORIZONTAL);
            Button btnPick = new Button(hostContext);
            btnPick.setText("选择文件");
            Button btnClear = new Button(hostContext);
            btnClear.setText("清空");
            pickRow.addView(btnPick, new LinearLayout.LayoutParams(0, -2, 1));
            pickRow.addView(btnClear, new LinearLayout.LayoutParams(0, -2, 1));
            box.addView(pickRow);
            btnPick.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        showFilePicker(t, new Runnable() {
                            public void run() {
                                try {
                                    if (draftPickedPath != null) {
                                        arContent.setText(draftPickedPath);
                                    }
                                } catch (Throwable e) { }
                            }
                        });
                    } catch (Throwable e) { }
                }
            });
            btnClear.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { try { if (arContent != null) arContent.setText(""); } catch (Throwable e) {} }
            });
        } else if (isNetType(t)) {
            final EditText etUrl = new EditText(hostContext);
            etUrl.setHint("netText".equals(t) ? "接口地址 https://..." : "网络媒体直链 https://...");
            etUrl.setMinLines(2);
            if (draft != null) etUrl.setText(draft);
            box.addView(etUrl);
            arContent = etUrl;
            if ("netGif".equals(t)) {
                LinearLayout gifRow = new LinearLayout(hostContext);
                gifRow.setOrientation(LinearLayout.HORIZONTAL);
                Button btnSearch = new Button(hostContext);
                btnSearch.setText("在线选择GIF");
                Button btnClear = new Button(hostContext);
                btnClear.setText("清空");
                gifRow.addView(btnSearch, new LinearLayout.LayoutParams(0, -2, 1));
                gifRow.addView(btnClear, new LinearLayout.LayoutParams(0, -2, 1));
                box.addView(gifRow);
                btnSearch.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { showEmojiSearch(etUrl); }
                });
                btnClear.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { try { etUrl.setText(""); } catch (Throwable e) {} }
                });
            }
        } else if ("favorite".equals(t)) {
            final EditText etTxt = new EditText(hostContext);
            etTxt.setHint("微信收藏ID");
            etTxt.setMinLines(2);
            if (draft != null) etTxt.setText(draft);
            box.addView(etTxt);
            arContent = etTxt;
            LinearLayout favRow = new LinearLayout(hostContext);
            favRow.setOrientation(LinearLayout.HORIZONTAL);
            Button btnPickFav = new Button(hostContext);
            btnPickFav.setText("选择收藏");
            Button btnClear = new Button(hostContext);
            btnClear.setText("清空");
            favRow.addView(btnPickFav, new LinearLayout.LayoutParams(0, -2, 1));
            favRow.addView(btnClear, new LinearLayout.LayoutParams(0, -2, 1));
            box.addView(favRow);
            btnPickFav.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showFavoritePicker(new Runnable() {
                        public void run() {
                            try {
                                if (draftPickId != null && !draftPickId.isEmpty()) {
                                    etTxt.setText(draftPickId);
                                    toast("已选择收藏，保存即可生效");
                                }
                            } catch (Throwable e) {}
                        }
                    });
                }
            });
            btnClear.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { try { etTxt.setText(""); } catch (Throwable e) {} }
            });
        } else {
            final EditText etTxt = new EditText(hostContext);
            String hint = "回复文本内容";
            if ("groupCard".equals(t)) hint = "群聊ID列表（多选用;;;分隔）";
            else if ("card".equals(t)) hint = "名片Wxid列表（多选用;;;分隔）";
            etTxt.setHint(hint);
            etTxt.setMinLines(2);
            if (draft != null) etTxt.setText(draft);
            box.addView(etTxt);
            arContent = etTxt;
            if ("groupCard".equals(t) || "card".equals(t)) {
                LinearLayout cardRow = new LinearLayout(hostContext);
                cardRow.setOrientation(LinearLayout.HORIZONTAL);
                Button btnPickCard = new Button(hostContext);
                btnPickCard.setText("groupCard".equals(t) ? "选择群聊" : "选择名片好友");
                Button btnClearCard = new Button(hostContext);
                btnClearCard.setText("清空");
                cardRow.addView(btnPickCard, new LinearLayout.LayoutParams(0, -2, 1));
                cardRow.addView(btnClearCard, new LinearLayout.LayoutParams(0, -2, 1));
                box.addView(cardRow);
                btnPickCard.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        try {
                            showCardPicker("groupCard".equals(t), etTxt.getText().toString(), new Runnable() {
                                public void run() {
                                    try {
                                        if (draftPickedCards != null) {
                                            etTxt.setText(draftPickedCards);
                                            toast("已选择，保存即可生效");
                                        }
                                    } catch (Throwable e) { }
                                }
                            });
                        } catch (Throwable e) { }
                    }
                });
                btnClearCard.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { try { etTxt.setText(""); } catch (Throwable e) {} }
                });
            }
        }
    } catch (Throwable e) {
        logIf("rebuildContentBox异常:" + e.getMessage());
    }
}

void showTypePicker(final String[] curType, final TextView tvType, final LinearLayout contentBox, final com.alibaba.fastjson2.JSONObject edit) {
    try {
        android.app.Activity act = uiAct();
        if (act == null) { toast("当前无可用窗口"); return; }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("选择回复类型"));
        root.addView(SP(hostContext, 8));
        ScrollView sv = new ScrollView(hostContext);
        LinearLayout listBox = new LinearLayout(hostContext);
        listBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listBox);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < REPLY_TYPES.length; i++) {
            LinearLayout row = new LinearLayout(hostContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setBackgroundDrawable(roundedBg(8, c("F7F7F7")));
            boolean cur = REPLY_TYPES[i][0].equals(curType[0]);
            TextView tv = T(hostContext, cur ? REPLY_TYPES[i][1] + "  ✓" : REPLY_TYPES[i][1], 14, cur ? c("4C9AFF") : c("1F1F1F"), cur);
            row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.setMargins(0, 0, 0, dp(4));
            listBox.addView(row, mlp);
            row.setTag(Integer.valueOf(i));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        Object tag = v.getTag();
                        int idx = tag instanceof Integer ? ((Integer) tag).intValue() : 0;
                        if (idx >= 0 && idx < REPLY_TYPES.length) {
                            curType[0] = REPLY_TYPES[idx][0];
                            tvType.setText(REPLY_TYPES[idx][1]);
                            arDraftContent = (arContent == null) ? null : arContent.getText().toString();
                            if (edit != null && arContent != null) {
                                try { edit.put("content", arContent.getText().toString()); } catch (Throwable e) {}
                            }
                            rebuildContentBox(contentBox, curType[0], edit);
                        }
                        safeDismiss(dlg);
                    } catch (Throwable e) {
                        try { safeDismiss(dlg); } catch (Throwable e2) {}
                    }
                }
            });
        }
        dlg.setContentView(root, new android.view.ViewGroup.LayoutParams(-1, -2));
        try {
            int[] ss = screenSize(act);
            int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
            int maxH = ss[1] > 0 ? (int) (ss[1] * 0.85) : dp(620);
            int contentH = -2;
            try {
                int ws = android.view.View.MeasureSpec.makeMeasureSpec(pw, android.view.View.MeasureSpec.EXACTLY);
                int hs = android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED);
                root.measure(ws, hs);
                int mh = root.getMeasuredHeight();
                if (mh > 0) contentH = Math.min(mh, maxH);
            } catch (Throwable e) { }
            if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, contentH);
        } catch (Throwable e) {}
        dlg.show();
    } catch (Throwable e) {
        logIf("showTypePicker异常:" + e.getMessage());
    }
}

// 多内容模式：选择回复类型（参照定时任务 showContentTypePicker）
void showContentTypePicker(android.app.Activity act, final Runnable onPick) {
    try {
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("选择回复类型"));
        root.addView(SP(hostContext, 8));
        ScrollView sv = new ScrollView(hostContext);
        LinearLayout listBox = new LinearLayout(hostContext);
        listBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listBox);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < REPLY_TYPES.length; i++) {
            LinearLayout row = new LinearLayout(hostContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setBackgroundDrawable(roundedBg(8, c("F7F7F7")));
            TextView tv = T(hostContext, REPLY_TYPES[i][1], 14, c("1F1F1F"), false);
            row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.setMargins(0, 0, 0, dp(4));
            listBox.addView(row, mlp);
            final int tIdx = i;
            row.setTag(Integer.valueOf(tIdx));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Object tag = v.getTag();
                    int idx = tag instanceof Integer ? ((Integer) tag).intValue() : 0;
                    if (idx >= 0 && idx < REPLY_TYPES.length) ceType = REPLY_TYPES[idx][0];
                    safeDismiss(dlg);
                    if (onPick != null) onPick.run();
                }
            });
        }
        dlg.setContentView(root, new android.view.ViewGroup.LayoutParams(-1, -2));
        try {
            int[] ss = screenSize(act);
            int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
            int maxH = ss[1] > 0 ? (int) (ss[1] * 0.85) : dp(620);
            int contentH = -2;
            try {
                int ws = android.view.View.MeasureSpec.makeMeasureSpec(pw, android.view.View.MeasureSpec.EXACTLY);
                int hs = android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED);
                root.measure(ws, hs);
                int mh = root.getMeasuredHeight();
                if (mh > 0) contentH = Math.min(mh, maxH);
            } catch (Throwable e) { }
            if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, contentH);
        } catch (Throwable e) {}
        dlg.show();
    } catch (Throwable e) {
        logIf("showContentTypePicker异常:" + e.getMessage());
    }
}

// 多内容模式：编辑单条回复内容（类型选择 + 内容输入 + 停用开关）
void showContentEditDialog(final android.app.Activity act, final com.alibaba.fastjson2.JSONObject item, final Runnable onSave) {
    try {
        ceItem = item;
        String tp = item.getString("type");
        if (tp == null || tp.isEmpty()) tp = "text";
        ceType = tp;
        ceCurType = new String[]{tp};
        ceDraftContent = item.getString("content");
        if (ceDraftContent == null) ceDraftContent = "";
        final boolean[] enabled0 = {item.containsKey("enabled") ? item.getBooleanValue("enabled") : true};

        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("编辑回复内容"));
        root.addView(SP(hostContext, 6));

        root.addView(T(hostContext, "回复类型", 13, c("333333"), false));
        final TextView tvType = T(hostContext, typeNameOf(ceCurType[0]), 14, c("4C9AFF"), false);
        root.addView(tvType);
        Button btnType = new Button(hostContext);
        btnType.setText("选择回复类型");
        root.addView(btnType);

        final LinearLayout contentBox = new LinearLayout(hostContext);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentBox);
        arDraftContent = ceDraftContent;
        rebuildContentBox(contentBox, ceCurType[0], item);

        final Switch swEnable = new Switch(hostContext);
        swEnable.setChecked(enabled0[0]);
        root.addView(swRow("启用此回复", "关闭后该条内容不会发送，其他内容不受影响", swEnable));

        btnType.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { showTypePicker(ceCurType, tvType, contentBox, ceItem); } catch (Throwable e) { }
            }
        });

        LinearLayout btnRow = new LinearLayout(hostContext);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnOk = new Button(hostContext);
        btnOk.setText("保存");
        Button btnCancel = new Button(hostContext);
        btnCancel.setText("取消");
        btnRow.addView(btnOk, new LinearLayout.LayoutParams(0, -2, 1));
        btnRow.addView(btnCancel, new LinearLayout.LayoutParams(0, -2, 1));

        final ScrollView sv = new ScrollView(hostContext);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        sv.addView(root);
        final Dialog outer = new Dialog(act);
        styleDialog(outer);
        LinearLayout outerRoot = new LinearLayout(hostContext);
        outerRoot.setOrientation(LinearLayout.VERTICAL);
        outerRoot.setPadding(dp(12), dp(8), dp(12), dp(8));
        outerRoot.setBackgroundDrawable(roundedBg(32, -1));
        outerRoot.addView(sv);
        outerRoot.addView(SP(hostContext, 6));
        outerRoot.addView(btnRow);
        outer.setContentView(outerRoot);
        int[] ss = screenSize(act);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        if (outer.getWindow() != null) outer.getWindow().setLayout(pw, -2);

        btnOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (ceItem != null) {
                        String cc = (arContent == null) ? "" : arContent.getText().toString().trim();
                        ceItem.put("type", ceCurType[0]);
                        ceItem.put("content", cc);
                        ceItem.put("enabled", swEnable.isChecked());
                    }
                } catch (Throwable e) {}
                try { outer.dismiss(); } catch (Throwable e) {}
                if (onSave != null) onSave.run();
            }
        });
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { outer.dismiss(); } catch (Throwable e) {} }
        });
        outer.show();
    } catch (Throwable e) {
        logIf("showContentEditDialog异常:" + e.getMessage());
    }
}

// 本地文件选择器(目录浏览)
void showFilePicker(final String type, final Runnable onPick) {
    try {
        final android.app.Activity pickAct = uiAct();
        if (pickAct == null) { toast("当前无可用窗口"); return; }
        final Dialog dlg = new Dialog(pickAct);
        styleDialog(dlg);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("选择本地文件"));
        root.addView(SP(hostContext, 6));
        final TextView tvPath = T(hostContext, "设备存储根目录", 13, c("666666"), false);
        root.addView(tvPath);
        final EditText etPathNav = new EditText(hostContext);
        etPathNav.setHint("输入文件夹路径 如 /sdcard/Download");
        root.addView(etPathNav);
        LinearLayout navRow = new LinearLayout(hostContext);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnGo = new Button(hostContext);
        btnGo.setText("打开");
        Button btnRoot = new Button(hostContext);
        btnRoot.setText("根目录");
        navRow.addView(btnGo, new LinearLayout.LayoutParams(0, -2, 1));
        navRow.addView(btnRoot, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(navRow);
        Button btnSys = new Button(hostContext);
        btnSys.setText("用系统文件管理器选择");
        btnSys.setTextSize(13);
        root.addView(btnSys);
        final ScrollView sv = new ScrollView(hostContext);
        final LinearLayout box = new LinearLayout(hostContext);
        box.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout previewBox = new LinearLayout(hostContext);
        previewBox.setOrientation(LinearLayout.VERTICAL);
        previewBox.setPadding(0, dp(4), 0, dp(4));
        LinearLayout body = new LinearLayout(hostContext);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(box);
        body.addView(previewBox);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout pickRow = new LinearLayout(hostContext);
        pickRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnOk = new Button(hostContext);
        btnOk.setText("确认选择");
        Button btnCancel = new Button(hostContext);
        btnCancel.setText("取消");
        pickRow.addView(btnOk, new LinearLayout.LayoutParams(0, -2, 1));
        pickRow.addView(btnCancel, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(pickRow);
        dlg.setContentView(root);
        int[] ss = screenSize(pickAct);
        int pw = ss[0] > 0 ? (int) (ss[0] * 0.85) : dp(340);
        int ph = ss[1] > 0 ? (int) (ss[1] * 0.85) : -2;
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, ph);
        dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface di) { stopAudioPreview(); }
        });

        final List<java.io.File> stack = new ArrayList<java.io.File>();
        final List<java.io.File> roots = new ArrayList<java.io.File>();
        try {
            java.io.File storage = new java.io.File("/storage");
            if (storage.isDirectory()) {
                java.io.File[] subs = storage.listFiles();
                if (subs != null) {
                    for (int i = 0; i < subs.length; i++) {
                        if (subs[i].isDirectory() && subs[i].canRead()) roots.add(subs[i]);
                    }
                }
            }
        } catch (Throwable e) {}
        try {
            java.io.File ex = android.os.Environment.getExternalStorageDirectory();
            if (ex != null && ex.isDirectory() && !roots.contains(ex)) roots.add(ex);
        } catch (Throwable e) {}
        try {
            String lastDir = getString(KEY_LAST_LOCAL_DIR, "");
            if (lastDir != null && lastDir.length() > 0) {
                java.io.File lf = new java.io.File(lastDir);
                if (lf.isDirectory() && lf.canRead()) stack.add(lf);
            }
        } catch (Throwable e) {}

        final String[] pickPath = {null};
        final int[] shownCount = {60};
        final Runnable render = new Runnable() {
            public void run() {
                box.removeAllViews();
                java.io.File cur = stack.isEmpty() ? null : stack.get(stack.size() - 1);
                if (cur != null) {
                    final java.io.File up = stack.get(stack.size() - 1);
                    TextView tvUp = T(hostContext, "[返回上级]", 14, c("4C9AFF"), false);
                    tvUp.setPadding(dp(4), dp(6), dp(4), dp(6));
                    tvUp.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            stack.remove(stack.size() - 1);
                            render.run();
                        }
                    });
                    box.addView(tvUp);
                }
                List<java.io.File> files = new ArrayList<java.io.File>();
                if (cur == null) {
                    files.addAll(roots);
                } else {
                    java.io.File[] fs = cur.listFiles();
                    if (fs != null) {
                        for (int i = 0; i < fs.length; i++) {
                            if (fs[i].isDirectory() || matchExt(type, fs[i].getName())) files.add(fs[i]);
                        }
                    }
                }
                java.util.Collections.sort(files, new java.util.Comparator() {
                    public int compare(Object a, Object b) {
                        java.io.File fa = (java.io.File) a;
                        java.io.File fb = (java.io.File) b;
                        boolean ad = fa.isDirectory();
                        boolean bd = fb.isDirectory();
                        if (ad != bd) return ad ? -1 : 1;
                        return fa.getName().compareToIgnoreCase(fb.getName());
                    }
                });
                int total = files.size();
                int shown = Math.min(total, shownCount[0]);
                for (int i = 0; i < shown; i++) {
                    final java.io.File f = files.get(i);
                    final boolean isDir = f.isDirectory();
                    final LinearLayout row = new LinearLayout(hostContext);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(4), dp(2), dp(4), dp(2));
                    final android.widget.ImageView iv = new android.widget.ImageView(hostContext);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
                    iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                    iv.setBackgroundColor(c("F0F0F0"));
                    row.addView(iv);
                    TextView tv = T(hostContext, isDir ? "[目录] " + f.getName() + "/" : f.getName(), 13, isDir ? c("4C9AFF") : c("333333"), false);
                    row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
                    box.addView(row);
                    if (isDir) {
                        iv.setImageDrawable(hostContext.getResources().getDrawable(android.R.drawable.ic_menu_myplaces));
                    } else {
                        loadFileThumb(iv, type, f.getAbsolutePath());
                    }
                    row.setTag(f);
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            java.io.File ff = (java.io.File) v.getTag();
                            if (ff.isDirectory()) {
                                stack.add(ff);
                                render.run();
                            } else {
                                pickPath[0] = ff.getAbsolutePath();
                                stopAudioPreview();
                                renderFilePreview(previewBox, type, ff.getAbsolutePath());
                            }
                        }
                    });
                }
                if (total > shown) {
                    final Button btnMore = new Button(hostContext);
                    btnMore.setText("加载更多(剩余 " + (total - shown) + " 个)");
                    btnMore.setTextSize(13);
                    btnMore.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { shownCount[0] += 60; render.run(); }
                    });
                    box.addView(btnMore, new LinearLayout.LayoutParams(-1, -2));
                }
                tvPath.setText(cur == null ? "设备存储根目录" : cur.getAbsolutePath());
                etPathNav.setText(cur == null ? "" : cur.getAbsolutePath());
                if (cur != null) { try { putString(KEY_LAST_LOCAL_DIR, cur.getAbsolutePath()); } catch (Throwable e) {} }
            }
        };
        btnSys.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selfLog("点击系统文件管理器选择 type=" + type);
                try {
                    launchSystemFilePicker(pickAct, type, new java.util.function.Consumer() {
                        public void accept(Object o) {
                            final String p = (o == null) ? null : o.toString();
                            if (p == null || p.isEmpty()) return;
                            if (!matchExt(type, p) && !"file".equals(type) && !"localAudio".equals(type)) {
                                toast("所选文件类型与当前回复类型不匹配，仍可手动确认");
                            }
                            pickPath[0] = p;
                            etPathNav.setText(p);
                            tvPath.setText(p);
                            stopAudioPreview();
                            renderFilePreview(previewBox, type, p);
                        }
                    });
                } catch (Throwable e) {
                    selfLog("打开系统文件管理器异常:" + e.getMessage());
                    toast("无法打开系统文件管理器");
                }
            }
        });
        btnGo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String p = etPathNav.getText().toString().trim();
                if (p.isEmpty()) { toast("请输入路径"); return; }
                java.io.File f = new java.io.File(p);
                if (!f.exists()) { toast("路径不存在"); return; }
                if (f.isDirectory()) { stack.add(f); render.run(); }
                else if (matchExt(type, f.getName())) { pickPath[0] = f.getAbsolutePath(); stopAudioPreview(); renderFilePreview(previewBox, type, f.getAbsolutePath()); }
                else toast("文件类型不匹配");
            }
        });
        btnRoot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { stack.clear(); render.run(); }
        });
        btnOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (pickPath[0] == null || pickPath[0].isEmpty()) { toast("请先选择文件"); return; }
                stopAudioPreview();
                draftPickedPath = pickPath[0];
                safeDismiss(dlg);
                if (onPick != null) onPick.run();
            }
        });
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { stopAudioPreview(); safeDismiss(dlg); }
        });
        render.run();
        dlg.show();
    } catch (Throwable e) {
        logIf("showFilePicker异常:" + e.getMessage());
    }
}

// 本地文件预览/试听（图片缩略图、视频首帧、音频信息+试听）
void renderFilePreview(final LinearLayout box, final String type, final String path) {
    try {
        box.removeAllViews();
        try {
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            android.view.ViewGroup.LayoutParams blp = box.getLayoutParams();
            if (blp == null) blp = new LinearLayout.LayoutParams(-1, -2);
            else blp.width = -1;
            box.setLayoutParams(blp);
        } catch (Throwable e) {}
        java.io.File f = new java.io.File(path);
        if (!f.exists() || !f.canRead()) {
            box.addView(T(hostContext, "文件不可读", 13, c("999999"), false));
            return;
        }
        if ("image1".equals(type) || "gif".equals(type)) {
            try {
                boolean gifBig = false;
                try { gifBig = f.length() > 800 * 1024; } catch (Throwable e) {}
                if ("gif".equals(type) && isGifFile(path) && !gifBig && android.os.Build.VERSION.SDK_INT >= 28) {
                    try {
                        java.io.File gf = new java.io.File(path);
                        android.graphics.ImageDecoder.Source src = android.graphics.ImageDecoder.createSource(gf);
                        android.graphics.drawable.Drawable d = android.graphics.ImageDecoder.decodeDrawable(src);
                        android.widget.ImageView giv = new android.widget.ImageView(hostContext);
                        giv.setAdjustViewBounds(true);
                        giv.setMaxHeight(dp(160));
                        giv.setImageDrawable(d);
                        if (d instanceof android.graphics.drawable.AnimatedImageDrawable) {
                            try { ((android.graphics.drawable.AnimatedImageDrawable) d).start(); } catch (Throwable e) {}
                        }
                        box.addView(giv, new LinearLayout.LayoutParams(-1, -2));
                        box.addView(T(hostContext, "GIF动画 " + (f.length() / 1024) + "KB", 12, c("999999"), false));
                        return;
                    } catch (Throwable e) {
                        logIf("GIF动画解码失败,回退静态:" + e.getMessage());
                    }
                }
                android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                opts.inSampleSize = 2;
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(path, opts);
                if (bmp == null) {
                    box.addView(T(hostContext, "图片解码失败", 13, c("999999"), false));
                    return;
                }
                android.widget.ImageView iv = new android.widget.ImageView(hostContext);
                iv.setImageBitmap(bmp);
                iv.setAdjustViewBounds(true);
                iv.setMaxHeight(dp(160));
                box.addView(iv, new LinearLayout.LayoutParams(-1, -2));
                box.addView(T(hostContext, "尺寸 " + bmp.getWidth() + "x" + bmp.getHeight() + "  " + (f.length() / 1024) + "KB", 12, c("999999"), false));
            } catch (Throwable e) {
                box.addView(T(hostContext, "图片预览失败:" + e.getMessage(), 13, c("999999"), false));
            }
        } else if ("video".equals(type)) {
            try {
                boolean playable = favIsVideoFile(path);
                try {
                    android.media.MediaMetadataRetriever mmr = new android.media.MediaMetadataRetriever();
                    mmr.setDataSource(path);
                    android.graphics.Bitmap frame = mmr.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (frame == null) frame = mmr.getFrameAtTime(1000000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    mmr.release();
                    if (!playable) {
                        if (frame != null) {
                            android.widget.ImageView iv = new android.widget.ImageView(hostContext);
                            iv.setImageBitmap(frame);
                            iv.setAdjustViewBounds(true);
                            iv.setMaxHeight(dp(160));
                            box.addView(iv, new LinearLayout.LayoutParams(-1, -2));
                        }
                        box.addView(T(hostContext, (frame != null ? "视频首帧 " + frame.getWidth() + "x" + frame.getHeight() + "  " : "视频无首帧，") + (f.length() / 1024 / 1024) + "MB（无法在本机预览，仍可发送）", 12, c("999999"), false));
                        return;
                    }
                    box.addView(T(hostContext, "视频 " + (frame != null ? frame.getWidth() + "x" + frame.getHeight() + "  " : "") + (f.length() / 1024 / 1024) + "MB", 12, c("999999"), false));
                } catch (Throwable e) {
                    if (!playable) {
                        box.addView(T(hostContext, "视频 " + (f.length() / 1024 / 1024) + "MB（无法在本机预览，仍可发送）", 12, c("999999"), false));
                        return;
                    }
                }
                final android.widget.VideoView vvv = new android.widget.VideoView(hostContext);
                final Button vbtn = new Button(hostContext);
                vbtn.setText("▶ 播放");
                final android.widget.SeekBar vsb = new android.widget.SeekBar(hostContext);
                LinearLayout vctrl = new LinearLayout(hostContext);
                vctrl.setOrientation(LinearLayout.HORIZONTAL);
                vctrl.setGravity(Gravity.CENTER_VERTICAL);
                vctrl.addView(vbtn, new LinearLayout.LayoutParams(-2, dp(40)));
                LinearLayout.LayoutParams vsbLp = new LinearLayout.LayoutParams(0, -2, 1);
                vsbLp.leftMargin = dp(8);
                vctrl.addView(vsb, vsbLp);
                final android.widget.TextView vtime = makeTimeLabel();
                LinearLayout.LayoutParams vtimeLp = new LinearLayout.LayoutParams(-2, -2);
                vtimeLp.leftMargin = dp(8);
                vctrl.addView(vtime, vtimeLp);
                box.addView(vvv, new LinearLayout.LayoutParams(-1, dp(200)));
                box.addView(vctrl, new LinearLayout.LayoutParams(-1, -2));
                final Handler vh2 = new Handler(Looper.getMainLooper());
                final Runnable[] vtk = new Runnable[1];
                vtk[0] = new Runnable() {
                    public void run() {
                        try {
                            if (!vvv.isPlaying()) return;
                            int dur = vvv.getDuration();
                            if (dur > 0) { vsb.setMax(dur); vsb.setProgress(vvv.getCurrentPosition()); }
                            vtime.setText(fmtDuration(vvv.getCurrentPosition()) + " / " + fmtDuration(dur));
                            vh2.postDelayed(vtk[0], 500);
                        } catch (Throwable e) {}
                    }
                };
                vsb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(android.widget.SeekBar s, int prog, boolean fromUser) { if (fromUser) { try { vvv.seekTo(prog); } catch (Throwable e) {} } }
                    public void onStartTrackingTouch(android.widget.SeekBar s) {}
                    public void onStopTrackingTouch(android.widget.SeekBar s) {}
                });
                vbtn.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        try {
                            if (vvv.isPlaying()) { vvv.pause(); vbtn.setText("▶ 播放"); }
                            else { vvv.start(); vbtn.setText("⏸ 暂停"); vh2.postDelayed(vtk[0], 500); }
                        } catch (Throwable e) {}
                    }
                });
                vvv.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
                    public void onPrepared(android.media.MediaPlayer mp) { try { favFitVideoSize(vvv, mp, dp(200)); vvv.seekTo(1); } catch (Throwable e) {} }
                });
                vvv.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                    public void onCompletion(android.media.MediaPlayer mp) { try { vbtn.setText("▶ 播放"); vsb.setProgress(0); vtime.setText("00:00 / " + fmtDuration(mp.getDuration())); } catch (Throwable e) {} }
                });
                vvv.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                    public boolean onError(android.media.MediaPlayer mp, int what, int extra) { return true; }
                });
                vvv.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
                    public void onViewAttachedToWindow(View v) {}
                    public void onViewDetachedFromWindow(View v) { try { vvv.stopPlayback(); } catch (Throwable e) {} }
                });
                vvv.setVideoPath(path);
            } catch (Throwable e) {
                box.addView(T(hostContext, "视频预览失败:" + e.getMessage(), 13, c("999999"), false));
            }
        } else if ("localAudio".equals(type)) {
            try {
                box.addView(T(hostContext, "音频 " + (f.length() / 1024) + "KB", 13, c("999999"), false));
            } catch (Throwable e) {
                box.addView(T(hostContext, "音频 " + (f.length() / 1024) + "KB", 13, c("999999"), false));
            }
            try {
                final String ppath = path;
                final android.widget.SeekBar asb = new android.widget.SeekBar(hostContext);
                final android.widget.TextView atv = makeTimeLabel();
                LinearLayout arow = new LinearLayout(hostContext);
                arow.setOrientation(LinearLayout.HORIZONTAL);
                arow.setGravity(Gravity.CENTER_VERTICAL);
                arow.addView(asb, new LinearLayout.LayoutParams(0, -2, 1));
                LinearLayout.LayoutParams atvLp = new LinearLayout.LayoutParams(-2, -2);
                atvLp.leftMargin = dp(8);
                arow.addView(atv, atvLp);
                box.addView(arow, new LinearLayout.LayoutParams(-1, -2));
                asb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(android.widget.SeekBar s, int prog, boolean fromUser) { if (fromUser) { try { if (mpPlayer != null) mpPlayer.seekTo(prog); } catch (Throwable e) {} } }
                    public void onStartTrackingTouch(android.widget.SeekBar s) {}
                    public void onStopTrackingTouch(android.widget.SeekBar s) {}
                });
                final Button btnPlay = new Button(hostContext);
                btnPlay.setText("▶ 试听");
                btnPlay.setBackgroundColor(c("FFF3E0"));
                box.addView(btnPlay);
                btnPlay.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        try {
                            if (mpPlayer != null && ppath.equals(mpPlayingSrc)) {
                                stopAudioPreview();
                                btnPlay.setText("▶ 试听");
                                return;
                            }
                            if (mpPlayer != null) stopAudioPreview();
                            btnPlay.setText("准备中...");
                            btnPlay.setEnabled(false);
                            thumbPool().execute(new Runnable() {
                                public void run() {
                                    final String playPath = audioToPlayable(ppath, "preview_" + Integer.toHexString(ppath.hashCode()));
                                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                                        public void run() {
                                            btnPlay.setEnabled(true);
                                            if (playPath == null || playPath.isEmpty()) {
                                                toast("该音频格式无法播放");
                                                btnPlay.setText("▶ 试听");
                                                return;
                                            }
                                            try {
                                                stopAudioPreview();
                                                android.media.MediaPlayer p = new android.media.MediaPlayer();
                                                p.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
                                                p.setDataSource(playPath);
                                                p.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
                                                    public void onPrepared(android.media.MediaPlayer mp) {
                                                        try { mp.start(); } catch (Throwable e) {}
                                                    }
                                                });
                                                p.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                                                    public void onCompletion(android.media.MediaPlayer mp) {
                                                        stopAudioPreview();
                                                        btnPlay.setText("▶ 试听");
                                                    }
                                                });
                                                p.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                                                    public boolean onError(android.media.MediaPlayer mp, int what, int extra) {
                                                        toast("该音频格式无法播放");
                                                        stopAudioPreview();
                                                        btnPlay.setText("▶ 试听");
                                                        return true;
                                                    }
                                                });
                                                p.prepareAsync();
                                                mpPlayer = p;
                                                mpPlayingPath = playPath;
                                                mpPlayingSrc = ppath;
                                                btnPlay.setText("■ 停止");
                                                startAudioProgressTick(asb, atv, p);
                                            } catch (Throwable e) {
                                                toast("试听失败:" + e.getMessage());
                                                btnPlay.setText("▶ 试听");
                                            }
                                        }
                                    });
                                }
                            });
                        } catch (Throwable e) {
                            toast("试听失败:" + e.getMessage());
                        }
                    }
                });
            } catch (Throwable e) {
                logIf("试听按钮创建异常:" + e.getMessage());
            }
        } else {
            box.addView(T(hostContext, "文件 " + (f.length() / 1024) + "KB", 13, c("999999"), false));
        }
    } catch (Throwable e) {
        logIf("renderFilePreview异常:" + e.getMessage());
    }
}

void stopAudioPreview() {
    try {
        if (mpPlayer != null) {
            try { mpPlayer.stop(); } catch (Throwable e) {}
            try { mpPlayer.release(); } catch (Throwable e) {}
            mpPlayer = null;
        }
        mpPlayingPath = "";
        mpPlayingSrc = "";
    } catch (Throwable e) {}
}

// 毫秒时长格式化为 mm:ss 或 h:mm:ss（播放进度显示）
String fmtDuration(int ms) {
    if (ms < 0) ms = 0;
    int total = ms / 1000;
    int h = total / 3600;
    int m = (total % 3600) / 60;
    int s = total % 60;
    if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
    return String.format("%02d:%02d", m, s);
}

// 视频控制条右侧的"当前/总时长"文本
android.widget.TextView makeTimeLabel() {
    return T(hostContext, "00:00 / 00:00", 12, c("666666"), false);
}

// 音频试听进度: 进度条 + 时间文本, 随全局 mpPlayer 播放推进
void startAudioProgressTick(final android.widget.SeekBar sb, final android.widget.TextView tv, final android.media.MediaPlayer player) {
    try {
        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable[] r = new Runnable[1];
        r[0] = new Runnable() {
            public void run() {
                try {
                    if (mpPlayer != player) { try { sb.setProgress(0); tv.setText("00:00 / " + fmtDuration(sb.getMax())); } catch (Throwable e) {} return; }
                    int dur = player.getDuration();
                    int cur = player.getCurrentPosition();
                    if (dur > 0) { sb.setMax(dur); sb.setProgress(cur); }
                    tv.setText(fmtDuration(cur) + " / " + fmtDuration(dur));
                    h.postDelayed(r[0], 500);
                } catch (Throwable e) {}
            }
        };
        h.postDelayed(r[0], 300);
    } catch (Throwable e) { selfLog("音频进度条异常:" + e.getMessage()); }
}

// ==================== 音频格式兼容（预览/试听按真实类型分流） ====================
// 按真实文件类型返回 MediaPlayer 可播放路径: Silk 转 mp3; MP3/WAV/FLAC/OGG/M4A/MP4/AMR 直接播;
// 其它格式(PCM 等)先转 Silk 再转 mp3 兜底; 全失败回退原文件
String audioToPlayable(String src, String key) {
    String stage = "init";
    try {
        if (src == null || src.isEmpty()) return null;
        java.io.File sf = new java.io.File(src);
        if (!sf.exists() || sf.length() <= 0) return src;
        int ft = -1;
        stage = "getFileType";
        try { Object o = getFileType(src); if (o instanceof Number) ft = ((Number) o).intValue(); } catch (Throwable e) {}
        String lo = src.toLowerCase();
        if (ft <= 0) {
            if (lo.endsWith(".silk") || lo.endsWith(".slk")) ft = 1;
            else if (lo.endsWith(".mp3")) ft = 2;
            else if (lo.endsWith(".wav")) ft = 3;
            else if (lo.endsWith(".flac")) ft = 4;
            else if (lo.endsWith(".ogg")) ft = 5;
            else if (lo.endsWith(".pcm")) ft = 6;
            else if (lo.endsWith(".m4a")) ft = 7;
            else if (lo.endsWith(".mp4")) ft = 8;
            else if (lo.endsWith(".amr") || lo.endsWith(".aac") || lo.endsWith(".3gp")) ft = 2;
        }
        if (ft == 1) {
            stage = "silkToMp3";
            String out = favCacheDir() + "/" + safeAudioKey(key) + ".mp3";
            java.io.File of = new java.io.File(out);
            if (of.exists() && of.length() > 0) return out;
            try { silkToMp3(src, out, 24000); } catch (Throwable e) { selfLog("audioToPlayable silkToMp3(24000)异常:" + e.getMessage()); }
            if (!of.exists() || of.length() <= 0) { try { silkToMp3(src, out); } catch (Throwable e) {} }
            if (of.exists() && of.length() > 0) return out;
            return src;
        }
        if (ft == 2 || ft == 3 || ft == 4 || ft == 5 || ft == 7 || ft == 8) return src;
        stage = "autoToSilk";
        String tmpS = favCacheDir() + "/" + safeAudioKey(key) + ".tmp.silk";
        try { autoToSilk(src, tmpS, 24000); } catch (Throwable e) { selfLog("audioToPlayable autoToSilk异常:" + e.getMessage()); }
        java.io.File tf = new java.io.File(tmpS);
        if (tf.exists() && tf.length() > 0) return audioToPlayable(tmpS, key);
        return src;
    } catch (Throwable e) { selfLog("audioToPlayable异常@" + stage + " src=" + src + " " + e.getMessage()); }
    return src;
}

String safeAudioKey(String key) {
    if (key == null || key.isEmpty()) return "aud_" + System.currentTimeMillis();
    return key.replaceAll("[^0-9A-Za-z_]", "_");
}

// ==================== 系统文件管理器选择 ====================
String favCacheDir() {
    String base = pluginDir;
    if (base == null || base.isEmpty()) { try { base = hostContext.getCacheDir().getAbsolutePath(); } catch (Throwable e) { base = "/sdcard"; } }
    java.io.File d = new java.io.File(base + "/cache");
    if (!d.isDirectory()) d.mkdirs();
    return d.getAbsolutePath();
}

String[] mimesForLocalType(String type) {
    if ("localAudio".equals(type)) return new String[]{ "audio/*", "video/*" };
    if ("image1".equals(type) || "gif".equals(type)) return new String[]{ "image/*" };
    if ("video".equals(type)) return new String[]{ "video/*" };
    return new String[]{ "*/*" };
}

String extFromMime(String mime, String type) {
    if (mime != null) {
        String m = mime.toLowerCase();
        if (m.startsWith("audio")) {
            if (m.indexOf("mpeg") >= 0 || m.indexOf("mp3") >= 0) return ".mp3";
            if (m.indexOf("mp4") >= 0 || m.indexOf("m4a") >= 0 || m.indexOf("aac") >= 0) return ".m4a";
            if (m.indexOf("wav") >= 0) return ".wav";
            if (m.indexOf("ogg") >= 0) return ".ogg";
            if (m.indexOf("flac") >= 0) return ".flac";
            if (m.indexOf("amr") >= 0) return ".amr";
            return ".mp3";
        }
        if (m.startsWith("video")) {
            if (m.indexOf("quicktime") >= 0) return ".mov";
            if (m.indexOf("matroska") >= 0) return ".mkv";
            if (m.indexOf("webm") >= 0) return ".webm";
            if (m.indexOf("3gpp") >= 0) return ".3gp";
            return ".mp4";
        }
        if (m.startsWith("image")) {
            if (m.indexOf("jpeg") >= 0 || m.indexOf("jpg") >= 0) return ".jpg";
            if (m.indexOf("png") >= 0) return ".png";
            if (m.indexOf("gif") >= 0) return ".gif";
            if (m.indexOf("webp") >= 0) return ".webp";
            if (m.indexOf("bmp") >= 0) return ".bmp";
            return ".jpg";
        }
    }
    if ("video".equals(type)) return ".mp4";
    if ("localAudio".equals(type)) return ".mp3";
    if ("image1".equals(type) || "gif".equals(type)) return ".jpg";
    return "";
}

// 系统文件管理器返回 content://, 复制到插件 data/ 目录取得持久本地路径(规则会长期引用, 不能放会被清理的缓存)
String importPickedUri(android.content.Context ctx, android.net.Uri uri, String type) {
    try {
        if ("file".equals(uri.getScheme())) {
            String fp = uri.getPath();
            if (fp != null && new java.io.File(fp).exists()) return fp;
        }
    } catch (Throwable e) {}
    String name = null;
    try {
        android.database.Cursor c = ctx.getContentResolver().query(uri, null, null, null, null);
        if (c != null) {
            try {
                int ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (ni >= 0 && c.moveToFirst()) name = c.getString(ni);
            } catch (Throwable e) {}
            c.close();
        }
    } catch (Throwable e) {}
    String ext = "";
    if (name != null) {
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) ext = name.substring(dot).toLowerCase();
    }
    if (ext.isEmpty()) {
        String mime = null;
        try { mime = ctx.getContentResolver().getType(uri); } catch (Throwable e) {}
        ext = extFromMime(mime, type);
    }
    String base = pluginDir;
    if (base == null || base.isEmpty()) { try { base = hostContext.getCacheDir().getAbsolutePath(); } catch (Throwable e) { base = "/sdcard"; } }
    java.io.File dd = new java.io.File(base + "/data");
    if (!dd.isDirectory()) dd.mkdirs();
    String dest = dd.getAbsolutePath() + "/pick_" + System.currentTimeMillis() + ext;
    try {
        java.io.InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) return null;
        java.io.FileOutputStream out = new java.io.FileOutputStream(dest);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        out.flush();
        out.close();
        in.close();
        return dest;
    } catch (Throwable e) {
        selfLog("复制所选文件失败:" + e.getMessage());
        return null;
    }
}

void notifyFilePick(String path, String err) {
    java.util.function.Consumer cb = filePickCallback;
    filePickCallback = null;
    if (path == null) {
        if (err != null && !err.isEmpty()) toast(err);
        return;
    }
    if (cb != null) {
        try { cb.accept(path); } catch (Throwable e) { selfLog("文件选择回调异常:" + e.getMessage()); }
    } else {
        toast("已选择文件");
    }
}

void ensureFilePickHook() {
    if (filePickHookInstalled) return;
    try {
        Class actCls = Class.forName("android.app.Activity");
        Class intentCls = Class.forName("android.content.Intent");
        java.lang.reflect.Method m = actCls.getDeclaredMethod("onActivityResult", new Class[]{ Integer.TYPE, Integer.TYPE, intentCls });
        if (m == null) { selfLog("未找到 onActivityResult"); return; }
        Object handle = hookAfter(m, new java.util.function.Consumer() {
            public void accept(Object param) {
                try {
                    Object argsObj = getField(param, "args");
                    if (!(argsObj instanceof Object[])) return;
                    Object[] args = (Object[]) argsObj;
                    if (args.length < 3) return;
                    int requestCode = ((Integer) args[0]).intValue();
                    if (requestCode != FILE_PICK_REQ) return;
                    int resultCode = ((Integer) args[1]).intValue();
                    final android.content.Context ctx = (android.content.Context) getField(param, "thisObject");
                    android.content.Intent data = (args[2] instanceof android.content.Intent) ? (android.content.Intent) args[2] : null;
                    final android.net.Uri uri = (data == null) ? null : data.getData();
                    if (resultCode != android.app.Activity.RESULT_OK || uri == null) {
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            public void run() { notifyFilePick(null, null); }
                        });
                        return;
                    }
                    final String typ = pendingPickType;
                    new Thread(new Runnable() {
                        public void run() {
                            final String p = importPickedUri(ctx, uri, typ);
                            new Handler(Looper.getMainLooper()).post(new Runnable() {
                                public void run() { notifyFilePick(p, p == null ? "读取所选文件失败" : null); }
                            });
                        }
                    }).start();
                } catch (Throwable e) {
                    selfLog("文件选择回调异常:" + e.getMessage());
                }
            }
        });
        filePickHookHandle = handle;
        filePickHookInstalled = true;
        selfLog("文件选择Hook已安装");
    } catch (Throwable e) {
        selfLog("安装文件选择Hook失败:" + e.getMessage());
    }
}

void launchSystemFilePicker(final android.app.Activity act, final String type, final java.util.function.Consumer cb) {
    if (act == null) { selfLog("启动系统文件管理器失败@无窗口"); toast("当前无可用窗口，请稍后重试"); return; }
    try {
        ensureFilePickHook();
        pendingPickType = type;
        filePickCallback = cb;
        String[] mimes = mimesForLocalType(type);
        String mime = mimes.length == 1 ? mimes[0] : "*/*";
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        intent.setType(mime);
        if (mimes.length > 1) intent.putExtra(android.content.Intent.EXTRA_MIME_TYPES, mimes);
        intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            act.startActivityForResult(intent, FILE_PICK_REQ);
        } catch (Throwable e1) {
            android.content.Intent fb = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
            fb.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            fb.setType(mime);
            if (mimes.length > 1) fb.putExtra(android.content.Intent.EXTRA_MIME_TYPES, mimes);
            act.startActivityForResult(fb, FILE_PICK_REQ);
        }
    } catch (Throwable e) {
        selfLog("启动系统文件管理器失败:" + e.getMessage());
        toast("无法打开系统文件管理器");
    }
}

// ==================== 插件缓存目录统一 + 定时清理 ====================
// 临时文件统一放插件目录 cache/: 试听 mp3 保留 1 小时, 物化媒体保留 24 小时, 总量超 40 个删最旧
void cleanFavCacheIfDue() {
    long now = System.currentTimeMillis();
    if (now - lastFavCacheClean < 300000L) return;
    lastFavCacheClean = now;
    cleanFavCache(now);
}

void cleanFavCache(long now) {
    try {
        String base = pluginDir;
        if (base == null || base.isEmpty()) return;
        java.io.File dir = new java.io.File(base + "/cache");
        if (dir.isDirectory()) {
            deleteFavVoiceIn(dir, now, 3600000L);
            java.io.File media = new java.io.File(dir, "fav_media");
            if (media.isDirectory()) deleteOldFilesIn(media, now, 24 * 3600000L);
            List all = new ArrayList();
            collectFilesRec(dir, all);
            int n = all.size();
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    java.io.File fi = (java.io.File) all.get(i);
                    java.io.File fj = (java.io.File) all.get(j);
                    if (fj.lastModified() < fi.lastModified()) { Object t = all.get(i); all.set(i, all.get(j)); all.set(j, t); }
                }
            }
            for (int i = 0; i < n - 40; i++) { try { ((java.io.File) all.get(i)).delete(); } catch (Throwable e) {} }
        }
        // 兼容旧版残留在插件根目录的缓存
        java.io.File root = new java.io.File(base);
        deleteFavVoiceIn(root, now, 3600000L);
        java.io.File oldMedia = new java.io.File(base + "/fav_media");
        if (oldMedia.isDirectory()) deleteOldFilesIn(oldMedia, now, 24 * 3600000L);
        // 本地音频转码中间产物 data/voice_*.silk 与 data/wav24_*.wav 保留 1 小时
        java.io.File dataDir = new java.io.File(base + "/data");
        if (dataDir.isDirectory()) {
            deleteOldNamedIn(dataDir, now, 3600000L, "voice_", ".silk");
            deleteOldNamedIn(dataDir, now, 3600000L, "wav24_", ".wav");
        }
    } catch (Throwable e) { selfLog("cleanFavCache异常:" + e.getMessage()); }
}

void deleteFavVoiceIn(java.io.File dir, long now, long keep) {
    try {
        java.io.File[] fs = dir.listFiles();
        if (fs == null) return;
        int removed = 0;
        for (int i = 0; i < fs.length; i++) {
            java.io.File f = fs[i];
            if (f == null || !f.isFile()) continue;
            String n = f.getName();
            if (n == null || !n.startsWith("fav_voice_")) continue;
            if (now - f.lastModified() > keep) { try { if (f.delete()) removed++; } catch (Throwable e) {} }
        }
        if (removed > 0) selfLog("清理收藏语音缓存 " + removed + " 个 dir=" + dir.getAbsolutePath());
    } catch (Throwable e) {}
}

void deleteOldFilesIn(java.io.File dir, long now, long keep) {
    try {
        java.io.File[] fs = dir.listFiles();
        if (fs == null) return;
        int removed = 0;
        for (int i = 0; i < fs.length; i++) {
            java.io.File f = fs[i];
            if (f == null) continue;
            if (f.isDirectory()) { deleteOldFilesIn(f, now, keep); removeEmptyDirs(f); continue; }
            if (now - f.lastModified() > keep) { try { if (f.delete()) removed++; } catch (Throwable e) {} }
        }
        if (removed > 0) selfLog("清理缓存文件 " + removed + " 个 dir=" + dir.getAbsolutePath());
    } catch (Throwable e) {}
}

void deleteOldNamedIn(java.io.File dir, long now, long keep, String prefix, String suffix) {
    try {
        java.io.File[] fs = dir.listFiles();
        if (fs == null) return;
        int removed = 0;
        for (int i = 0; i < fs.length; i++) {
            java.io.File f = fs[i];
            if (f == null || !f.isFile()) continue;
            String n = f.getName();
            if (n == null || !n.startsWith(prefix) || !n.endsWith(suffix)) continue;
            if (now - f.lastModified() > keep) { try { if (f.delete()) removed++; } catch (Throwable e) {} }
        }
        if (removed > 0) selfLog("清理转码中间文件 " + removed + " 个 prefix=" + prefix + " dir=" + dir.getAbsolutePath());
    } catch (Throwable e) {}
}

void collectFilesRec(java.io.File dir, List out) {
    try {
        java.io.File[] fs = dir.listFiles();
        if (fs == null) return;
        for (int i = 0; i < fs.length; i++) {
            if (fs[i] == null) continue;
            if (fs[i].isDirectory()) collectFilesRec(fs[i], out);
            else out.add(fs[i]);
        }
    } catch (Throwable e) {}
}

void removeEmptyDirs(java.io.File dir) {
    try {
        java.io.File[] fs = dir.listFiles();
        if (fs != null && fs.length == 0) { try { dir.delete(); } catch (Throwable e) {} }
    } catch (Throwable e) {}
}

boolean isGifFile(String path) {
    try {
        java.io.File f = new java.io.File(path);
        if (!f.exists()) return false;
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        byte[] b = new byte[3];
        int n = in.read(b);
        in.close();
        if (n >= 3 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return true;
    } catch (Throwable e) {}
    return false;
}

java.util.concurrent.ExecutorService thumbPool() {
    if (thumbPoolField == null) {
        thumbPoolField = java.util.concurrent.Executors.newFixedThreadPool(3);
    }
    return thumbPoolField;
}

void loadFileThumb(final android.widget.ImageView iv, final String type, final String path) {
    thumbPool().execute(new Runnable() {
        public void run() {
            final android.graphics.Bitmap bmp = genThumb(type, path);
            if (bmp == null) return;
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    try {
                        if (iv != null && iv.getParent() != null) {
                            iv.setImageBitmap(bmp);
                        }
                    } catch (Throwable e) {}
                }
            });
        }
    });
}

android.graphics.Bitmap genThumb(String type, String path) {
    try {
        boolean isAudio = "localAudio".equals(type)
                || ("file".equals(type) && matchExt("localAudio", path));
        if (isAudio) {
            int size = dp(44);
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(b);
            android.graphics.Paint p = new android.graphics.Paint();
            p.setAntiAlias(true);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(c("FFF3E0"));
            cv.drawRect(0, 0, size, size, p);
            p.setColor(c("FF8C00"));
            float r = size * 0.13f;
            float cx = size * 0.42f;
            float cy = size * 0.68f;
            cv.drawCircle(cx, cy, r, p);
            p.setStrokeWidth(size * 0.09f);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            cv.drawLine(cx, cy - r * 0.7f, cx, cy - 3.2f * r, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            android.graphics.Path fp = new android.graphics.Path();
            fp.moveTo(cx, cy - 3.2f * r);
            fp.lineTo(cx + 2.6f * r, cy - 2.4f * r);
            fp.lineTo(cx, cy - 1.7f * r);
            fp.close();
            cv.drawPath(fp, p);
            return b;
        }
        if ("image1".equals(type) || "gif".equals(type)) {
            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inSampleSize = 4;
            return android.graphics.BitmapFactory.decodeFile(path, opts);
        }
        if ("video".equals(type)) {
            android.media.MediaMetadataRetriever mmr = new android.media.MediaMetadataRetriever();
            try {
                mmr.setDataSource(path);
                android.graphics.Bitmap frame = mmr.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame == null) frame = mmr.getFrameAtTime(1000000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                return frame;
            } finally {
                try { mmr.release(); } catch (Throwable e) {}
            }
        }
    } catch (Throwable e) {
        logIf("genThumb异常:" + e.getMessage());
    }
    return null;
}

// ==================== 网络GIF在线选择 ====================
String emojiCachePath(String url) {
    try {
        String base = cacheDir;
        if (base == null || base.isEmpty()) base = "/sdcard";
        java.io.File dir = new java.io.File(base + "/emojisearch");
        if (!dir.exists()) dir.mkdirs();
        return dir.getAbsolutePath() + "/" + (Math.abs(url.hashCode()) % 100000000) + ".img";
    } catch (Throwable e) {
        return "/sdcard/emoji_" + System.currentTimeMillis() + ".img";
    }
}

void selectEmojiItem(LinearLayout grid, android.widget.ImageView target) {
    try {
        for (int i = 0; i < grid.getChildCount(); i++) {
            View rowV = grid.getChildAt(i);
            if (rowV instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) rowV;
                for (int j = 0; j < row.getChildCount(); j++) {
                    try { row.getChildAt(j).setBackgroundDrawable(roundedBg(8, c("F0F0F0"))); } catch (Throwable e) {}
                }
            }
        }
        target.setBackgroundDrawable(roundedBg(8, c("4C8BFF")));
    } catch (Throwable e) {}
}

void renderEmojiGrid(final LinearLayout grid, final List<String> thumbs, final int my, final String[] selUrl, final Dialog d, final int[] seq) {
    try {
        LinearLayout row = null;
        for (int i = 0; i < thumbs.size(); i++) {
            String url = thumbs.get(i);
            if (i % 3 == 0) {
                row = new LinearLayout(hostContext);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            android.widget.ImageView iv = new android.widget.ImageView(hostContext);
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            iv.setLayoutParams(new LinearLayout.LayoutParams(0, dp(92), 1));
            iv.setPadding(dp(2), dp(2), dp(2), dp(2));
            iv.setBackgroundDrawable(roundedBg(8, c("F0F0F0")));
            row.addView(iv);
            addEmojiCell(grid, iv, url, my, selUrl, d, seq);
        }
    } catch (Throwable e) {
        logIf("renderEmojiGrid异常:" + e.getMessage());
    }
}

void renderEmojiPreview(final android.widget.ImageView iv, final String path) {
    try {
        boolean gifBig = false;
        try { gifBig = new java.io.File(path).length() > 800 * 1024; } catch (Throwable e) {}
        if (isGifFile(path) && !gifBig && android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                java.io.File f = new java.io.File(path);
                android.graphics.ImageDecoder.Source src = android.graphics.ImageDecoder.createSource(f);
                android.graphics.drawable.Drawable d = android.graphics.ImageDecoder.decodeDrawable(src);
                if (d instanceof android.graphics.drawable.AnimatedImageDrawable) {
                    iv.setImageDrawable(d);
                    try { ((android.graphics.drawable.AnimatedImageDrawable) d).start(); } catch (Throwable e) {}
                } else {
                    iv.setImageDrawable(d);
                }
                return;
            } catch (Throwable e) {
                logIf("GIF动画解码失败,回退静态:" + e.getMessage());
            }
        }
        android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
        opts.inSampleSize = 2;
        android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(path, opts);
        if (bmp != null) iv.setImageBitmap(bmp);
    } catch (Throwable e) {
        logIf("renderEmojiPreview异常:" + e.getMessage());
    }
}

void addEmojiCell(final LinearLayout grid, final android.widget.ImageView iv, final String url, final int my, final String[] selUrl, final Dialog d, final int[] seq) {
    try {
        iv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selectEmojiItem(grid, iv);
                selUrl[0] = url;
            }
        });
        thumbPool().execute(new Runnable() {
            public void run() {
                try {
                    String path = emojiCachePath(url);
                    java.io.File f = new java.io.File(path);
                    if (!f.exists()) downloadFile(url, path, 15000);
                    scheduleHandler.post(new Runnable() {
                        public void run() {
                            try {
                                if (my != seq[0] || !d.isShowing()) return;
                                renderEmojiPreview(iv, path);
                            } catch (Throwable e) {}
                        }
                    });
                } catch (Throwable e) {}
            }
        });
    } catch (Throwable e) {}
}

List<String> parseDoutupkImages(String html) {
    List<String> out = new ArrayList<String>();
    try {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("data-original=\"(http[^\"]+)\"");
        java.util.regex.Matcher m = p.matcher(html);
        while (m.find()) {
            String u = m.group(1);
            if (u == null || u.isEmpty()) continue;
            u = u.replace("http://", "https://");
            if (!u.startsWith("http") || out.contains(u)) continue;
            out.add(u);
        }
    } catch (Throwable e) {
        logIf("parseDoutupkImages异常:" + e.getMessage());
    }
    return out;
}

void doEmojiSearch(final String kw, final int page, final int my, final LinearLayout grid, final TextView tvStatus, final Button btnMore, final String[] selUrl, final Dialog d, final int[] seq) {
    thumbPool().execute(new Runnable() {
        public void run() {
            String body = null;
            try {
                String url = "https://www.doutupk.com/search?type=photo&more=1&keyword=" + java.net.URLEncoder.encode(kw, "UTF-8") + "&page=" + page;
                body = httpGet(url, 15000);
            } catch (Throwable e) {}
            final String resp = body;
            scheduleHandler.post(new Runnable() {
                public void run() {
                    if (my != seq[0] || !d.isShowing()) return;
                    if (resp == null || resp.isEmpty()) {
                        tvStatus.setText("搜索失败，请检查网络或稍后重试");
                        return;
                    }
                    try {
                        List<String> thumbs = parseDoutupkImages(resp);
                        if (thumbs.isEmpty()) {
                            tvStatus.setText("没有找到相关表情，换个关键词试试");
                            btnMore.setVisibility(android.view.View.GONE);
                            return;
                        }
                        tvStatus.setText("斗图啦 第 " + page + " 页，共 " + thumbs.size() + " 个");
                        renderEmojiGrid(grid, thumbs, my, selUrl, d, seq);
                        btnMore.setVisibility(android.view.View.VISIBLE);
                        btnMore.setTag(new Integer(page + 1));
                    } catch (Throwable e) {
                        tvStatus.setText("解析结果失败:" + e.getMessage());
                    }
                }
            });
        }
    });
}

void showEmojiSearch(final EditText etUrl) {
    try {
        final android.app.Activity act = uiAct();
        if (act == null) {
            toast("当前无可用窗口，请稍后重试");
            return;
        }
        final Dialog d = new Dialog(act);
        styleDialog(d);
        LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundDrawable(roundedBg(32, -1));
        root.addView(dialogTitle("搜索表情"));
        root.addView(SP(hostContext, 6));
        root.addView(T(hostContext, "斗图啦在线表情，点选后点\"使用此表情\"填入地址（GIF/图片）", 12, c("888888"), false));
        root.addView(SP(hostContext, 8));
        LinearLayout kwRow = new LinearLayout(hostContext);
        kwRow.setOrientation(LinearLayout.HORIZONTAL);
        final EditText etKw = new EditText(hostContext);
        etKw.setHint("输入表情关键词，如: 哭、大笑、狗");
        etKw.setSingleLine(true);
        kwRow.addView(etKw, new LinearLayout.LayoutParams(0, -2, 1));
        Button btnSearch = new Button(hostContext);
        btnSearch.setText("搜索");
        kwRow.addView(btnSearch);
        root.addView(kwRow);
        final TextView tvStatus = T(hostContext, "", 12, c("999999"), false);
        root.addView(tvStatus);
        final ScrollView sv = new ScrollView(hostContext);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(320)));
        final LinearLayout grid = new LinearLayout(hostContext);
        grid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(grid);
        root.addView(sv);
        final Button btnMore = new Button(hostContext);
        btnMore.setText("加载更多");
        btnMore.setVisibility(android.view.View.GONE);
        root.addView(btnMore);
        root.addView(SP(hostContext, 8));
        LinearLayout foot = new LinearLayout(hostContext);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        Button btnUse = new Button(hostContext);
        btnUse.setText("使用此表情");
        Button btnCancel = new Button(hostContext);
        btnCancel.setText("取消");
        foot.addView(btnUse, new LinearLayout.LayoutParams(0, -2, 1));
        foot.addView(btnCancel, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(foot);

        final String[] selUrl = {null};
        final int[] seq = {0};

        btnSearch.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String kw = etKw.getText().toString().trim();
                if (kw.isEmpty()) { toast("请输入关键词"); return; }
                seq[0]++;
                final int my = seq[0];
                grid.removeAllViews();
                selUrl[0] = null;
                tvStatus.setText("加载中...");
                btnMore.setVisibility(android.view.View.GONE);
                doEmojiSearch(kw, 0, my, grid, tvStatus, btnMore, selUrl, d, seq);
            }
        });
        btnMore.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String kw = etKw.getText().toString().trim();
                if (kw.isEmpty()) return;
                final int my = seq[0];
                Object tag = btnMore.getTag();
                int page = (tag instanceof Integer) ? ((Integer) tag).intValue() : 2;
                btnMore.setVisibility(android.view.View.GONE);
                doEmojiSearch(kw, page, my, grid, tvStatus, btnMore, selUrl, d, seq);
            }
        });
        btnUse.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (selUrl[0] == null) { toast("请先点选一个表情"); return; }
                if (etUrl != null) etUrl.setText(selUrl[0]);
                toast("已填入表情地址，保存即可生效");
                safeDismiss(d);
            }
        });
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(d); }
        });

        d.setContentView(root);
        d.show();
    } catch (Throwable e) {
        toast("表情搜索打开失败:" + e.getMessage());
    }
}

// ==================== 微信收藏选择 ====================
void installFavoriteDataHook() {
    try {
        if (favDataHookInstalled) return;
        favDataHookInstalled = true;
        Object members = findMemberList("MicroMsg.FavoriteAdapter");
        if (!(members instanceof List)) {
            return;
        }
        java.lang.reflect.Method target = null;
        List mL = (List) members;
        for (Object o : mL) {
            if (!(o instanceof java.lang.reflect.Method)) continue;
            java.lang.reflect.Method m = (java.lang.reflect.Method) o;
            Class[] pts = m.getParameterTypes();
            if (pts.length == 1 && "java.util.List".equals(pts[0].getName()) && "void".equals(m.getReturnType().getName())) {
                target = m;
                break;
            }
        }
        if (target == null) return;
        hookAfter(target, new java.util.function.Consumer() {
            public void accept(Object param) {
                try {
                    Object argsObj = getField(param, "args");
                    if (!(argsObj instanceof Object[])) return;
                    Object[] argsArr = (Object[]) argsObj;
                    Object listObj = argsArr.length > 0 ? argsArr[0] : null;
                    if (!(listObj instanceof List)) {
                        selfLog("favhook: args非List=" + (listObj == null ? "null" : listObj.getClass().getName()));
                        return;
                    }
                    List items = (List) listObj;
                    if (items.isEmpty()) return;
                    int total = items.size();
                    int ok = 0;
                    for (int i = 0; i < total; i++) {
                        try {
                            Object item = items.get(i);
                            if (item == null) continue;
                            Object favProto = null;
                            try { favProto = getField(item, "field_favProto"); } catch (Throwable e) { continue; }
                            if (favProto == null) continue;
                            Object dataObj = null;
                            try { dataObj = invokeMethod(favProto, "getData"); } catch (Throwable e) { continue; }
                            if (!(dataObj instanceof byte[])) continue;
                            byte[] data = (byte[]) dataObj;
                            String[] ex = favExtractLite(data);
                            if (ex == null) continue;
                            String lid = ex[1];
                            if (lid == null || lid.isEmpty() || "0".equals(lid)) continue;
                            boolean dup = false;
                            for (int k = 0; k < favHookItems.size(); k++) {
                                String[] e2 = (String[]) favHookItems.get(k);
                                if (e2 != null && lid.equals(e2[1])) { dup = true; break; }
                            }
                            if (dup) continue;
                            favHookItems.add(ex);
                            ok++;
                        } catch (Throwable e) { }
                    }
                } catch (Throwable e) { }
            }
        });
    } catch (Throwable e) {
        favDataHookInstalled = false;
    }
}

String favTypeName(String t) {
    if (t == null) return "收藏";
    if ("1".equals(t)) return "文字";
    if ("2".equals(t)) return "图片";
    if ("3".equals(t)) return "语音";
    if ("4".equals(t)) return "视频";
    if ("5".equals(t)) return "链接";
    if ("8".equals(t)) return "文件";
    if ("14".equals(t)) return "聊天记录";
    return "收藏";
}

String[] favExtractLite(byte[] data) {
    try {
        if (data == null || data.length <= 0 || data.length > 4 * 1024 * 1024) return null;
        String title = "";
        long type = 0;
        long localId = 0;
        int p = 0;
        byte[] f1 = null;
        while (p < data.length) {
            long[] r = readVarintL(data, p);
            long tagL = r[0]; p = (int) r[1];
            int tag = (int) tagL;
            int f = tag >> 3;
            int w = tag & 7;
            if (f <= 0 || w > 5 || p > data.length) break;
            if (w == 2) {
                long[] r2 = readVarintL(data, p);
                long lnL = r2[0];
                int s2 = (int) r2[1];
                int ln = (int) lnL;
                if (ln < 0 || ln > data.length - s2 || ln > 4 * 1024 * 1024) break;
                if (f == 1) {
                    f1 = new byte[ln];
                    System.arraycopy(data, s2, f1, 0, ln);
                } else if (f == 7) {
                    byte[] sub = new byte[ln];
                    System.arraycopy(data, s2, sub, 0, ln);
                    try { title = new String(sub, "UTF-8"); } catch (Throwable e) { }
                }
                p = s2 + ln;
            } else if (w == 0) {
                long[] r2 = readVarintL(data, p); p = (int) r2[1];
            } else if (w == 1) { p += 8; }
            else if (w == 5) { p += 4; }
            else break;
        }
        if (f1 != null) {
            int q = 0;
            while (q < f1.length) {
                long[] r = readVarintL(f1, q);
                long tagL = r[0]; q = (int) r[1];
                int tag = (int) tagL;
                int f = tag >> 3;
                int w = tag & 7;
                if (f <= 0 || w > 5 || q > f1.length) break;
                if (w == 0) {
                    long[] r2 = readVarintL(f1, q);
                    long v = r2[0];
                    q = (int) r2[1];
                    if (f == 1) type = v;
                    else if (f == 6) localId = v;
                } else if (w == 2) {
                    long[] r2 = readVarintL(f1, q);
                    long lnL = r2[0];
                    int s2 = (int) r2[1];
                    int ln = (int) lnL;
                    if (ln < 0 || ln > f1.length - s2) break;
                    q = s2 + ln;
                } else if (w == 1) { q += 8; }
                else if (w == 5) { q += 4; }
                else break;
            }
        }
        return new String[]{ title, String.valueOf(localId), String.valueOf(type) };
    } catch (Throwable e) {
        return null;
    }
}

long[] readVarintL(byte[] b, int pos) {
    long v = 0;
    int shift = 0;
    while (pos < b.length) {
        int x = b[pos++] & 0xFF;
        v |= (long)(x & 0x7F) << shift;
        if ((x & 0x80) == 0) break;
        shift += 7;
        if (shift > 63) break;
    }
    return new long[]{ v, pos };
}

String strOf(Object o) {
    return o == null ? "" : String.valueOf(o);
}

// 发布版模块方法名会被 R8 混淆：只有被 keep 的入口可用。
// WeChatApis.media() 可用（WeChatApis 整体 keep），但返回的 WeChatMediaApi 方法名已混淆；
// dexFinder（DexFinder 整体 keep）字段名保留，因此收藏媒体统一走 DexFinder + KavaReflector。
Object favDexStorage() {
    try {
        if (favStorageCache != null) return favStorageCache;
        Object finder = dexFinder;
        if (finder == null) { selfLog("favDexStorage:dexFinder为空"); return null; }
        invokeMethod(finder, "resolveFavoriteApi");
        Object svcCls = getField(finder, "favoriteServiceClass");
        Object resolver = getField(finder, "favoriteServiceResolverMethod");
        Object getter = getField(finder, "favoriteStorageGetterMethod");
        if (svcCls == null || resolver == null || getter == null) {
            selfLog("favDexStorage:字段缺失 svc=" + svcCls + " resolver=" + resolver + " getter=" + getter);
            return null;
        }
        Object service = KavaReflector.invoke((java.lang.reflect.Method) resolver, null, svcCls);
        if (service == null) { selfLog("favDexStorage:service为空"); return null; }
        Object st = KavaReflector.invoke((java.lang.reflect.Method) getter, service);
        if (st != null) favStorageCache = st;
        return st;
    } catch (Throwable e) { selfLog("favDexStorage异常:" + e); return null; }
}

Object favDexGet(long lid) {
    try {
        Object finder = dexFinder;
        if (finder == null) { selfLog("favDexGet:dexFinder为空"); return null; }
        invokeMethod(finder, "resolveFavoriteApi");
        Object storage = favDexStorage();
        if (storage == null) { selfLog("favDexGet:storage为空 lid=" + lid); return null; }
        // 优先复用上次命中的方法（原生方法名被混淆，只能靠缓存记住）
        if (favGetMethodCache != null) {
            Object cached = null;
            try { cached = KavaReflector.invoke(favGetMethodCache, storage, Long.valueOf(lid)); }
            catch (Throwable e) { cached = null; }
            if (cached != null) return cached;
            favGetMethodCache = null;
        }
        Object itemClsObj = getField(finder, "favoriteItemClass");
        Class itemCls = (itemClsObj instanceof Class) ? (Class) itemClsObj : null;
        // 参考 WeChatFavoriteApi.loadFavoriteNative：favoriteGetMethod 可能挑错，遍历 storage 上所有 (long)->收藏项 的方法逐个尝试
        List cands = new ArrayList();
        Object getM = getField(finder, "favoriteGetMethod");
        if (getM != null) cands.add(getM);
        Class sc = storage.getClass();
        int guard = 0;
        while (sc != null && sc != Object.class && guard < 6) {
            List ms = KavaReflector.declaredMethods(sc);
            for (int i = 0; i < ms.size(); i++) {
                java.lang.reflect.Method mm = (java.lang.reflect.Method) ms.get(i);
                if (java.lang.reflect.Modifier.isStatic(mm.getModifiers())) continue;
                Class[] p = mm.getParameterTypes();
                if (p.length != 1 || p[0] != long.class) continue;
                if (itemCls != null && !itemCls.isAssignableFrom(mm.getReturnType())) continue;
                if (!cands.contains(mm)) cands.add(mm);
            }
            sc = sc.getSuperclass();
            guard++;
        }
        StringBuilder dbg = new StringBuilder();
        for (int i = 0; i < cands.size() && i < 12; i++) {
            java.lang.reflect.Method mm = (java.lang.reflect.Method) cands.get(i);
            Object fav = null;
            try { fav = KavaReflector.invoke(mm, storage, Long.valueOf(lid)); }
            catch (Throwable e) { dbg.append(mm.getName()).append(":err "); continue; }
            if (fav == null) { dbg.append(mm.getName()).append(":null "); continue; }
            favGetMethodCache = mm;
            return fav;
        }
        if (favGetFailLog.add(Long.valueOf(lid))) {
            selfLog("favDexGet 全失败 lid=" + lid + " storage=" + storage.getClass().getName() + " itemCls=" + (itemCls == null ? "null" : itemCls.getName()) + " 候选=" + cands.size() + " " + dbg);
        }
        return null;
    } catch (Throwable e) { selfLog("favDexGet异常 lid=" + lid + " " + e); return null; }
}

// 递归收集对象图中的路径型字符串
void favCollectPaths(Object src, java.util.IdentityHashMap seen, List out, int depth) {
    if (src == null || depth > 6) return;
    if (src instanceof String) {
        String s = (String) src;
        if (s.length() >= 4 && (s.indexOf('/') >= 0 || s.indexOf("://") >= 0)) out.add(s);
        return;
    }
    if (src instanceof Object[]) {
        Object[] arr = (Object[]) src;
        for (int i = 0; i < arr.length; i++) favCollectPaths(arr[i], seen, out, depth + 1);
        return;
    }
    if (src.getClass().isArray()) return;
    if (src instanceof java.util.Collection) {
        java.util.Iterator it = ((java.util.Collection) src).iterator();
        int guard = 0;
        while (it.hasNext() && guard < 300) { favCollectPaths(it.next(), seen, out, depth + 1); guard++; }
        return;
    }
    if (src instanceof Number || src instanceof Boolean || src instanceof Character) return;
    String cn = src.getClass().getName();
    boolean sys = cn.startsWith("java.") || cn.startsWith("android.");
    boolean vfs = cn.indexOf(".vfs.") >= 0;
    if (!sys || vfs || src instanceof java.io.File) {
        String ts = null;
        try { ts = src.toString(); } catch (Throwable e) {}
        if (ts != null && ts.length() >= 4 && ts.length() < 512 && ts.indexOf('<') < 0 && ts.indexOf('>') < 0 && (ts.indexOf('/') >= 0 || ts.indexOf("://") >= 0)) out.add(ts);
    }
    if (sys) return;
    if (seen.containsKey(src)) return;
    seen.put(src, Boolean.TRUE);
    Class cur = src.getClass();
    int g = 0;
    while (cur != null && cur != Object.class && g < 6) {
        List fs = KavaReflector.declaredFields(cur);
        for (int i = 0; i < fs.size(); i++) {
            java.lang.reflect.Field f = (java.lang.reflect.Field) fs.get(i);
            try {
                if (f.getType().isPrimitive()) continue;
                favCollectPaths(KavaReflector.readField(f, src), seen, out, depth + 1);
            } catch (Throwable e) {}
        }
        cur = cur.getSuperclass();
        g++;
    }
}

// 收藏 protobuf 内的首个数据项
Object favFirstDataItem(Object proto) {
    try {
        if (proto == null) return null;
        Class cur = proto.getClass();
        while (cur != null && cur != Object.class) {
            List fs = KavaReflector.declaredFields(cur);
            for (int i = 0; i < fs.size(); i++) {
                java.lang.reflect.Field f = (java.lang.reflect.Field) fs.get(i);
                if (!java.util.Collection.class.isAssignableFrom(f.getType())) continue;
                Object v = KavaReflector.readField(f, proto);
                if (v instanceof java.util.Collection) {
                    java.util.Iterator it = ((java.util.Collection) v).iterator();
                    while (it.hasNext()) { Object o = it.next(); if (o != null) return o; }
                }
            }
            cur = cur.getSuperclass();
        }
    } catch (Throwable e) {}
    return null;
}

Class favVfsClass(String name) {
    try { return classLoader.loadClass(name); } catch (Throwable e) { return null; }
}

// 微信收藏媒体多存于 VFS，路径未必是真实文件，需走 com.tencent.mm.vfs 判断/读取
boolean favVfsExists(String path) {
    try {
        if (path == null || path.isEmpty()) return false;
        String[] names = { "com.tencent.mm.vfs.w6", "com.tencent.mm.vfs.p6" };
        for (int n = 0; n < names.length; n++) {
            Class c = favVfsClass(names[n]);
            if (c == null) continue;
            List ms = KavaReflector.declaredMethods(c);
            for (int i = 0; i < ms.size(); i++) {
                java.lang.reflect.Method m = (java.lang.reflect.Method) ms.get(i);
                if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                String mn = m.getName();
                if (!(mn.equals("j") || mn.equals("k"))) continue;
                Class[] p = m.getParameterTypes();
                if (p.length != 1 || p[0] != String.class) continue;
                Object v = KavaReflector.invoke(m, null, path);
                if (v instanceof Boolean) { if (((Boolean) v).booleanValue()) return true; }
                else if (v instanceof Number) { if (((Number) v).longValue() > 0L) return true; }
            }
        }
    } catch (Throwable e) {}
    return false;
}

java.io.InputStream favVfsOpen(String path) {
    try {
        if (path == null || path.isEmpty()) return null;
        String[] names = { "com.tencent.mm.vfs.w6", "com.tencent.mm.vfs.p6" };
        for (int n = 0; n < names.length; n++) {
            Class c = favVfsClass(names[n]);
            if (c == null) continue;
            List ms = KavaReflector.declaredMethods(c);
            java.lang.reflect.Method fallback = null;
            for (int i = 0; i < ms.size(); i++) {
                java.lang.reflect.Method m = (java.lang.reflect.Method) ms.get(i);
                if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                if (m.getReturnType() != java.io.InputStream.class) continue;
                Class[] p = m.getParameterTypes();
                if (p.length != 1 || p[0] != String.class) continue;
                String mn = m.getName();
                if (mn.equals("E") || mn.equals("F")) {
                    Object s = KavaReflector.invoke(m, null, path);
                    if (s instanceof java.io.InputStream) return (java.io.InputStream) s;
                }
                if (fallback == null) fallback = m;
            }
            if (fallback != null) {
                Object s = KavaReflector.invoke(fallback, null, path);
                if (s instanceof java.io.InputStream) return (java.io.InputStream) s;
            }
        }
    } catch (Throwable e) {}
    return null;
}

boolean favVfsCopy(String path, String dest) {
    java.io.InputStream in = null;
    java.io.FileOutputStream fos = null;
    try {
        in = favVfsOpen(path);
        if (in == null) return false;
        fos = new java.io.FileOutputStream(dest);
        byte[] buf = new byte[8192];
        while (true) {
            int r = in.read(buf);
            if (r <= 0) break;
            fos.write(buf, 0, r);
        }
        return true;
    } catch (Throwable e) {
        return false;
    } finally {
        try { if (fos != null) fos.close(); } catch (Throwable e) {}
        try { if (in != null) in.close(); } catch (Throwable e) {}
    }
}

boolean favPathUsable(String s) {
    try {
        if (s == null || s.length() < 4) return false;
        java.io.File f = new java.io.File(s);
        if (f.isFile() && f.length() > 0L) return true;
        return favVfsExists(s);
    } catch (Throwable e) { return false; }
}

// 把路径（真实文件或 VFS）落地成本地可读文件，返回本地路径
String favMaterializePath(String path, String fallbackExt) {
    try {
        if (path == null || path.length() < 4) return null;
        java.io.File f = new java.io.File(path);
        if (f.isFile() && f.length() > 0L) return path;
        java.io.File dir = new java.io.File(favCacheDir() + "/fav_media");
        if (!dir.isDirectory()) dir.mkdirs();
        String ext = "";
        int dot = path.lastIndexOf('.');
        if (dot >= 0 && dot < path.length() - 1) ext = path.substring(dot + 1).toLowerCase();
        if (ext.isEmpty() || ext.length() > 8) ext = fallbackExt;
        String dest = dir.getAbsolutePath() + "/fav_" + Integer.toHexString(path.hashCode()) + "." + ext;
        java.io.File df = new java.io.File(dest);
        if (df.isFile() && df.length() > 0L) return dest;
        if (favVfsCopy(path, dest) && df.isFile() && df.length() > 0L) return dest;
    } catch (Throwable e) {}
    return null;
}

// data 对象上的静态 (data)->String 路径方法（原生 getPath 系列，方法名被混淆，只能按签名找）
List favDataPaths(Object data) {
    List out = new ArrayList();
    try {
        if (data == null) return out;
        java.util.IdentityHashMap seenM = new java.util.IdentityHashMap();
        favScanPathMethods(data, data, out, seenM);
        Object st = null;
        try { st = favDexStorage(); } catch (Throwable e) {}
        if (st != null && st != data) favScanPathMethods(st, data, out, seenM);
    } catch (Throwable e) { selfLog("favDataPaths异常:" + e); }
    return out;
}

// 扫描 owner 类及其父类上所有返回 String 的方法（静态(data)/实例()/实例(data)），调用后收集像路径的返回值
void favScanPathMethods(Object owner, Object data, List out, java.util.IdentityHashMap seenM) {
    try {
        Class dc = data.getClass();
        Class cur = owner.getClass();
        int g = 0;
        while (cur != null && cur != Object.class && g < 6) {
            List ms = null;
            try { ms = KavaReflector.declaredMethods(cur); } catch (Throwable e) { ms = null; }
            if (ms != null) {
                for (int i = 0; i < ms.size(); i++) {
                    java.lang.reflect.Method m = (java.lang.reflect.Method) ms.get(i);
                    Class rt = m.getReturnType();
                    boolean okRet = (rt == String.class);
                    if (!okRet) {
                        String rn = rt.getName();
                        if (rn.indexOf(".vfs.") >= 0 || rn.endsWith("File") || rn.endsWith("Path")) okRet = true;
                    }
                    if (!okRet) continue;
                    if (seenM.put(m, m) != null) continue;
                    Class[] p = null;
                    try { p = m.getParameterTypes(); } catch (Throwable e) { continue; }
                    try {
                        Object v = null;
                        if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                            if (p.length == 1 && p[0].isAssignableFrom(dc)) v = KavaReflector.invoke(m, null, data);
                            else continue;
                        } else if (p.length == 0) {
                            v = KavaReflector.invoke(m, owner);
                        } else if (p.length == 1 && p[0].isAssignableFrom(dc)) {
                            v = KavaReflector.invoke(m, owner, data);
                        } else continue;
                        if (v != null) {
                            String s = null;
                            if (v instanceof String) s = (String) v;
                            else { try { s = String.valueOf(v); } catch (Throwable e) { s = null; } }
                            if (s != null && s.length() >= 4 && s.length() < 512 && s.indexOf('<') < 0 && (s.indexOf('/') >= 0 || s.indexOf("://") >= 0)) out.add(s);
                        }
                    } catch (Throwable e) {}
                }
            }
            cur = cur.getSuperclass();
            g++;
        }
    } catch (Throwable e) {}
}



// 从收藏 data 对象取 dataId（实测为混淆字段 T）
String favDataId(Object data) {
    if (data == null) return null;
    try {
        Object v = KavaReflector.readField(data, "T");
        if (v != null) { String s = String.valueOf(v); if (s.length() >= 16) return s; }
    } catch (Throwable e) {}
    return null;
}

// 定位微信收藏文件根目录（MicroMsg/<userhash>/favorite），结果缓存
java.io.File favFavoriteDir() {
    try {
        Object c = favFavoriteDirCache;
        if (c instanceof java.io.File && ((java.io.File) c).isDirectory()) return (java.io.File) c;
    } catch (Throwable e) {}
    String[] roots = { "/data/data/com.tencent.mm/MicroMsg", "/data/user/0/com.tencent.mm/MicroMsg" };
    for (int r = 0; r < roots.length; r++) {
        try {
            java.io.File d = new java.io.File(roots[r]);
            if (!d.isDirectory()) continue;
            java.io.File[] subs = d.listFiles();
            if (subs == null) continue;
            for (int i = 0; i < subs.length; i++) {
                if (!subs[i].isDirectory()) continue;
                java.io.File f = new java.io.File(subs[i], "favorite");
                if (f.isDirectory()) { favFavoriteDirCache = f; return f; }
            }
        } catch (Throwable e) {}
    }
    return null;
}

// 去掉已知媒体扩展名，得到纯 dataId 作为索引键
String favStripExt(String n) {
    if (n == null) return "";
    int dot = n.lastIndexOf('.');
    if (dot <= 0) return n;
    String ext = n.substring(dot + 1).toLowerCase();
    if (ext.equals("silk") || ext.equals("slk") || ext.equals("amr") || ext.equals("spx") || ext.equals("speex")
            || ext.equals("mp3") || ext.equals("mp4") || ext.equals("mov") || ext.equals("mkv") || ext.equals("avi")
            || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png") || ext.equals("webp") || ext.equals("gif")) {
        return n.substring(0, dot);
    }
    return n;
}

// 一次性建立收藏目录索引：dataId -> String[]{原图路径, 缩略图路径}。
// 旧实现 favFindLocalMedia 每次调用都遍历所有桶目录，500 行列表会触发上万次 listFiles，是卡顿主因。
void favBuildMediaIndex() {
    if (favMediaIndexCache instanceof Map) return;
    Map idx = new HashMap();
    try {
        java.io.File favDir = favFavoriteDir();
        if (favDir != null) {
            java.io.File[] subs = favDir.listFiles();
            if (subs != null) {
                for (int i = 0; i < subs.length; i++) {
                    java.io.File sub = subs[i];
                    if (!sub.isDirectory()) continue;
                    String sn = sub.getName();
                    if (sn.equals("web") || sn.equals("music")) continue;
                    java.io.File[] fs = null;
                    try { fs = sub.listFiles(); } catch (Throwable e) { fs = null; }
                    if (fs == null) continue;
                    for (int j = 0; j < fs.length; j++) {
                        java.io.File f = fs[j];
                        if (!f.isFile()) continue;
                        String fn = f.getName();
                        boolean isThumb = fn.endsWith("_t");
                        String base = isThumb ? fn.substring(0, fn.length() - 2) : fn;
                        base = favStripExt(base);
                        if (base.length() < 8) continue;
                        String[] pair = (String[]) idx.get(base);
                        if (pair == null) { pair = new String[2]; idx.put(base, pair); }
                        if (isThumb) {
                            if (pair[1] == null) pair[1] = f.getAbsolutePath();
                        } else {
                            if (pair[0] == null) pair[0] = f.getAbsolutePath();
                        }
                    }
                }
            }
        }
    } catch (Throwable e) { selfLog("favBuildMediaIndex异常 " + e); }
    favMediaIndexCache = idx;
}

// 按 dataId 取 {原图, 缩略图} 路径对；精确匹配失败时按前缀兜底
String[] favFindLocalPair(Object data) {
    try {
        String dataId = favDataId(data);
        if (dataId == null || dataId.length() < 16) return null;
        favBuildMediaIndex();
        if (favMediaIndexCache instanceof Map) {
            Map idx = (Map) favMediaIndexCache;
            Object hit = idx.get(dataId);
            if (hit instanceof String[]) return (String[]) hit;
            java.util.Iterator it2 = idx.entrySet().iterator();
            while (it2.hasNext()) {
                java.util.Map.Entry en = (java.util.Map.Entry) it2.next();
                String k = strOf(en.getKey());
                if (k.length() > dataId.length() && k.indexOf(dataId) == 0) {
                    Object v = en.getValue();
                    if (v instanceof String[]) return (String[]) v;
                }
            }
        }
    } catch (Throwable e) { selfLog("favFindLocalPair异常 " + e); }
    return null;
}

// preferFull=true 取原图（无则缩略图）；false 取缩略图（无则原图）
String favFindLocalMedia(Object data, boolean preferFull) {
    try {
        String[] pair = favFindLocalPair(data);
        if (pair == null) return null;
        String full = pair[0];
        String thumb = pair[1];
        if (preferFull) return full != null ? full : thumb;
        return thumb != null ? thumb : full;
    } catch (Throwable e) { selfLog("favFindLocalMedia异常 " + e); }
    return null;
}

// 路径指向的本地文件是否是图片（微信收藏的 _t 缩略图就是首帧 jpg）
boolean favIsImageFile(String p) {
    try {
        if (p == null || p.isEmpty()) return false;
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(p, o);
        return o.outWidth > 0 && o.outHeight > 0;
    } catch (Throwable e) { return false; }
}

// 通过文件头判断是否为可播放视频，避免把首帧 jpg/垃圾文件交给 VideoView 导致进程崩溃
boolean favIsVideoFile(String p) {
    try {
        if (p == null || p.isEmpty()) return false;
        java.io.File f = new java.io.File(p);
        if (!f.isFile() || f.length() < 12) return false;
        java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r");
        byte[] b = new byte[12];
        int read = raf.read(b);
        raf.close();
        if (read < 12) return false;
        if (b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') return true;
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F') return true;
        if ((b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45 && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) return true;
        return false;
    } catch (Throwable e) { return false; }
}

// 竖屏视频在宽度撑满的 VideoView 里默认靠左：按视频宽高比重设控件尺寸，配合父容器 CENTER_HORIZONTAL 居中
void favFitVideoSize(android.widget.VideoView vv, android.media.MediaPlayer mp, int maxH) {
    try {
        if (vv == null || mp == null || maxH <= 0) return;
        int vw = mp.getVideoWidth();
        int vh = mp.getVideoHeight();
        if (vw <= 0 || vh <= 0) return;
        int availW = (int) (hostContext.getResources().getDisplayMetrics().widthPixels * 0.86);
        if (availW <= 0) return;
        int w = (int) ((long) maxH * vw / vh);
        int h = maxH;
        if (w > availW) { w = availW; h = (int) ((long) availW * vh / vw); }
        if (w <= 0 || h <= 0) return;
        android.view.ViewGroup.LayoutParams lp = vv.getLayoutParams();
        if (lp == null) lp = new LinearLayout.LayoutParams(w, h);
        else { lp.width = w; lp.height = h; }
        vv.setLayoutParams(lp);
        vv.requestLayout();
    } catch (Throwable e) {}
}


// 按收藏类型在候选路径中挑最合适的一个，materialize 成本地路径后返回
// 结果缓存包装：同一 lid+type 只做一次重反射
List favItemPaths(long lid, int type) {
    Object key = Long.valueOf(lid * 10 + type);
    Object c = favItemPathsCache.get(key);
    if (c instanceof List) return (List) c;
    List r = favItemPathsRaw(lid, type);
    favItemPathsCache.put(key, r);
    return r;
}

List favItemPathsRaw(long lid, int type) {
    List out = new ArrayList();
    try {
        Object fav = favDexGet(lid);
        if (fav == null) return out;
        Object proto = KavaReflector.readField(fav, "field_favProto");
        Object data = favFirstDataItem(proto);
        List raw = new ArrayList();
        favCollectPaths(fav, new java.util.IdentityHashMap(), raw, 0);
        if (data != null) favCollectPaths(data, new java.util.IdentityHashMap(), raw, 0);
        Object stDbg = null;
        try { stDbg = favDexStorage(); } catch (Throwable e) {}
        List fromMethods = favDataPaths(data);
        for (int i = 0; i < fromMethods.size(); i++) raw.add(fromMethods.get(i));
        if (data != fav) {
            List fm2 = favDataPaths(fav);
            for (int i = 0; i < fm2.size(); i++) raw.add(fm2.get(i));
        }
        String lidStr = String.valueOf(lid);
        String best = null;
        int bestScore = -1;
        String dbg = "";
        for (int i = 0; i < raw.size(); i++) {
            String s = strOf(raw.get(i));
            if (s.isEmpty() || !favPathUsable(s)) continue;
            String low = s.toLowerCase();
            String name = low.substring(low.lastIndexOf('/') + 1);
            int score;
            if (type == 3) {
                if (low.endsWith(".silk")) score = 100;
                else if (low.endsWith(".slk") || low.endsWith(".amr")) score = 92;
                else if (low.endsWith(".spx") || low.endsWith(".speex")) score = 84;
                else if (low.endsWith(".mp3")) score = 76;
                else continue;
            } else if (type == 2) {
                if (low.endsWith(".jpg") || low.endsWith(".jpeg")) score = 100;
                else if (low.endsWith(".png")) score = 92;
                else if (low.endsWith(".webp") || low.endsWith(".gif")) score = 84;
                else continue;
                if (name.endsWith("_t") || name.endsWith("_thumb")) score -= 40;
            } else if (type == 4) {
                if (low.endsWith(".mp4")) score = 100;
                else if (low.endsWith(".mov") || low.endsWith(".mkv")) score = 84;
                else continue;
                if (name.endsWith("_t") || name.endsWith("_thumb")) score -= 40;
            } else {
                score = 10;
            }
            if (low.indexOf("/favorite") >= 0 || low.indexOf("/fav/") >= 0) score += 6;
            if (lidStr.length() > 4 && name.indexOf(lidStr) >= 0) score += 20;
            if (dbg.length() < 240) dbg += name + "(" + score + ") ";
            if (score > bestScore) { bestScore = score; best = s; }
        }
        if (best == null) {
            String localHit = favFindLocalMedia(data, true);
            if (localHit != null) {
                out.add(localHit);
                return out;
            }
            return out;
        }
        String local = favMaterializePath(best, type == 4 ? "mp4" : (type == 3 ? "silk" : "jpg"));
        if (local != null) out.add(local);
    } catch (Throwable e) { selfLog("favItemPaths异常 lid=" + lid + " " + e); }
    return out;
}


// 桥接接口读取收藏（模块 ScriptWaBridge 被 keep，列表数据唯一可靠来源）
List favLoadFromBridge(int limit) {
    List out = new ArrayList();
    try {
        Object favs = getFavoriteList(limit);
        if (!(favs instanceof List)) return out;
        List l = (List) favs;
        for (int i = 0; i < l.size(); i++) {
            Object o = l.get(i);
            if (!(o instanceof Map)) continue;
            Map src = (Map) o;
            long lid = 0L;
            try { if (src.get("localId") != null) lid = Long.parseLong(String.valueOf(src.get("localId"))); } catch (Throwable e) { lid = 0; }
            if (lid <= 0L) continue;
            int tp = 0;
            try { if (src.get("type") != null) tp = Integer.parseInt(String.valueOf(src.get("type"))); } catch (Throwable e) { tp = 0; }
            String typeLabel = strOf(src.get("typeLabel"));
            String title = strOf(src.get("title"));
            if (title.isEmpty()) title = strOf(src.get("rawTitle"));
            if (title.isEmpty()) title = strOf(src.get("summary"));
            if (title.isEmpty()) title = typeLabel;
            if (title.isEmpty()) title = "未命名收藏";
            String summary = strOf(src.get("summary"));
            if (summary.isEmpty()) summary = typeLabel;
            List tags = new ArrayList();
            Object tg = src.get("tags");
            if (tg instanceof List) tags = (List) tg;
            Map m = new HashMap();
            m.put("lid", Long.valueOf(lid));
            m.put("type", Integer.valueOf(tp));
            m.put("title", title);
            m.put("summary", summary);
            m.put("typeLabel", typeLabel);
            m.put("tags", tags);
            out.add(m);
        }
    } catch (Throwable e) { selfLog("favLoadFromBridge异常:" + e.getMessage()); }
    return out;
}

String favTypeLabel(int tp) {
    if (tp == 1) return "文字";
    if (tp == 2) return "图片";
    if (tp == 3) return "语音";
    if (tp == 4) return "视频";
    if (tp == 5) return "链接";
    if (tp == 6) return "位置";
    if (tp == 8) return "文件";
    if (tp == 14) return "聊天记录";
    if (tp == 16) return "音乐";
    if (tp == 18) return "笔记";
    if (tp == 19) return "视频号";
    return "其他";
}

// 收藏 XML 字段提取：宿主 WeChatFavoriteApi 用 field_xml 解析标题/标签，插件 native 项需同样处理，
// 否则 bridge 200 条之外的收藏只能显示 "收藏 <localId>" 这类编码数字。
// 压缩连续空格为单个（单次扫描，避免长文本上 while+replace 的 O(n²) 卡死/ANR）
String favCollapse(String s) {
    if (s == null || s.length() == 0) return s == null ? "" : s;
    int n = s.length();
    char[] buf = new char[n];
    int m = 0;
    boolean sp = false;
    for (int i = 0; i < n; i++) {
        char ch = s.charAt(i);
        if (ch == ' ') {
            if (!sp) { buf[m++] = ch; sp = true; }
        } else {
            buf[m++] = ch;
            sp = false;
        }
    }
    return new String(buf, 0, m).trim();
}

// 限制某字符连续出现次数（单次扫描，用于规范正文空行）
String favTrimConsecutive(String s, char ch, int maxRun) {
    if (s == null || s.length() == 0) return s == null ? "" : s;
    int n = s.length();
    char[] buf = new char[n];
    int m = 0;
    int run = 0;
    for (int i = 0; i < n; i++) {
        char c = s.charAt(i);
        if (c == ch) {
            run++;
            if (run <= maxRun) buf[m++] = c;
        } else {
            run = 0;
            buf[m++] = c;
        }
    }
    return new String(buf, 0, m);
}

String favXmlTag(String xml, String tag) {
    if (xml == null || xml.length() == 0 || tag == null || tag.length() == 0) return "";
    String open = "<" + tag;
    String close = "</" + tag + ">";
    int a = xml.indexOf(open);
    int guard = 0;
    while (a >= 0) {
        int after = a + open.length();
        if (after >= xml.length()) return "";
        char ch = xml.charAt(after);
        if (ch == '>' || ch == ' ' || ch == '/' || ch == '\t' || ch == '\n' || ch == '\r') {
            int gt = xml.indexOf('>', after);
            if (gt < 0) return "";
            if (gt > 0 && xml.charAt(gt - 1) == '/') return "";
            int b = xml.indexOf(close, gt + 1);
            if (b < 0) return "";
            int end = b;
            if (end - (gt + 1) > 4000) end = gt + 1 + 4000;
            long t1 = System.currentTimeMillis();
            String v = xml.substring(gt + 1, end);
            long t2 = System.currentTimeMillis();
            v = v.replace('\uFFFC', ' ').replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
            long t3 = System.currentTimeMillis();
            v = favCollapse(v.trim());
            long t4 = System.currentTimeMillis();
            return v;
        }
        if (++guard > 2000) return "";
        a = xml.indexOf(open, a + 1);
    }
    return "";
}

String favXmlPick(String xml, String[] tags) {
    if (tags == null) return "";
    for (int i = 0; i < tags.length; i++) {
        String v = favXmlTag(xml, tags[i]);
        if (v != null && v.length() > 0 && !v.equalsIgnoreCase("null")) return v;
    }
    return "";
}

// 与宿主 WeChatFavoriteApi.favoriteTitleTags 保持一致
String[] favTitleTags(int tp) {
    if (tp == 1) return new String[] { "desc", "content", "title" };
    if (tp == 5) return new String[] { "pagetitle", "datatitle", "title", "pagedesc", "datadesc" };
    if (tp == 6) return new String[] { "label", "poiname", "locationname", "title", "desc" };
    if (tp == 7) return new String[] { "datatitle", "songname", "title", "datadesc", "desc" };
    if (tp == 8) return new String[] { "datatitle", "filename", "fileName", "title", "datadesc", "desc" };
    if (tp == 19) return new String[] { "datatitle", "title", "sourcedisplayname", "appname", "desc" };
    return new String[] { "title", "desc", "datatitle", "description", "content", "filename", "fileName" };
}

// 从 field_xml 的 <taglist> 中提取标签名（宿主 favoriteXmlTagNames 同款）
List favXmlTagList(String xml) {
    List out = new ArrayList();
    if (xml == null || xml.length() == 0) return out;
    int p = 0;
    while (true) {
        int a = xml.indexOf("<taglist", p);
        if (a < 0) break;
        int gt = xml.indexOf('>', a);
        if (gt < 0) break;
        int close = xml.indexOf("</taglist>", gt);
        if (close < 0) break;
        String sec = xml.substring(gt + 1, close);
        int q = 0;
        while (true) {
            int t = sec.indexOf("<tag", q);
            if (t < 0) break;
            int after = t + 4;
            if (after >= sec.length()) break;
            char ch = sec.charAt(after);
            if (ch != '>' && ch != ' ' && ch != '/' && ch != '\t' && ch != '\n' && ch != '\r') { q = after; continue; }
            int tgt = sec.indexOf('>', t);
            if (tgt < 0) break;
            int tc = sec.indexOf("</tag>", tgt + 1);
            if (tc < 0) break;
            String v = sec.substring(tgt + 1, tc).replace("<![CDATA[", "").replace("]]>", "").trim();
            if (v.length() > 0 && !out.contains(v)) out.add(v);
            q = tc + 6;
        }
        p = close + 9;
    }
    return out;
}

// 读取对象上的若干候选字段，返回首个非空 String
String favText(Object o, String[] names) {
    if (o == null || names == null) return "";
    for (int i = 0; i < names.length; i++) {
        try {
            Object v = KavaReflector.readField(o, names[i]);
            if (v instanceof String && ((String) v).length() > 0) return (String) v;
        } catch (Throwable e) {}
    }
    return "";
}

// 模拟宿主 WeChatFavoriteApi.favoriteProtocolTitle：从 field_favProto 的混淆字段取标题，
// 媒体类收藏的标题往往只存在于 proto 字段而非 XML，缺了这段就只能显示标签
String favProtoTitle(Object it, int tp) {
    try {
        Object proto = KavaReflector.readField(it, "field_favProto");
        if (proto == null) return "";
        Object data = favFirstDataItem(proto);
        String v = "";
        if (tp == 1) {
            v = favText(proto, new String[] { "s" });
        } else if (tp == 5) {
            Object j = KavaReflector.readField(proto, "j");
            v = favText(j, new String[] { "d" });
        } else if (tp == 6) {
            v = favText(proto, new String[] { "o" });
            if (v.length() == 0) {
                Object h = KavaReflector.readField(proto, "h");
                v = favText(h, new String[] { "o", "j" });
            }
        } else if (tp == 7 || tp == 16) {
            v = favText(data, new String[] { "d", "f" });
        } else if (tp == 8 || tp == 19) {
            v = favText(proto, new String[] { "q" });
            if (v.length() == 0) v = favText(data, new String[] { "d", "f" });
        } else if (tp == 14) {
            v = favText(it, new String[] { "field_fromUser" });
            if (v.length() == 0) v = favText(proto, new String[] { "q" });
            if (v.length() == 0) v = favText(data, new String[] { "d", "f" });
        } else {
            v = favText(data, new String[] { "d", "f" });
        }
        return v;
    } catch (Throwable e) { return ""; }
}

String favFmtDuration(long ms) {
    long s = (ms + 999) / 1000;
    if (s < 1) s = 1;
    long m = s / 60;
    long ss = s % 60;
    if (m > 0) return ss == 0 ? m + "分钟" : m + "分" + ss + "秒";
    return ss + "秒";
}

String favFmtSize(long b) {
    if (b <= 0) return "";
    if (b < 1024) return b + "B";
    if (b < 1048576) return (b / 1024) + "KB";
    return (b / 1048576) + "MB";
}

String favFmtTime(long ms) {
    try {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(ms));
    } catch (Throwable e) { return ""; }
}

// 从收藏 item 对象读取 field_xml / field_tagProto 解析标题、标签、摘要
void favFillXmlMeta(Map m, Object it, int tp) {
    String tl = favTypeLabel(tp);
    String xml = "";
    try { Object xv = KavaReflector.readField(it, "field_xml"); if (xv instanceof String) xml = (String) xv; } catch (Throwable e) {}
    if (xml.length() == 0) {
        try { Object xv = KavaReflector.readField(it, "field_content"); if (xv instanceof String) xml = (String) xv; } catch (Throwable e) {}
    }
    List tags = favXmlTagList(xml);
    if (tags.isEmpty()) {
        try {
            Object tproto = KavaReflector.readField(it, "field_tagProto");
            if (tproto != null) {
                Object names = KavaReflector.readField(tproto, "e");
                if (names instanceof java.util.Collection) {
                    java.util.Iterator nit = ((java.util.Collection) names).iterator();
                    while (nit.hasNext()) {
                        Object nv = nit.next();
                        if (nv instanceof String && ((String) nv).length() > 0 && !tags.contains(nv)) tags.add(nv);
                    }
                }
            }
        } catch (Throwable e) {}
    }
    // 标题链仿宿主 favoriteSnippet：先 proto 字段（5/8/19 先 XML）-> XML -> 用户标签 -> 类型收藏
    String title = "";
    if (tp != 5 && tp != 8 && tp != 19) title = favProtoTitle(it, tp);
    if (title.length() == 0) title = favXmlPick(xml, favTitleTags(tp));
    if (title.length() == 0) title = favProtoTitle(it, tp);
    boolean titleFromTag = false;
    if (title.length() == 0 && !tags.isEmpty()) { title = strOf(tags.get(0)); titleFromTag = true; }
    if (title.length() == 0) title = tl + "收藏";

    long updTime = 0L;
    try {
        Object v = KavaReflector.readField(it, "field_updateTime");
        if (v instanceof Number) updTime = ((Number) v).longValue();
    } catch (Throwable e) {}
    if (updTime > 0L && updTime < 10000000000L) updTime = updTime * 1000L;
    long totalSize = 0L;
    try {
        Object v = KavaReflector.readField(it, "field_datatotalsize");
        if (v instanceof Number) totalSize = ((Number) v).longValue();
    } catch (Throwable e) {}

    // 摘要仿宿主 favoriteSourceSummary + 时间/大小：类型 · 时长 · 来源 · 大小 · 时间
    List parts = new ArrayList();
    parts.add(tl);
    long dur = 0L;
    try {
        String ds = favXmlTag(xml, "duration");
        if (ds.length() > 0) dur = Long.parseLong(ds.trim());
    } catch (Throwable e) {}
    if ((tp == 3 || tp == 4) && dur > 0L) parts.add(favFmtDuration(dur));
    String fromusr = favXmlTag(xml, "fromusr");
    if (fromusr.length() > 0) parts.add(fromusr);
    String sizeStr = favFmtSize(totalSize);
    if (sizeStr.length() > 0) parts.add(sizeStr);
    String timeStr = favFmtTime(updTime);
    if (timeStr.length() > 0) parts.add(timeStr);
    String summary = "";
    for (int i = 0; i < parts.size(); i++) {
        if (i > 0) summary += " · ";
        summary += strOf(parts.get(i));
    }
    if (!tags.isEmpty() && !titleFromTag) summary += " · " + tags.size() + " 个标签";
    m.put("title", title);
    m.put("summary", summary);
    m.put("typeLabel", tl);
    m.put("tags", tags);
    m.put("updTime", Long.valueOf(updTime));
}

// 直接走 DexFinder 的原生收藏列表（bridge 上限 200，这里可拉全量）
List favLoadNative(int limit) {
    List out = new ArrayList();
    try {
        Object finder = dexFinder;
        if (finder == null) return out;
        invokeMethod(finder, "resolveFavoriteApi");
        Object storage = favDexStorage();
        if (storage == null) { selfLog("favLoadNative:storage为空"); return out; }
        Object listM = getField(finder, "favoriteListMethod");
        if (listM == null) { selfLog("favLoadNative:favoriteListMethod缺失"); return out; }
        Object res = KavaReflector.invoke((java.lang.reflect.Method) listM, storage,
            Integer.valueOf(-1), Integer.valueOf(limit),
            new java.util.ArrayList(), new java.util.HashSet(), null);
        if (!(res instanceof java.util.List)) { selfLog("favLoadNative:返回非List " + res); return out; }
        java.util.List l = (java.util.List) res;
        for (int i = 0; i < l.size(); i++) {
            Object it = l.get(i);
            if (it == null) continue;
            long lid = 0L;
            try { Object v = KavaReflector.readField(it, "field_localId"); if (v instanceof Number) lid = ((Number) v).longValue(); } catch (Throwable e) {}
            if (lid <= 0L) continue;
            int tp = 0;
            try { Object v = KavaReflector.readField(it, "field_type"); if (v instanceof Number) tp = ((Number) v).intValue(); } catch (Throwable e) {}
            Map m = new HashMap();
            m.put("lid", Long.valueOf(lid));
            m.put("type", Integer.valueOf(tp));
            favFillXmlMeta(m, it, tp);
            out.add(m);
        }
    } catch (Throwable e) { selfLog("favLoadNative异常:" + e); }
    return out;
}

// 原生全量列表为主，用 bridge 的标题/类型信息补全
List favLoadList(int limit) {
    int bLimit = limit < 200 ? limit : 200;
    List bridge = favLoadFromBridge(bLimit);
    try {
        Map titleByLid = new HashMap();
        for (int i = 0; i < bridge.size(); i++) {
            Map m = (Map) bridge.get(i);
            if (m.get("lid") != null) titleByLid.put(m.get("lid"), m);
        }
        List nativeList = favLoadNative(limit);
        if (nativeList.isEmpty()) return favSortByRecent(bridge);
        List out = new ArrayList();
        for (int i = 0; i < nativeList.size(); i++) {
            Map m = (Map) nativeList.get(i);
            Object hit = titleByLid.get(m.get("lid"));
            if (hit instanceof Map) {
                Map bm = (Map) hit;
                String bt = strOf(bm.get("title"));
                String curT = strOf(m.get("title"));
                if (bt.length() > 0 && (curT.startsWith("[") || curT.startsWith("收藏 "))) m.put("title", bm.get("title"));
                String bs = strOf(bm.get("summary"));
                if (bs.length() > 0) m.put("summary", bm.get("summary"));
                String bl = strOf(bm.get("typeLabel"));
                if (bl.length() > 0) m.put("typeLabel", bl);
                Object btags = bm.get("tags");
                if (btags instanceof List && !((List) btags).isEmpty()) m.put("tags", btags);
                int nt = ((Integer) m.get("type")).intValue();
                if (nt == 0 && bm.get("type") != null) m.put("type", bm.get("type"));
            }
            out.add(m);
        }
        return favSortByRecent(out);
    } catch (Throwable e) { selfLog("favLoadList异常:" + e.getMessage()); return favSortByRecent(bridge); }
}

// 按收藏更新时间(updTime)降序排列，最近收藏优先；无时间的保持原顺序(稳定排序)
List favSortByRecent(List list) {
    try {
        if (list == null || list.size() < 2) return list;
        java.util.Collections.sort(list, new java.util.Comparator() {
            public int compare(Object a, Object b) {
                long ta = 0L, tb = 0L;
                try { Object v = ((Map) a).get("updTime"); if (v instanceof Number) ta = ((Number) v).longValue(); } catch (Throwable e) {}
                try { Object v = ((Map) b).get("updTime"); if (v instanceof Number) tb = ((Number) v).longValue(); } catch (Throwable e) {}
                if (ta == tb) return 0;
                return ta > tb ? -1 : 1;
            }
        });
    } catch (Throwable e) { selfLog("favSortByRecent异常:" + e.getMessage()); }
    return list;
}

String favPreviewPath(long lid, int type) {
    try {
        List ps = favItemPaths(lid, type);
        if (!ps.isEmpty()) return strOf(ps.get(0));
    } catch (Throwable e) { selfLog("favPreviewPath异常 lid=" + lid + " " + e); }
    return null;
}

// 列表缩略图专用：优先本地 _t 缩略图（小图省内存），无则原图，最后回退 favItemPaths
String favThumbPath(long lid, int type) {
    try {
        Object fav = favDexGet(lid);
        if (fav != null) {
            Object proto = KavaReflector.readField(fav, "field_favProto");
            Object data = favFirstDataItem(proto);
            String t = favFindLocalMedia(data, false);
            if (t != null && !t.isEmpty()) return t;
        }
    } catch (Throwable e) {}
    return favPreviewPath(lid, type);
}

// 语音收藏 sil 文件路径
String favVoiceSilk(long lid) {
    try {
        List ps = favItemPaths(lid, 3);
        if (!ps.isEmpty()) return strOf(ps.get(0));
    } catch (Throwable e) { selfLog("favVoiceSilk异常 lid=" + lid + " " + e); }
    return null;
}

// 收藏语音试听: 按真实类型分流(微信收藏语音不只有 Silk, 还可能是 MP3/AMR/SPEEX 等)
String favVoiceMp3(long lid) {
    String stage = "init";
    try {
        cleanFavCacheIfDue();
        stage = "favVoice";
        String src = favVoiceSilk(lid);
        if (src == null || src.isEmpty()) { selfLog("语音试听失败@未找到语音文件 lid=" + lid); return null; }
        stage = "audioToPlayable";
        String out = audioToPlayable(src, "fav_voice_" + lid);
        if (out != null && !out.isEmpty() && new java.io.File(out).exists()) return out;
        selfLog("语音试听失败@转码 lid=" + lid + " src=" + src);
    } catch (Throwable e) { selfLog("favVoiceMp3异常@" + stage + " lid=" + lid + " " + e); }
    return null;
}

boolean favMatch(Map m, int filter, String kw) {
    if (m == null) return false;
    int tp = (m.get("type") instanceof Number) ? ((Number) m.get("type")).intValue() : 0;
    if (filter == 2 && tp != 2) return false;
    if (filter == 1 && tp != 1) return false;
    if (filter == 3 && tp != 3) return false;
    if (filter == 4 && tp != 4) return false;
    if (filter == 0 && (tp == 1 || tp == 2 || tp == 3 || tp == 4)) return false;
    if (kw != null && !kw.isEmpty()) {
        String low = kw.toLowerCase();
        String tagsStr = strOf(m.get("tags"));
        String hay = (strOf(m.get("title")) + " " + strOf(m.get("summary")) + " " + strOf(m.get("typeLabel")) + " " + tagsStr).toLowerCase();
        if (hay.indexOf(low) < 0) return false;
    }
    return true;
}

String favFilterName(int filter) {
    if (filter == 2) return "图片";
    if (filter == 1) return "文字";
    if (filter == 3) return "语音";
    if (filter == 4) return "视频";
    if (filter == 0) return "其他";
    return "全部";
}

void favApplyCheck(TextView tv, boolean selected) {
    if (tv == null) return;
    tv.setText(selected ? "✓" : "");
    GradientDrawable gd = new GradientDrawable();
    gd.setShape(GradientDrawable.OVAL);
    if (selected) {
        gd.setColor(c("07C160"));
    } else {
        gd.setColor(0x00000000);
        gd.setStroke(dp(2), c("CCCCCC"));
    }
    tv.setBackgroundDrawable(gd);
}

void favRefreshChecks(Map checkMap, long selLid) {
    try {
        java.util.Iterator ks = checkMap.keySet().iterator();
        while (ks.hasNext()) {
            Object k = ks.next();
            Object v = checkMap.get(k);
            if (!(v instanceof TextView)) continue;
            long lid = 0L;
            if (k instanceof Number) lid = ((Number) k).longValue();
            favApplyCheck((TextView) v, lid == selLid);
        }
    } catch (Throwable e) {}
}

void loadFavThumb(final android.widget.ImageView iv, final int type, final long lid) {
    try {
        if (iv == null) return;
        if (type == 3) {
            android.graphics.Bitmap b = genThumb("localAudio", "");
            if (b != null) iv.setImageBitmap(b);
            return;
        }
        if (type != 2 && type != 4) return;
        thumbPool().execute(new Runnable() {
            public void run() {
                try {
                    String p = favThumbPath(lid, type);
                    if (p == null || p.isEmpty()) return;
                    // _t 缩略图或无后缀首帧其实是 jpg，必须走图片解码；交给 MediaMetadataRetriever 可能崩溃
                    android.graphics.Bitmap raw;
                    if (favIsImageFile(p)) raw = genThumb("image1", p);
                    else raw = genThumb(type == 4 ? "video" : "image1", p);
                    if (raw == null) return;
                    final android.graphics.Bitmap bmp = raw;
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() {
                            try { if (iv.getParent() != null) iv.setImageBitmap(bmp); } catch (Throwable e) {}
                        }
                    });
                } catch (Throwable e) {}
            }
        });
    } catch (Throwable e) {}
}

android.graphics.Bitmap decodeFavImage(String path, int maxDim) {
    try {
        android.graphics.BitmapFactory.Options b = new android.graphics.BitmapFactory.Options();
        b.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(path, b);
        if (b.outWidth <= 0 || b.outHeight <= 0) return null;
        int sample = 1;
        while (b.outWidth / sample > maxDim * 2 || b.outHeight / sample > maxDim * 2) sample *= 2;
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = sample;
        return android.graphics.BitmapFactory.decodeFile(path, o);
    } catch (Throwable e) { return null; }
}

void playFavVoice(final long lid) {
    try {
        toast("正在准备试听...");
        thumbPool().execute(new Runnable() {
            public void run() {
                final String mp3 = favVoiceMp3(lid);
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (mp3 == null) { toast("该语音未缓存到本地，请先在微信收藏中试听一次再回来预览"); return; }
                        try {
                            stopAudioPreview();
                            android.media.MediaPlayer p = new android.media.MediaPlayer();
                            p.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
                            p.setDataSource(mp3);
                            p.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
                                public void onPrepared(android.media.MediaPlayer mp) { try { mp.start(); } catch (Throwable e) {} }
                            });
                            p.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                                public void onCompletion(android.media.MediaPlayer mp) { stopAudioPreview(); }
                            });
                            p.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                                public boolean onError(android.media.MediaPlayer mp, int what, int extra) { toast("该语音格式无法播放"); stopAudioPreview(); return true; }
                            });
                            p.prepareAsync();
                            mpPlayer = p;
                            mpPlayingPath = mp3;
                            mpPlayingSrc = "fav_voice:" + lid;
                        } catch (Throwable e) { toast("试听失败:" + e.getMessage()); }
                    }
                });
            }
        });
    } catch (Throwable e) { toast("试听失败:" + e.getMessage()); }
}

// 解码 XML/HTML 实体：命名实体 + 十进制/十六进制数字实体（微信正文里的 emoji 常存为 &#x1F600;）
String favDecodeEntities(String s) {
    if (s == null || s.length() == 0 || s.indexOf('&') < 0) return s == null ? "" : s;
    int i = 0;
    int n = s.length();
    char[] buf = new char[n * 2];
    int m = 0;
    while (i < n) {
        char ch = s.charAt(i);
        if (ch == '&') {
            int sc = s.indexOf(';', i + 1);
            if (sc > i && sc - i <= 12) {
                String ent = s.substring(i + 1, sc);
                String rep = null;
                try {
                    if (ent.length() > 2 && ent.charAt(0) == '#' && (ent.charAt(1) == 'x' || ent.charAt(1) == 'X')) {
                        int cp = Integer.parseInt(ent.substring(2), 16);
                        if (cp > 0 && cp <= 0x10FFFF && !(cp >= 0xD800 && cp <= 0xDFFF)) rep = new String(Character.toChars(cp));
                    } else if (ent.length() > 1 && ent.charAt(0) == '#') {
                        int cp = Integer.parseInt(ent.substring(1));
                        if (cp > 0 && cp <= 0x10FFFF && !(cp >= 0xD800 && cp <= 0xDFFF)) rep = new String(Character.toChars(cp));
                    } else if (ent.equals("nbsp")) rep = " ";
                    else if (ent.equals("lt")) rep = "<";
                    else if (ent.equals("gt")) rep = ">";
                    else if (ent.equals("amp")) rep = "&";
                    else if (ent.equals("quot")) rep = "\"";
                    else if (ent.equals("apos")) rep = "'";
                } catch (Throwable e) {}
                if (rep != null) {
                    for (int r = 0; r < rep.length(); r++) { if (m < buf.length) buf[m++] = rep.charAt(r); }
                    i = sc + 1;
                    continue;
                }
            }
        }
        if (m < buf.length) buf[m++] = ch;
        i++;
    }
    return new String(buf, 0, m);
}

// 判断 <...> 是否为已知 HTML 标签（仅这类才清理；收藏正文常含 <tag>/代码，需原样保留）
boolean favIsHtmlTag(String tag) {
    if (tag == null || tag.length() == 0) return false;
    String t = tag;
    if (t.charAt(0) == '/') t = t.substring(1);
    int j = 0;
    while (j < t.length()) {
        char ch = t.charAt(j);
        if (ch == ' ' || ch == '/' || ch == '\t' || ch == '\n' || ch == '\r') break;
        j++;
    }
    String name = t.substring(0, j).toLowerCase();
    return name.equals("p") || name.equals("br") || name.equals("div") || name.equals("span")
        || name.equals("a") || name.equals("img") || name.equals("font") || name.equals("b")
        || name.equals("i") || name.equals("u") || name.equals("strong") || name.equals("em")
        || name.equals("h1") || name.equals("h2") || name.equals("h3") || name.equals("h4")
        || name.equals("h5") || name.equals("h6") || name.equals("li") || name.equals("ul")
        || name.equals("ol") || name.equals("table") || name.equals("thead") || name.equals("tbody")
        || name.equals("tr") || name.equals("td") || name.equals("th") || name.equals("blockquote")
        || name.equals("pre") || name.equals("code") || name.equals("hr") || name.equals("center");
}

// 块级 HTML 标签转换行
boolean favIsBlockTag(String name) {
    return name.equals("p") || name.equals("div") || name.equals("li") || name.equals("ul") || name.equals("ol")
        || name.equals("tr") || name.equals("table") || name.equals("thead") || name.equals("tbody")
        || name.equals("blockquote") || name.equals("pre") || name.equals("hr") || name.equals("br")
        || name.equals("center") || (name.length() == 2 && name.charAt(0) == 'h');
}

// 去掉已知 HTML 标签（块级转换行）；非 HTML 的 <...>（XML/代码）原样保留，避免破坏正文
String favStripTags(String s) {
    if (s == null || s.length() == 0 || s.indexOf('<') < 0) return s == null ? "" : s;
    int i = 0;
    int n = s.length();
    char[] buf = new char[n * 2];
    int m = 0;
    while (i < n) {
        char ch = s.charAt(i);
        if (ch == '<') {
            int gt = s.indexOf('>', i + 1);
            if (gt > i && gt - i <= 500) {
                String raw = s.substring(i + 1, gt).trim();
                if (favIsHtmlTag(raw)) {
                    String t = raw;
                    if (t.length() > 0 && t.charAt(0) == '/') t = t.substring(1);
                    int j = 0;
                    while (j < t.length()) {
                        char c2 = t.charAt(j);
                        if (c2 == ' ' || c2 == '/' || c2 == '\t' || c2 == '\n' || c2 == '\r') break;
                        j++;
                    }
                    if (favIsBlockTag(t.substring(0, j).toLowerCase())) { if (m < buf.length) buf[m++] = '\n'; }
                    i = gt + 1;
                    continue;
                }
            }
        }
        if (m < buf.length) buf[m++] = ch;
        i++;
    }
    return new String(buf, 0, m);
}

// 去掉所有 <...> 标签（含 XML/HTML），只保留文本，用于 XML 型收藏的纯文本预览
String favStripAllTags(String s) {
    if (s == null || s.length() == 0 || s.indexOf('<') < 0) return s == null ? "" : s;
    int n = s.length();
    char[] buf = new char[n];
    int m = 0;
    int i = 0;
    while (i < n) {
        char ch = s.charAt(i);
        if (ch == '<') {
            int gt = s.indexOf('>', i + 1);
            if (gt > i && gt - i <= 2000) { i = gt + 1; continue; }
        }
        if (m < buf.length) buf[m++] = ch;
        i++;
    }
    return new String(buf, 0, m);
}

// 去掉控制字符（保留换行）与孤立代理字符，避免 TextView 渲染异常
String favStripControl(String s) {
    if (s == null || s.length() == 0) return s == null ? "" : s;
    int n = s.length();
    char[] buf = new char[n];
    int m = 0;
    for (int i = 0; i < n; i++) {
        char ch = s.charAt(i);
        if (ch == '\n' || ch == '\t') { if (m < buf.length) buf[m++] = ch; continue; }
        if (ch < 0x20 || ch == 0x7F) continue;
        if (Character.isHighSurrogate(ch)) {
            if (i + 1 < n && Character.isLowSurrogate(s.charAt(i + 1))) {
                if (m < buf.length) buf[m++] = ch;
                if (m < buf.length) buf[m++] = s.charAt(i + 1);
                i++;
            }
            continue;
        }
        if (Character.isLowSurrogate(ch)) continue;
        if (m < buf.length) buf[m++] = ch;
    }
    return new String(buf, 0, m);
}

// 收藏文字正文清洗：解码实体、去 HTML 标签、过滤控制字符；保留原始换行/空格/制表符，不破坏代码缩进
String favPlainText(String s) {
    if (s == null) return "";
    s = favDecodeEntities(s.replace('\uFFFC', ' '));
    s = favStripTags(s);
    s = favDecodeEntities(s);
    s = s.replace('\r', '\n');
    s = favStripControl(s);
    return s.trim();
}

// 文字收藏全文：优先 field_content（纯文本正文），回退 XML <content>/<desc>/<title> 与 proto 标题
String favTextContent(long lid) {
    try {
        final long tA = System.currentTimeMillis();
        Object fav = favDexGet(lid);
        if (fav == null) return "";
        String xml = "";
        try { Object v = KavaReflector.readField(fav, "field_xml"); if (v instanceof String) xml = (String) v; } catch (Throwable e) {}
        String raw = "";
        try { Object v = KavaReflector.readField(fav, "field_content"); if (v instanceof String) raw = (String) v; } catch (Throwable e) {}
        // 1) 纯文本正文优先：field_content 就是正文，直接显示
        if (raw.trim().length() > 0) {
            String out = favPlainText(raw.length() > 20000 ? raw.substring(0, 20000) : raw);
            return out;
        }
        // 2) 无纯文本正文：把 XML 当数据源，去掉所有标签只留文本（不做字段解析）
        if (xml.length() > 0 && xml.length() <= 200000) {
            String out = favPlainText(favStripAllTags(xml));
            if (out.length() > 20000) out = out.substring(0, 20000);
            out = out.trim();
            if (out.length() > 0) {
                return out;
            }
        }
        // 3) proto 标题兜底
        String proto = favProtoTitle(fav, 1).trim();
        if (proto.length() > 0 && proto.charAt(0) != '<') {
            String out = favPlainText(proto);
            return out;
        }
        return "";
    } catch (Throwable e) { return ""; }
}

void showFavPreview(final android.app.Activity act, final int type, final long lid) {
    try {
        if (act == null) return;
        if (type == 3) { playFavVoice(lid); return; }
        if (type != 1 && type != 2 && type != 4) { toast("该类型收藏暂不支持预览"); return; }
        final Dialog pd = new Dialog(act);
        styleDialog(pd);
        LinearLayout box = new LinearLayout(hostContext);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        box.setBackgroundDrawable(roundedBg(16, -16777216));
        String ptitle = type == 4 ? "视频预览" : (type == 1 ? "文字预览" : "图片预览");
        box.addView(T(hostContext, ptitle, 15, c("FFFFFF"), true));
        box.addView(SP(hostContext, 8));
        final android.widget.VideoView[] vvRef = new android.widget.VideoView[1];
        if (type == 1) {
            final TextView tvTxt = T(hostContext, "正在加载...", 14, c("EEEEEE"), false);
            android.widget.ScrollView sc = new android.widget.ScrollView(hostContext);
            sc.addView(tvTxt);
            box.addView(sc, new LinearLayout.LayoutParams(-1, dp(360)));
            final boolean[] fillDone = new boolean[1];
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                public void run() {
                    if (fillDone[0]) return;
                    try { tvTxt.setText("(内容解析超时，已跳过预览)"); } catch (Throwable e) {}
                    selfLog("favText 超时 lid=" + lid);
                }
            }, 12000);
            new Thread(new Runnable() {
                public void run() {
                    String t0 = "";
                    try { t0 = favTextContent(lid); } catch (Throwable e) {}
                    final String txt = t0;
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() {
                            fillDone[0] = true;
                            try {
                                String show = txt;
                                boolean truncated = false;
                                if (show.length() > 20000) { show = show.substring(0, 20000) + "\n\n…（内容过长，仅预览前 20000 字）"; truncated = true; }
                                tvTxt.setText(show.length() == 0 ? "(无文本内容)" : show);
                                try { if (show.length() <= 4000) tvTxt.setTextIsSelectable(true); } catch (Throwable e) {}
                            } catch (Throwable e) {}
                        }
                    });
                }
            }).start();
        } else if (type == 4) {
            String p = favPreviewPath(lid, type);
            if (p == null || p.isEmpty()) {
                box.addView(T(hostContext, "视频文件不可用", 12, c("999999"), false));
            } else if (favIsVideoFile(p)) {
                try {
                    final android.widget.VideoView vv = new android.widget.VideoView(hostContext);
                    final android.widget.SeekBar sb = new android.widget.SeekBar(hostContext);
                    final Button btnPlay = new Button(hostContext);
                    btnPlay.setText("暂停");
                    box.addView(vv, new LinearLayout.LayoutParams(-1, dp(300)));
                    LinearLayout ctrl = new LinearLayout(hostContext);
                    ctrl.setOrientation(LinearLayout.HORIZONTAL);
                    ctrl.setGravity(Gravity.CENTER_VERTICAL);
                    ctrl.addView(btnPlay, new LinearLayout.LayoutParams(-2, dp(40)));
                    LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, -2, 1);
                    sbLp.leftMargin = dp(8);
                    ctrl.addView(sb, sbLp);
                    final android.widget.TextView ftime = makeTimeLabel();
                    LinearLayout.LayoutParams ftimeLp = new LinearLayout.LayoutParams(-2, -2);
                    ftimeLp.leftMargin = dp(8);
                    ctrl.addView(ftime, ftimeLp);
                    box.addView(ctrl, new LinearLayout.LayoutParams(-1, -2));
                    vvRef[0] = vv;
                    final Handler vh = new Handler(Looper.getMainLooper());
                    final Runnable[] tick = new Runnable[1];
                    tick[0] = new Runnable() {
                        public void run() {
                            try {
                                if (vvRef[0] == null || !vvRef[0].isPlaying()) return;
                                int dur = vvRef[0].getDuration();
                                if (dur > 0) { sb.setMax(dur); sb.setProgress(vvRef[0].getCurrentPosition()); }
                                ftime.setText(fmtDuration(vvRef[0].getCurrentPosition()) + " / " + fmtDuration(dur));
                                vh.postDelayed(tick[0], 500);
                            } catch (Throwable e) {}
                        }
                    };
                    sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                        public void onProgressChanged(android.widget.SeekBar s, int prog, boolean fromUser) {
                            if (fromUser) { try { if (vvRef[0] != null) vvRef[0].seekTo(prog); } catch (Throwable e) {} }
                        }
                        public void onStartTrackingTouch(android.widget.SeekBar s) {}
                        public void onStopTrackingTouch(android.widget.SeekBar s) {}
                    });
                    btnPlay.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            try {
                                if (vvRef[0] == null) return;
                                if (vvRef[0].isPlaying()) { vvRef[0].pause(); btnPlay.setText("播放"); }
                                else { vvRef[0].start(); btnPlay.setText("暂停"); vh.postDelayed(tick[0], 500); }
                            } catch (Throwable e) {}
                        }
                    });
                    vv.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
                        public void onPrepared(android.media.MediaPlayer mp) {
                            try { if (vvRef[0] != null) { favFitVideoSize(vvRef[0], mp, dp(300)); vvRef[0].start(); } btnPlay.setText("暂停"); vh.postDelayed(tick[0], 500); } catch (Throwable e) {}
                        }
                    });
                    vv.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                        public void onCompletion(android.media.MediaPlayer mp) { try { btnPlay.setText("播放"); sb.setProgress(0); ftime.setText("00:00 / " + fmtDuration(mp.getDuration())); } catch (Throwable e) {} }
                    });
                    vv.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                        public boolean onError(android.media.MediaPlayer mp, int what, int extra) { return true; }
                    });
                    vv.setVideoPath(p);
                } catch (Throwable e) {
                    box.addView(T(hostContext, "视频预览失败", 12, c("999999"), false));
                }
            } else if (favIsImageFile(p)) {
                android.widget.ImageView iv = new android.widget.ImageView(hostContext);
                iv.setAdjustViewBounds(true);
                iv.setMaxHeight(dp(360));
                android.graphics.Bitmap bmp = decodeFavImage(p, 1600);
                if (bmp != null) iv.setImageBitmap(bmp);
                box.addView(iv, new LinearLayout.LayoutParams(-1, -2));
                box.addView(T(hostContext, "本地仅有首帧缩略图，视频原文件未缓存，暂时无法播放", 12, c("999999"), false));
            } else {
                box.addView(T(hostContext, "视频文件未缓存到本地，暂时无法播放", 12, c("999999"), false));
            }
        } else {
            try {
                String p = favPreviewPath(lid, type);
                android.widget.ImageView iv = new android.widget.ImageView(hostContext);
                iv.setAdjustViewBounds(true);
                iv.setMaxHeight(dp(440));
                if (p != null && !p.isEmpty()) {
                    android.graphics.Bitmap bmp = decodeFavImage(p, 1600);
                    if (bmp != null) iv.setImageBitmap(bmp);
                    else box.addView(T(hostContext, "图片解码失败", 12, c("999999"), false));
                    if (p.endsWith("_t")) box.addView(T(hostContext, "本地仅有缩略图，原图未缓存", 12, c("999999"), false));
                } else {
                    box.addView(T(hostContext, "图片文件不可用", 12, c("999999"), false));
                }
                box.addView(iv, new LinearLayout.LayoutParams(-1, -2));
            } catch (Throwable e) {
                box.addView(T(hostContext, "图片预览失败", 12, c("999999"), false));
            }
        }
        Button close = new Button(hostContext);
        close.setText("关闭");
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(pd); }
        });
        box.addView(close);
        pd.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface d) {
                try { if (vvRef[0] != null) vvRef[0].stopPlayback(); } catch (Throwable e) {}
            }
        });
        pd.setContentView(box);
        try {
            int[] ss = screenSize(act);
            int pw = ss[0] > 0 ? (int) (ss[0] * 0.92) : dp(340);
            if (pd.getWindow() != null) {
                pd.getWindow().setGravity(Gravity.CENTER);
                pd.getWindow().setLayout(pw, -2);
            }
        } catch (Throwable e) {}
        pd.show();
    } catch (Throwable e) {
        toast("预览失败:" + e.getMessage());
    }
}

TextView favCheckView() {
    TextView tv = new TextView(hostContext);
    tv.setTextSize(13);
    tv.setGravity(Gravity.CENTER);
    favApplyCheck(tv, false);
    return tv;
}

View favBuildRow(final Map m, final long[] sel, final Map checkMap, final android.app.Activity act) {
    final long lid = ((Long) m.get("lid")).longValue();
    final int type = ((Integer) m.get("type")).intValue();
    LinearLayout row = new LinearLayout(hostContext);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), dp(11), dp(12), dp(11));
    row.setBackgroundDrawable(roundedBg(10, -1));
    android.widget.FrameLayout thumbWrap = new android.widget.FrameLayout(hostContext);
    thumbWrap.setBackgroundDrawable(roundedBg(8, c("ECECEC")));
    android.widget.ImageView iv = new android.widget.ImageView(hostContext);
    iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
    thumbWrap.addView(iv, new android.widget.FrameLayout.LayoutParams(dp(56), dp(56)));
    String typeLabel = strOf(m.get("typeLabel"));
    if (type != 2 && type != 4 && type != 3) {
        TextView ph = T(hostContext, typeLabel.length() > 0 ? typeLabel.substring(0, 1) : "藏", 18, c("8A8A8A"), true);
        ph.setGravity(Gravity.CENTER);
        thumbWrap.addView(ph, new android.widget.FrameLayout.LayoutParams(dp(56), dp(56)));
    }
    if (type == 4) {
        TextView play = T(hostContext, "▶", 14, c("FFFFFF"), true);
        play.setGravity(Gravity.CENTER);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setShape(GradientDrawable.OVAL);
        cbg.setColor(-1946157056);
        play.setBackgroundDrawable(cbg);
        android.widget.FrameLayout.LayoutParams plp = new android.widget.FrameLayout.LayoutParams(dp(26), dp(26));
        plp.gravity = Gravity.CENTER;
        thumbWrap.addView(play, plp);
    }
    row.addView(thumbWrap, new LinearLayout.LayoutParams(dp(56), dp(56)));
    LinearLayout body = new LinearLayout(hostContext);
    body.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(0, -2, 1);
    bodyLp.leftMargin = dp(12);
    row.addView(body, bodyLp);
    TextView tvTitle = T(hostContext, strOf(m.get("title")), 15, c("1F1F1F"), true);
    tvTitle.setMaxLines(2);
    tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
    body.addView(tvTitle);
    TextView tvSummary = T(hostContext, strOf(m.get("summary")), 12, c("8A8A8A"), false);
    tvSummary.setMaxLines(2);
    tvSummary.setEllipsize(android.text.TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(-1, -2);
    sumLp.topMargin = dp(3);
    body.addView(tvSummary, sumLp);
    String tagsStr = "";
    Object tg = m.get("tags");
    if (tg instanceof List) {
        List tl = (List) tg;
        for (int i = 0; i < tl.size(); i++) {
            String one = strOf(tl.get(i));
            if (one.isEmpty()) continue;
            if (!tagsStr.isEmpty()) tagsStr += " / ";
            tagsStr += one;
        }
    }
    if (!tagsStr.isEmpty()) {
        TextView tvTags = T(hostContext, "标签 · " + tagsStr, 12, c("4C9AFF"), false);
        tvTags.setMaxLines(1);
        tvTags.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-1, -2);
        tagLp.topMargin = dp(3);
        body.addView(tvTags, tagLp);
    }
    final TextView check = favCheckView();
    row.addView(check, new LinearLayout.LayoutParams(dp(24), dp(24)));
    checkMap.put(Long.valueOf(lid), check);
    android.view.View.OnClickListener previewClick = new android.view.View.OnClickListener() {
        public void onClick(View v) {
            try { showFavPreview(act, type, lid); } catch (Throwable e) {}
        }
    };
    iv.setOnClickListener(previewClick);
    thumbWrap.setOnClickListener(previewClick);
    row.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
            sel[0] = lid;
            favRefreshChecks(checkMap, lid);
        }
    });
    loadFavThumb(iv, type, lid);
    return row;
}

void favStyleChips(Button[] chips, int[] filters, int cur) {
    for (int i = 0; i < chips.length; i++) {
        Button b = chips[i];
        if (b == null) continue;
        boolean on = filters[i] == cur;
        if (on) {
            b.setTextColor(c("FFFFFF"));
            b.setBackgroundDrawable(roundedBg(18, c("07C160")));
        } else {
            b.setTextColor(c("333333"));
            b.setBackgroundDrawable(roundedBg(18, c("E4E4E4")));
        }
    }
}

int renderFavRows(LinearLayout listBox, List items, String kw, int filter, long selLid, final long[] sel, Map checkMap, android.app.Activity act, List[] matchRef, int[] renderedRef) {
    listBox.removeAllViews();
    checkMap.clear();
    List match = new ArrayList();
    try {
        if (items != null) {
            for (int i = 0; i < items.size(); i++) {
                Map m = (Map) items.get(i);
                if (!favMatch(m, filter, kw)) continue;
                match.add(m);
            }
        }
    } catch (Throwable e) {
        selfLog("renderFavRows异常:" + e.getMessage());
    }
    matchRef[0] = match;
    renderedRef[0] = 0;
    if (match.isEmpty()) {
        listBox.addView(T(hostContext, (kw != null && !kw.isEmpty()) ? "没有匹配的收藏" : "没有可选收藏", 13, c("999999"), false));
    } else {
        favAppendRows(listBox, matchRef, renderedRef, sel, checkMap, act, 30);
    }
    favRefreshChecks(checkMap, selLid);
    return match.size();
}

// 懒加载：每次追加 batch 条，滚动到底再加载下一批，避免一次性渲染几千个 View 导致卡顿/崩溃
void favAppendRows(LinearLayout listBox, List[] matchRef, int[] renderedRef, long[] sel, Map checkMap, android.app.Activity act, int batch) {
    try {
        List match = matchRef[0];
        if (match == null) return;
        int total = match.size();
        int cap = 1000;
        int start = renderedRef[0];
        int end = start + batch;
        if (end > total) end = total;
        if (end > cap) end = cap;
        for (int i = start; i < end; i++) {
            Map m = (Map) match.get(i);
            View row = favBuildRow(m, sel, checkMap, act);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(6);
            listBox.addView(row, lp);
        }
        renderedRef[0] = end;
    } catch (Throwable e) { selfLog("favAppendRows异常:" + e.getMessage()); }
}

void showFavoritePicker(final Runnable onPick) {
    try {
        final android.app.Activity act = uiAct();
        if (act == null) {
            toast("当前无可用窗口，请稍后重试");
            return;
        }
        final Dialog dlg = new Dialog(act);
        styleDialog(dlg);
        final LinearLayout root = new LinearLayout(hostContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(12), dp(14), dp(10));
        root.setBackgroundDrawable(roundedBg(20, c("F2F2F2")));
        root.addView(dialogTitle("选择收藏"));
        root.addView(SP(hostContext, 8));

        final EditText etSearch = new EditText(hostContext);
        etSearch.setHint("搜索标题 / 来源 / 标签");
        etSearch.setTextSize(14);
        etSearch.setSingleLine(true);
        etSearch.setBackgroundDrawable(roundedBg(20, -1));
        etSearch.setPadding(dp(14), dp(9), dp(14), dp(9));
        root.addView(etSearch, new LinearLayout.LayoutParams(-1, -2));
        root.addView(SP(hostContext, 8));

        final int[] filters = { 2, 1, 3, 4, 0, -1 };
        final String[] names = { "图片", "文字", "语音", "视频", "其他", "全部" };
        final Button[] chips = new Button[6];
        final int[] cur = { -1 };
        LinearLayout filterWrap = new LinearLayout(hostContext);
        filterWrap.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < 2; r++) {
            LinearLayout fr = new LinearLayout(hostContext);
            fr.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(-1, -2);
            if (r > 0) frLp.topMargin = dp(6);
            filterWrap.addView(fr, frLp);
            for (int cc = 0; cc < 3; cc++) {
                final int idx = r * 3 + cc;
                Button b = new Button(hostContext);
                b.setText(names[idx]);
                b.setTextSize(13);
                b.setAllCaps(false);
                b.setPadding(0, dp(6), 0, dp(6));
                b.setTag(Integer.valueOf(idx));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1);
                if (cc > 0) blp.leftMargin = dp(6);
                fr.addView(b, blp);
                chips[idx] = b;
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Object t = v.getTag();
                        int ii = (t instanceof Integer) ? ((Integer) t).intValue() : 5;
                        cur[0] = filters[ii];
                        favStyleChips(chips, filters, cur[0]);
                        Object tag = root.getTag();
                        if (tag instanceof Runnable) ((Runnable) tag).run();
                    }
                });
            }
        }
        root.addView(filterWrap);
        root.addView(SP(hostContext, 6));

        final TextView tvCount = T(hostContext, "全部收藏 · 0 项", 12, c("8A8A8A"), false);
        root.addView(tvCount);
        root.addView(SP(hostContext, 4));

        final ScrollView sv = new ScrollView(hostContext);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(360)));
        final LinearLayout listBox = new LinearLayout(hostContext);
        listBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listBox);
        root.addView(sv);
        root.addView(SP(hostContext, 8));

        LinearLayout bottom = new LinearLayout(hostContext);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        Button btnBack = new Button(hostContext);
        btnBack.setText("返回");
        btnBack.setAllCaps(false);
        Button btnSave = new Button(hostContext);
        btnSave.setText("保存选择");
        btnSave.setAllCaps(false);
        btnSave.setTextColor(c("FFFFFF"));
        btnSave.setBackgroundDrawable(roundedBg(20, c("07C160")));
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, -2, 1);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, -2, 1);
        b2.leftMargin = dp(8);
        bottom.addView(btnBack, b1);
        bottom.addView(btnSave, b2);
        root.addView(bottom);

        final List all = new ArrayList();
        final List[] matchRef = new List[1];
        final int[] renderedRef = new int[1];
        final long[] sel = { draftLocalId };
        final Map checkMap = new HashMap();
        final String[] kw = { "" };
        final Runnable[] rebuild = new Runnable[1];
        final Runnable[] loadMore = new Runnable[1];
        rebuild[0] = new Runnable() {
            public void run() {
                try {
                    int shown = renderFavRows(listBox, all, kw[0], cur[0], sel[0], sel, checkMap, act, matchRef, renderedRef);
                    tvCount.setText(favFilterName(cur[0]) + "收藏 · " + renderedRef[0] + " / " + shown + " 项");
                } catch (Throwable e) {}
            }
        };
        root.setTag(rebuild[0]);

        etSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable s) {
                kw[0] = s == null ? "" : s.toString().trim();
                rebuild[0].run();
            }
        });

        btnBack.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { safeDismiss(dlg); }
        });
        btnSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (sel[0] <= 0L) { toast("请先选择一条收藏"); return; }
                    String lab = "";
                    for (int i = 0; i < all.size(); i++) {
                        Map m = (Map) all.get(i);
                        if (((Long) m.get("lid")).longValue() == sel[0]) {
                            lab = "[" + strOf(m.get("typeLabel")) + "] " + strOf(m.get("title"));
                            break;
                        }
                    }
                    if (lab.isEmpty()) lab = "收藏 " + sel[0];
                    draftLocalId = sel[0];
                    draftLocalIdLabel = lab;
                    draftPickId = String.valueOf(sel[0]);
                    draftPickName = lab;
                    if (onPick != null) onPick.run();
                    safeDismiss(dlg);
                } catch (Throwable e) {}
            }
        });

        favStyleChips(chips, filters, cur[0]);
        dlg.setContentView(root);
        try {
            int[] ss = screenSize(act);
            int pw = ss[0] > 0 ? (int) (ss[0] * 0.9) : dp(360);
            int svh = ss[1] > 0 ? (int) (ss[1] * 0.52) : dp(420);
            if (svh > dp(460)) svh = dp(460);
            sv.setLayoutParams(new LinearLayout.LayoutParams(-1, svh));
            if (dlg.getWindow() != null) dlg.getWindow().setLayout(pw, -2);
        } catch (Throwable e) {}
        dlg.show();

        loadMore[0] = new Runnable() {
            public void run() {
                try {
                    List match = matchRef[0];
                    if (match == null || renderedRef[0] >= match.size()) return;
                    favAppendRows(listBox, matchRef, renderedRef, sel, checkMap, act, 30);
                    tvCount.setText(favFilterName(cur[0]) + "收藏 · " + renderedRef[0] + " / " + match.size() + " 项");
                } catch (Throwable e) {}
            }
        };
        try {
            sv.setOnScrollChangeListener(new android.view.View.OnScrollChangeListener() {
                public void onScrollChange(View v, int sx, int sy, int osx, int osy) {
                    try {
                        List match = matchRef[0];
                        if (match == null || renderedRef[0] >= match.size()) return;
                        View child = (View) sv.getChildAt(0);
                        if (child == null) return;
                        int remain = child.getHeight() - sv.getHeight() - sy;
                        if (remain <= dp(260)) loadMore[0].run();
                    } catch (Throwable e) {}
                }
            });
        } catch (Throwable e) {}

        listBox.addView(T(hostContext, "正在载入收藏...", 13, c("999999"), false));
        thumbPool().execute(new Runnable() {
            public void run() {
                // 缓存新鲜(10分钟)直接秒开，不再重复加载
                boolean cacheFresh = favListCache != null && !favListCache.isEmpty()
                        && (System.currentTimeMillis() - favListCacheAt) < 600000L;
                // 无缓存时先拉 12 条快速首屏，随后后台补齐全量
                final List ff = cacheFresh ? favListCache : favLoadList(12);
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        all.clear();
                        all.addAll(ff);
                        rebuild[0].run();
                    }
                });
                if (cacheFresh) { return; }
                List loaded = favLoadList(500);
                favListCache = loaded;
                favListCacheAt = System.currentTimeMillis();
                final List fl = loaded;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        all.clear();
                        all.addAll(fl);
                        rebuild[0].run();
                    }
                });
            }
        });
    } catch (Throwable e) {
        logIf("showFavoritePicker异常:" + e.getMessage());
        toast("收藏列表获取失败:" + e.getMessage());
    }
}

// ==================== 规则存储 ====================
List<com.alibaba.fastjson2.JSONObject> getAllRules() {
    return rulesCache;
}
com.alibaba.fastjson2.JSONObject findRuleById(long id) {
    if (rulesCache == null) return null;
    for (int i = 0; i < rulesCache.size(); i++) {
        com.alibaba.fastjson2.JSONObject r = rulesCache.get(i);
        if (r != null && r.getLongValue("id") == id) return r;
    }
    return null;
}

long nextRuleId() {
    ruleSeq++;
    return ruleSeq;
}

void addRule(com.alibaba.fastjson2.JSONObject rule) {
    if (rulesCache == null) rulesCache = new ArrayList<com.alibaba.fastjson2.JSONObject>();
    rulesCache.add(rule);
}

void updateRule(com.alibaba.fastjson2.JSONObject rule) {
    if (rulesCache == null) return;
    long id = rule.getLongValue("id");
    for (int i = 0; i < rulesCache.size(); i++) {
        if (rulesCache.get(i).getLongValue("id") == id) {
            rulesCache.set(i, rule);
            return;
        }
    }
    rulesCache.add(rule);
}

void deleteRule(com.alibaba.fastjson2.JSONObject rule) {
    if (rulesCache == null) return;
    long id = rule.getLongValue("id");
    String idStr = String.valueOf(id);
    for (int i = rulesCache.size() - 1; i >= 0; i--) {
        if (rulesCache.get(i).getLongValue("id") == id) {
            rulesCache.remove(i);
        }
    }
    coolMap.remove(idStr);
    saveRules();
}

void clearAllRules() {
    if (rulesCache != null) rulesCache.clear();
    coolMap.clear();
    saveRules();
}

void saveRules() {
    try {
        com.alibaba.fastjson2.JSONArray arr = new com.alibaba.fastjson2.JSONArray();
        if (rulesCache != null) {
            for (int i = 0; i < rulesCache.size(); i++) arr.add(rulesCache.get(i));
        }
        putString(KEY_RULES, arr.toJSONString());
        String back = getString(KEY_RULES, "");
        selfLog("保存规则 " + rulesCache.size() + " 条, 回读长度=" + (back == null ? 0 : back.length()));
    } catch (Throwable e) {
        selfLog("saveRules异常:" + e.getMessage());
    }
}

void loadRules() {
    rulesCache = new ArrayList<com.alibaba.fastjson2.JSONObject>();
    try {
        String s = getString(KEY_RULES, "");
        if (s == null || s.isEmpty()) return;
        com.alibaba.fastjson2.JSONArray arr = JSON.parseArray(s);
        if (arr == null) return;
        for (int i = 0; i < arr.size(); i++) {
            Object o = arr.get(i);
            if (o instanceof com.alibaba.fastjson2.JSONObject) {
                com.alibaba.fastjson2.JSONObject jo = (com.alibaba.fastjson2.JSONObject) o;
                migrateRuleContents(jo);
                rulesCache.add(jo);
                long id = jo.getLongValue("id");
                if (id > ruleSeq) ruleSeq = id;
            }
        }
        selfLog("加载规则 " + rulesCache.size() + " 条");
    } catch (Throwable e) {
        selfLog("loadRules异常:" + e.getMessage());
    }
}

// ==================== 导入导出 ====================
void exportRules() {
    try {
        String dir = pluginDir == null ? "/sdcard" : pluginDir;
        java.io.File d = new java.io.File(dir);
        if (!d.exists()) d.mkdirs();
        String path = dir + "/关键词规则_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(new java.util.Date()) + ".json";
        com.alibaba.fastjson2.JSONArray arr = new com.alibaba.fastjson2.JSONArray();
        if (rulesCache != null) {
            for (int i = 0; i < rulesCache.size(); i++) arr.add(rulesCache.get(i));
        }
        java.io.FileWriter fw = new java.io.FileWriter(new java.io.File(path));
        fw.write(arr.toJSONString());
        fw.close();
        toast("已导出 " + rulesCache.size() + " 条规则 → " + path);
        selfLog("导出规则 → " + path);
    } catch (Throwable e) {
        toast("导出失败:" + e.getMessage());
    }
}

void importRules() {
    try {
        showFilePicker("json", new Runnable() {
            public void run() {
                doImport(draftPickedPath);
            }
        });
    } catch (Throwable e) {
        toast("导入失败:" + e.getMessage());
    }
}

void doImport(String path) {
    try {
        if (path == null || path.isEmpty()) { toast("未选择文件"); return; }
        java.io.File f = new java.io.File(path);
        if (!f.exists()) { toast("文件不存在"); return; }
        java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        com.alibaba.fastjson2.JSONArray arr = JSON.parseArray(sb.toString());
        if (arr == null || arr.isEmpty()) { toast("文件内容不是有效规则JSON"); return; }
        int added = 0;
        for (int i = 0; i < arr.size(); i++) {
            Object o = arr.get(i);
            if (!(o instanceof com.alibaba.fastjson2.JSONObject)) continue;
            com.alibaba.fastjson2.JSONObject jo = (com.alibaba.fastjson2.JSONObject) o;
            if (!jo.containsKey("keyword")) continue;
            if (jo.getJSONArray("contents") == null && !jo.containsKey("replyType")) continue;
            migrateRuleContents(jo);
            if (!jo.containsKey("id")) jo.put("id", nextRuleId());
            if (jo.getLongValue("id") <= 0) jo.put("id", nextRuleId());
            updateRule(jo);
            added++;
        }
        saveRules();
        toast("导入成功，新增/合并 " + added + " 条规则");
    } catch (Throwable e) {
        toast("导入失败:" + e.getMessage());
    }
}

// ==================== 消息监听与触发逻辑 ====================
void onHandleMsg(Object msg) {
    try {
        selfLog("onHandleMsg 进入");
         if (!getBoolean(KEY_MASTER, false)) { selfLog("拦截: 自动回复总开关未开启 kr_master=false"); return; }
         if (msg == null) return;
          if (msg.isSend()) { selfLog("拦截: 自己发送的消息 isSend=true"); return; }
          if (!msg.isText()) {
              aiOnHandleMsg(msg);
              return;
          }
         String talker = msg.getTalker();
         if (talker == null || talker.isEmpty()) return;
         String content = msg.getContent();
         if (content == null || content.isEmpty()) return;
         selfLog("消息通过基础检查 talker=" + talker + " content=" + (content.length() > 24 ? content.substring(0, 24) : content));

         // 权限控制（仅生效/仅排除 + 群聊/私聊白名单）
         boolean isGroup = msg.isGroupChat();
         if (!permissionOk(talker, isGroup)) { selfLog("拦截: 白名单未通过 群=" + isGroup + " wlMode=" + wlMode() + " 群白名单=" + wlList(KEY_WL_GROUPS) + " 好友白名单=" + wlList(KEY_WL_FRIENDS)); return; }
         // 后台开关：前台聊天不回复
         if (getBoolean(KEY_BG_ONLY, false) && isWxForeground()) { selfLog("拦截: 前台聊天不回复"); return; }
         // 电脑端回复时取消
         if (getBoolean(KEY_PC_CANCEL, false) && isPcSource(msg)) { selfLog("拦截: 电脑端在线"); return; }

           if (isGroup) {
               if (getBoolean(KEY_GROUP_AT_ONLY, false)) {
                   boolean atMe = atMeDetect(msg, content, talker);
                    if (!atMe) {
                        int probability = getInt("rai_random_probability", 0);
                        if (getBoolean(KEY_BOT_ENABLE, false) && probability > 0 && Math.random() * 100 < probability && !hasRecentMessageFromMe(talker)) {
                            selfLog("随机插话触发(仅@未命中) probability=" + probability);
                            replyAi(talker, isGroup, msg, content);
                        } else {
                           selfLog("拦截: 群聊仅@模式但未@我");
                       }
                       return;
                   }
               }
           } else {
              if (!getBoolean(KEY_NONFRIEND, false) && !isFriend(talker)) { selfLog("拦截: 非好友不回复"); return; }
          }
         // 定时时间段
         if (getBoolean(KEY_TIME_ENABLE, false) && !timeRangeOk()) { selfLog("拦截: 不在时间段内"); return; }
         // 全局次数
         if (dailyReached()) { selfLog("拦截: 每日次数已达上限"); return; }

         selfLog("全部前置检查通过 群=" + isGroup + " 机器人=" + getBoolean(KEY_BOT_ENABLE, false) + " 点歌=" + getBoolean(KEY_MUSIC_ENABLE, false) + " 规则开关=" + getBoolean(KEY_RULES_MASTER, true) + " AI=" + getBoolean(KEY_AI_ENABLE, false));
         final Object fmsg = msg;
         final String ftalker = talker;
         final String fcontent = content;
         final boolean fgroup = isGroup;

         // AI 快捷指令（机器人开关开启时）：&问 或 ask 问 走 AI 直答
         if (getBoolean(KEY_BOT_ENABLE, false) && (fcontent.startsWith("&") || fcontent.toLowerCase().startsWith("ask "))) {
             String query = fcontent.startsWith("&") ? fcontent.substring(1).trim() : fcontent.substring(4).trim();
             if (!query.isEmpty()) {
                 replyDirect(ftalker, fgroup, fmsg, query);
                 return;
             }
         }

         // 点歌机器人
         if (getBoolean(KEY_MUSIC_ENABLE, false)) {
             String mkw = getString("card_music_commands", "点歌");
             if (!mkw.isEmpty() && fcontent.contains(mkw)) {
                 replyMusic(ftalker, fgroup, fmsg, fcontent);
                 return;
             }
         }
         // 关键词规则匹配
         if (getBoolean(KEY_RULES_MASTER, true)) {
             com.alibaba.fastjson2.JSONObject rule = matchRule(fcontent);
             selfLog("规则匹配: 规则数=" + (rulesCache == null ? 0 : rulesCache.size()) + " 结果=" + (rule == null ? "未命中" : ("命中 id=" + rule.getLongValue("id"))));
             if (rule != null) {
                 if (coolActive(rule)) { selfLog("拦截: 同词规则均在冷却中"); return; }
                 final com.alibaba.fastjson2.JSONObject frule = rule;
                 if (pendingReplies.get() >= MAX_PENDING_REPLIES) { selfLog("拦截: 回复并发超限 pending=" + pendingReplies.get()); return; }
                 pendingReplies.incrementAndGet();
                 new Thread(new Runnable() {
                     public void run() {
                         try {
                             randomDelay();
                             synchronized (replyLock) {
                                 boolean ok = sendReply(ftalker, frule, fgroup, fmsg);
                                 if (ok) {
                                     markCool(frule);
                                     bumpDaily();
                                     if (getBoolean(KEY_SHOW_TIP, false)) toast("已自动回复");
                                 }
                             }
                         } catch (Throwable e) {
                             selfLog("回复执行异常:" + e.getMessage());
                         } finally {
                             pendingReplies.decrementAndGet();
                         }
                     }
                 }).start();
                 return;
             }
         }
        // AI 消息自动回复：机器人基础开关为AI总闸；开着时AI兜底开启则未命中消息必回，AI兜底关闭则按概率随机插话
        if (!getBoolean(KEY_BOT_ENABLE, false)) {
            selfLog("机器人基础开关关闭 AI兜底/插话停用");
        } else if (getBoolean(KEY_AI_ENABLE, false)) {
            replyAi(ftalker, fgroup, fmsg, fcontent);
        } else {
            int probability = getInt("rai_random_probability", 0);
            if (probability > 0 && Math.random() * 100 < probability && !hasRecentMessageFromMe(ftalker)) {
                selfLog("随机插话触发 probability=" + probability);
                replyAi(ftalker, fgroup, fmsg, fcontent);
            }
        }
    } catch (Throwable e) {
        selfLog("onHandleMsg异常:" + e.getMessage());
    }
}

// 定时时间段校验（支持跨天）
boolean timeRangeOk() {
    try {
        String r = getString(KEY_TIME_RANGE, "");
        if (r == null || r.isEmpty()) return true;
        int idx = r.indexOf("-");
        if (idx <= 0) return true;
        String a = r.substring(0, idx).trim();
        String b = r.substring(idx + 1).trim();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
        int sa = parseHm(a);
        int sb = parseHm(b);
        if (sa < 0 || sb < 0) return true;
        if (sa <= sb) return nowMin >= sa && nowMin <= sb;
        return nowMin >= sa || nowMin <= sb;
    } catch (Throwable e) {
        return true;
    }
}

int parseHm(String s) {
    try {
        int idx = s.indexOf(":");
        if (idx <= 0) return -1;
        int h = Integer.parseInt(s.substring(0, idx).trim());
        int m = Integer.parseInt(s.substring(idx + 1).trim());
        if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
        return h * 60 + m;
    } catch (Throwable e) {
        return -1;
    }
}

boolean isWxForeground() {
    try {
        return getTopActivity() != null;
    } catch (Throwable e) {
        return true;
    }
}

boolean isPcSource(Object msg) {
    try {
        String src = null;
        Object s = null;
        try { s = invokeMethod(msg, "getMsgSource"); } catch (Throwable e) { }
        if (s == null) {
            try { s = getField(msg, "source"); } catch (Throwable e2) { }
        }
        if (s == null) {
            try { s = getField(msg, "msgSource"); } catch (Throwable e2) { }
        }
        if (s == null) {
            try { s = invokeMethod(msg, "getSource"); } catch (Throwable e2) { }
        }
        if (s == null) return false;
        String low = s.toString().toLowerCase();
        if (low.isEmpty()) return false;
        if (low.indexOf("<pcsource") >= 0 || low.indexOf("pcsource") >= 0
            || low.indexOf("pcclient") >= 0 || low.indexOf("pcsrc") >= 0) return true;
        if (low.indexOf("windows") >= 0 || low.indexOf("winphone") >= 0
            || low.indexOf("desktop") >= 0 || low.indexOf("macos") >= 0
            || low.indexOf("mac os") >= 0 || low.indexOf("macbook") >= 0) return true;
        if (low.indexOf("ipad") >= 0) return true;
        if (hasWord(low, "pc") || hasWord(low, "mac") || hasWord(low, "win")) return true;
    } catch (Throwable e) { }
    return false;
}

boolean hasWord(String low, String w) {
    if (low == null || w == null || w.isEmpty()) return false;
    int idx = 0;
    while (true) {
        int i = low.indexOf(w, idx);
        if (i < 0) return false;
        boolean leftOk = i == 0 || !Character.isLetterOrDigit(low.charAt(i - 1));
        boolean rightOk = (i + w.length() >= low.length()) || !Character.isLetterOrDigit(low.charAt(i + w.length()));
        if (leftOk && rightOk) return true;
        idx = i + 1;
    }
}

boolean inExcludeList(String talker) {
    try {
        List<String> list = loadExcludeList();
        if (list.isEmpty()) return false;
        for (int i = 0; i < list.size(); i++) {
            String t = list.get(i);
            if (t == null || t.isEmpty()) continue;
            if (t.equals(talker)) return true;
            String nick = friendName(talker);
            if (nick != null && !nick.isEmpty() && (nick.equals(t) || nick.contains(t) || t.contains(nick))) return true;
        }
    } catch (Throwable e) { }
    return false;
}

String friendName(String wxid) {
    try {
        String n = getFriendRemarkName(wxid);
        if (n != null && !n.isEmpty()) return n;
        return getFriendNickName(wxid);
    } catch (Throwable e) {
        return "";
    }
}

boolean isFriend(String talker) {
    try {
        refreshFriendCache();
        if (friendCache == null) return true;
        return friendCache.contains(talker);
    } catch (Throwable e) {
        return true;
    }
}

void refreshFriendCache() {
    try {
        long now = System.currentTimeMillis();
        if (friendCache != null && now - friendCacheTs < 60000) return;
        Set<String> set = new HashSet<String>();
        Object list = getFriendListInfo();
        if (list instanceof List) {
            List l = (List) list;
            for (int i = 0; i < l.size(); i++) {
                Object o = l.get(i);
                if (o instanceof Map) {
                    Map m = (Map) o;
                    Object w = m.get("wxid");
                    if (w != null) set.add(w.toString());
                }
            }
        }
        friendCache = set;
        friendCacheTs = now;
    } catch (Throwable e) { }
}

boolean containsAny(String content, String kws) {
    if (kws == null || kws.isEmpty()) return false;
    String[] arr = kws.split(",");
    for (int i = 0; i < arr.length; i++) {
        String k = arr[i].trim();
        if (!k.isEmpty() && content.contains(k)) return true;
    }
    return false;
}

// 关键词规则匹配
// 剥离消息开头的 @名称 前缀（群聊@我时 content 带 @昵称，会导致全匹配规则无法命中）
String stripAtPrefix(String content) {
    if (content == null) return "";
    String t = content.trim();
    try {
        String self = null;
        try { self = getLoginWxid(); } catch (Throwable e) { }
        String[] mine = new String[3];
        try { mine[0] = getFriendNickName(self); } catch (Throwable e) { }
        try { mine[1] = getFriendRemarkName(self); } catch (Throwable e) { }
        mine[2] = getString(KEY_BOT_NAME, "");
        for (int i = 0; i < mine.length; i++) {
            String nm = mine[i];
            if (nm == null || nm.isEmpty() || "null".equals(nm)) continue;
            String esc = java.util.regex.Pattern.quote(nm.trim());
            String nt = t.replaceFirst("^\\s*@\\s*" + esc + "[\\s\\u00A0\\u2005]*", "").trim();
            if (!nt.equals(t)) t = nt;
        }
        for (int pass = 0; pass < 3; pass++) {
            String nt = t.replaceFirst("^\\s*@\\S+[\\s\\u00A0\\u2005]*", "").trim();
            if (nt.equals(t)) break;
            t = nt;
        }
    } catch (Throwable e) { }
    return t;
}

// 词边界匹配：关键词前后为行首尾或空白/标点（兼容 @昵称 前缀，含空格昵称也能命中）
boolean wordBoundaryContains(String text, String kw) {
    if (text == null || kw == null || kw.isEmpty()) return false;
    try {
        String esc = java.util.regex.Pattern.quote(kw);
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("(?<=^|[\\s\\p{Punct}\\u00A0\\u2005])" + esc + "(?=$|[\\s\\p{Punct}\\u00A0\\u2005])");
        return p.matcher(text).find();
    } catch (Throwable e) {
        return text.contains(kw);
    }
}

com.alibaba.fastjson2.JSONObject matchRule(String content) {
    if (rulesCache == null) return null;
    String plain = stripAtPrefix(content);
    java.util.List<com.alibaba.fastjson2.JSONObject> ready = new ArrayList<com.alibaba.fastjson2.JSONObject>();
    com.alibaba.fastjson2.JSONObject cooled = null;
    for (int i = 0; i < rulesCache.size(); i++) {
        com.alibaba.fastjson2.JSONObject rule = rulesCache.get(i);
        if (rule.containsKey("enabled") && !rule.getBooleanValue("enabled")) continue;
        String kw = rule.getString("keyword");
        if (kw == null || kw.isEmpty()) continue;
        boolean full = rule.getBooleanValue("fullMatch");
        String[] arr = kw.split(",");
        for (int j = 0; j < arr.length; j++) {
            String k = arr[j].trim();
            if (k.isEmpty()) continue;
            boolean hit;
            if (full) {
                hit = wordBoundaryContains(content, k) || wordBoundaryContains(plain, k);
            } else {
                hit = content.contains(k) || plain.contains(k);
            }
            if (hit) {
                if (rule.getBooleanValue("coolEnable") && coolActive(rule)) {
                    if (cooled == null) cooled = rule;
                } else {
                    ready.add(rule);
                }
                break;
            }
        }
    }
    if (ready.isEmpty()) return cooled;
    int ri = (int) (Math.random() * ready.size());
    return ready.get(ri);
}

// 冷却
boolean coolActive(com.alibaba.fastjson2.JSONObject rule) {
    try {
        if (!rule.getBooleanValue("coolEnable")) return false;
        String id = String.valueOf(rule.getLongValue("id"));
        Long until = coolMap.get(id);
        if (until != null && System.currentTimeMillis() < until.longValue()) return true;
        return false;
    } catch (Throwable e) {
        return false;
    }
}

void markCool(com.alibaba.fastjson2.JSONObject rule) {
    try {
        if (!rule.getBooleanValue("coolEnable")) return;
        long coolT = rule.getLongValue("coolTime");
        if (coolT <= 0) coolT = 60;
        coolMap.put(String.valueOf(rule.getLongValue("id")), Long.valueOf(System.currentTimeMillis() + coolT * 1000L));
    } catch (Throwable e) { }
}

// 全局每日次数
String todayKey() {
    return KEY_DAILY_CNT + new java.text.SimpleDateFormat("yyyyMMdd").format(new java.util.Date());
}

boolean dailyReached() {
    try {
        if (!getBoolean(KEY_MAX_ENABLE, false)) return false;
        int max = getInt(KEY_MAX_DAILY, 0);
        if (max <= 0) return false;
        return getInt(todayKey(), 0) >= max;
    } catch (Throwable e) {
        return false;
    }
}

void bumpDaily() {
    try {
        if (!getBoolean(KEY_MAX_ENABLE, false)) return;
        int max = getInt(KEY_MAX_DAILY, 0);
        if (max <= 0) return;
        putInt(todayKey(), getInt(todayKey(), 0) + 1);
    } catch (Throwable e) { }
}

// 随机延迟
void randomDelay() {
    try {
        if (!getBoolean(KEY_DELAY_ENABLE, false)) return;
        String r = getString(KEY_DELAY_RANGE, "");
        if (r == null || r.isEmpty()) return;
        int idx = r.indexOf("-");
        if (idx <= 0) return;
        long a = Long.parseLong(r.substring(0, idx).trim());
        long b = Long.parseLong(r.substring(idx + 1).trim());
        if (a < 0) a = 0;
        if (b < a) b = a;
        long d = a;
        if (b > a) d = a + (long) (new java.util.Random().nextDouble() * (b - a));
        if (d > 0) Thread.sleep(d);
    } catch (Throwable e) { }
}

// ==================== 多类型回复发送 ====================
String buildText(String base, boolean isGroup, Object msg) {
    String out = base;
    if (getBoolean(KEY_SIGN_ENABLE, false)) {
        String sign = getString(KEY_SIGN, "");
        if (sign != null && !sign.isEmpty()) out = out + "\n" + sign;
    }
    if (isGroup && getBoolean(KEY_AUTO_AT, false)) {
        try {
            String sender = (String) invokeMethod(msg, "getSendTalker");
            if (sender != null && !sender.isEmpty()) {
                out = "[AtWx=" + sender + "] " + out;
            }
        } catch (Throwable e) { }
    }
    return out;
}

// WAV采样率若不在Silk支持集(8000/12000/16000/24000)则最近邻重采样到24000Hz写入outPath并返回; 无需处理时返回原路径且不创建outPath
String wavEnsure24k(String wavPath, String outPath) {
    try {
        java.io.File f = new java.io.File(wavPath);
        int len = (int) f.length();
        if (len <= 44) return wavPath;
        byte[] hdr = new byte[44];
        java.io.FileInputStream fis = new java.io.FileInputStream(f);
        int hr = fis.read(hdr);
        if (hr < 44) { fis.close(); return wavPath; }
        if (!(hdr[0] == 'R' && hdr[1] == 'I' && hdr[2] == 'F' && hdr[3] == 'F')) { fis.close(); return wavPath; }
        int fmtTag = (hdr[20] & 0xFF) | ((hdr[21] & 0xFF) << 8);
        int ch = (hdr[22] & 0xFF) | ((hdr[23] & 0xFF) << 8);
        int sr = (hdr[24] & 0xFF) | ((hdr[25] & 0xFF) << 8) | ((hdr[26] & 0xFF) << 16) | ((hdr[27] & 0xFF) << 24);
        int bits = (hdr[34] & 0xFF) | ((hdr[35] & 0xFF) << 8);
        if (fmtTag != 1 || ch != 1 || bits != 16) { fis.close(); return wavPath; }
        if (sr == 8000 || sr == 12000 || sr == 16000 || sr == 24000) { fis.close(); return wavPath; }
        if (sr <= 0) { fis.close(); return wavPath; }
        byte[] pcm = new byte[len - 44];
        int rd = 0;
        while (rd < pcm.length) {
            int n = fis.read(pcm, rd, pcm.length - rd);
            if (n < 0) break;
            rd += n;
        }
        fis.close();
        int inS = pcm.length / 2;
        if (inS <= 0) return wavPath;
        long outS = ((long) inS * 24000L) / sr;
        if (outS <= 0 || outS > 100000000L) return wavPath;
        byte[] outPcm = new byte[(int) outS * 2];
        for (int i = 0; i < (int) outS; i++) {
            int pos = (int) (((long) i * sr) / 24000L);
            if (pos >= inS) pos = inS - 1;
            outPcm[i * 2] = pcm[pos * 2];
            outPcm[i * 2 + 1] = pcm[pos * 2 + 1];
        }
        java.io.FileOutputStream fos = new java.io.FileOutputStream(outPath);
        int dLen = outPcm.length;
        int fSize = 36 + dLen;
        fos.write(new byte[]{'R','I','F','F'});
        fos.write(new byte[]{(byte)(fSize & 0xFF), (byte)((fSize >> 8) & 0xFF), (byte)((fSize >> 16) & 0xFF), (byte)((fSize >> 24) & 0xFF)});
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
        fos.write(new byte[]{(byte)(dLen & 0xFF), (byte)((dLen >> 8) & 0xFF), (byte)((dLen >> 16) & 0xFF), (byte)((dLen >> 24) & 0xFF)});
        fos.write(outPcm);
        fos.close();
        selfLog("本地音频wavEnsure24k 重采样 sr=" + sr + "->24000 samples=" + inS + "->" + outS);
        return outPath;
    } catch (Throwable e) {
        selfLog("wavEnsure24k异常:" + e.getMessage());
        try { java.io.File bad = new java.io.File(outPath); if (bad.exists()) bad.delete(); } catch (Throwable e2) {}
        return wavPath;
    }
}

// 本地音频转Silk后发送(框架sendVoice按真实文件头自动转码, 部分格式需先手动转Silk)
boolean sendLocalAudioAsVoice(final String talker, final String path) {
    boolean lockHeld = false;
    try {
        java.io.File src = new java.io.File(path);
        if (!src.exists() || !src.isFile()) {
            selfLog("本地音频发送: 文件不存在或非文件 path=" + path);
            return false;
        }
        boolean isNative = path.toLowerCase().endsWith(".silk") || path.toLowerCase().endsWith(".amr");
        String outPath = path;
        String srcPath = path;
        if (!isNative) {
            long lw = System.currentTimeMillis();
            while (!audioBusy.compareAndSet(false, true)) {
                if (System.currentTimeMillis() - lw > 180000) {
                    selfLog("本地音频: 等待媒体转码锁超时(180s) 放弃 path=" + path);
                    return false;
                }
                try { Thread.sleep(200); } catch (Throwable e) { return false; }
            }
            lockHeld = true;
            selfLog("本地音频: 获取媒体转码锁 开始串行转码+发送");
            String dir = pluginDir == null ? "/sdcard" : pluginDir;
            java.io.File dd = new java.io.File(dir + "/data");
            try { if (!dd.exists()) dd.mkdirs(); } catch (Throwable e) {}
            outPath = dir + "/data/voice_" + System.currentTimeMillis() + ".silk";
            selfLog("本地音频开始转Silk 源=" + path + " 目标=" + outPath);
            long st = System.currentTimeMillis();
            int ftype = 0;
            try {
                Object fo = getFileType(path);
                if (fo instanceof Number) ftype = ((Number) fo).intValue();
            } catch (Throwable e) {}
            selfLog("本地音频getFileType=" + ftype);
            if (ftype == 3) {
                String twav = dir + "/data/wav24_" + System.currentTimeMillis() + ".wav";
                String r = wavEnsure24k(path, twav);
                if (r.equals(path)) {
                    try { java.io.File nf = new java.io.File(twav); if (nf.exists()) nf.delete(); } catch (Throwable e) {}
                } else {
                    srcPath = r;
                    selfLog("本地音频WAV采样率非Silk支持集 已重采样24000Hz " + path + " -> " + r);
                }
            }
            Object cr = autoToSilk(srcPath, outPath, 24000);
            boolean cOk = cr instanceof Boolean ? ((Boolean) cr).booleanValue()
                    : (cr instanceof Number ? ((Number) cr).intValue() == 0 : false);
            long outLen = 0;
            long outDur = 0;
            if (cOk) {
                try {
                    java.io.File sf2 = new java.io.File(outPath);
                    outLen = sf2.exists() ? sf2.length() : 0;
                    Object d = getDuration(outPath);
                    if (d instanceof Number) outDur = ((Number) d).longValue();
                } catch (Throwable e) {}
                if (outLen < 100 || outDur <= 0) {
                    selfLog("本地音频转Silk产物无效 len=" + outLen + " dur=" + outDur + " 判定转码失败");
                    cOk = false;
                }
            }
            selfLog("本地音频转Silk结果=" + cr + " ok=" + cOk + " 耗时=" + (System.currentTimeMillis() - st) + "ms 产物len=" + outLen + " dur=" + outDur);
            if (!cOk) {
                selfLog("本地音频转Silk失败/无效 回退直接sendVoice src=" + srcPath);
                return postSendVoiceWait(talker, srcPath);
            }
        }
        long durMs = 0;
        try {
            Object d = getDuration(outPath);
            if (d instanceof Number) durMs = ((Number) d).longValue();
        } catch (Throwable e) {}
        int durSec = durMs > 0 ? (int) (durMs / 1000) : 3;
        if (durSec <= 0) durSec = 3;
        boolean sent = postSendVoiceWait(talker, outPath, durSec);
        selfLog("本地音频发送 sent=" + sent + " durSec=" + durSec + " 源=" + path);
        if (sent && durSec >= 30) {
            long buff = 2500;
            if (durSec >= 300) buff = 15000;
            else if (durSec >= 180) buff = 12000;
            else if (durSec >= 120) buff = 10000;
            else if (durSec >= 60) buff = 7000;
            else if (durSec >= 30) buff = 4000;
            try { Thread.sleep(buff); } catch (Throwable e) {}
            selfLog("本地音频: 长语音发送后缓冲" + buff + "ms 等待native上传结算 避免下一条转码与前一条上传并行叠加");
        }
        if (!isNative) {
            final String tmp = outPath;
            final String tmpSrc = srcPath.equals(path) ? null : srcPath;
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                public void run() {
                    try { java.io.File tf = new java.io.File(tmp); if (tf.exists()) tf.delete(); } catch (Throwable e) {}
                    if (tmpSrc != null) {
                        try { java.io.File tf2 = new java.io.File(tmpSrc); if (tf2.exists()) tf2.delete(); } catch (Throwable e) {}
                    }
                }
            }, 300000);
        }
        return sent;
    } catch (Throwable e) {
        selfLog("sendLocalAudioAsVoice异常:" + e.getMessage());
        return false;
    } finally {
        if (lockHeld) {
            audioBusy.set(false);
            selfLog("本地音频: 释放媒体转码锁");
        }
    }
}

// 语音发送优先子线程直调(避免大语音反复post主线程造成ANR/崩溃)；直调失败(需要主线程的框架)再退回主线程执行一次
boolean postSendVoiceWait(final String talker, final String audioPath) {
    try {
        boolean sent = false;
        try {
            sent = sendVoice(talker, audioPath);
            selfLog("sendVoice子线程直调 sent=" + sent);
        } catch (Throwable e) {
            selfLog("sendVoice子线程直调异常:" + e.getMessage());
        }
        if (!sent) {
            final boolean[] s2 = {false};
            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    try { s2[0] = sendVoice(talker, audioPath); } catch (Throwable e) {
                        selfLog("sendVoice主线程兜底异常:" + e.getMessage());
                    }
                    latch.countDown();
                }
            });
            try { latch.await(30, java.util.concurrent.TimeUnit.SECONDS); } catch (Throwable e) {}
            sent = s2[0];
        }
        return sent;
    } catch (Throwable e) {
        selfLog("postSendVoiceWait异常:" + e.getMessage());
        return false;
    }
}

// 语音发送优先子线程直调(三参)；失败退回主线程三参→二参
boolean postSendVoiceWait(final String talker, final String audioPath, final int durationSec) {
    try {
        boolean sent = false;
        try {
            sent = sendVoice(talker, audioPath, durationSec);
            selfLog("sendVoice子线程直调(三参) sent=" + sent + " dur=" + durationSec);
        } catch (Throwable e) {
            selfLog("sendVoice三参子线程直调异常:" + e.getMessage());
        }
        if (!sent) {
            final boolean[] s2 = {false};
            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                public void run() {
                    try { s2[0] = sendVoice(talker, audioPath, durationSec); } catch (Throwable e) {
                        selfLog("sendVoice三参主线程兜底异常:" + e.getMessage());
                        try { s2[0] = sendVoice(talker, audioPath); } catch (Throwable e2) {}
                    }
                    latch.countDown();
                }
            });
            try { latch.await(30, java.util.concurrent.TimeUnit.SECONDS); } catch (Throwable e) {}
            sent = s2[0];
        }
        return sent;
    } catch (Throwable e) {
        selfLog("postSendVoiceWait三参异常:" + e.getMessage());
        return false;
    }
}

boolean sendReply(String talker, com.alibaba.fastjson2.JSONObject rule, boolean isGroup, Object msg) {
    List<com.alibaba.fastjson2.JSONObject> contents = ruleContents(rule);
    if (contents.isEmpty()) return false;
    boolean anyOk = false;
    for (int i = 0; i < contents.size(); i++) {
        com.alibaba.fastjson2.JSONObject c = contents.get(i);
        if (c == null) continue;
        if (c.containsKey("enabled") && !c.getBooleanValue("enabled")) continue;
        try {
            if (sendOneReply(talker, c, isGroup, msg)) anyOk = true;
            if (i < contents.size() - 1) Thread.sleep(300);
        } catch (Throwable e) {
            selfLog("sendReply内容异常 idx=" + i + ":" + e.getMessage());
        }
    }
    return anyOk;
}

boolean sendOneReply(String talker, com.alibaba.fastjson2.JSONObject content, boolean isGroup, Object msg) {
    if (!krLoaded) return false;
    String type = content.getString("type");
    if (type == null) type = "text";
    String c = content.getString("content");
    if (c == null) c = "";
    String content0 = c;
    try {
        if ("text".equals(type)) {
            sendText(talker, buildText(content0, isGroup, msg));
            return true;
        } else if ("localAudio".equals(type)) {
            if (!new java.io.File(content0).exists()) return false;
            return sendLocalAudioAsVoice(talker, content0);
        } else if ("image1".equals(type)) {
            if (!new java.io.File(content0).exists()) return false;
            sendImage(talker, content0);
            return true;
        } else if ("video".equals(type)) {
            if (!new java.io.File(content0).exists()) return false;
            sendVideo(talker, content0);
            return true;
        } else if ("gif".equals(type)) {
            if (!new java.io.File(content0).exists()) return false;
            sendEmoji(talker, content0);
            return true;
        } else if ("favorite".equals(type)) {
            String lid = content0.trim();
            if (lid.isEmpty()) return false;
            try {
                sendFavorite(talker, Long.parseLong(lid));
            } catch (Throwable e) {
                sendFavorite(talker, lid);
            }
            return true;
        } else if ("groupCard".equals(type)) {
            String sender = resolveSenderWxid(msg, talker);
            String[] gids = content0.split(";;;");
            boolean any = false;
            for (int j = 0; j < gids.length; j++) {
                String gid = gids[j].trim();
                if (gid.isEmpty()) continue;
                try {
                    inviteChatroomMember(gid, sender);
                    any = true;
                } catch (Throwable e) {
                    selfLog("groupCard邀请异常 gid=" + gid + ":" + e.getMessage());
                }
                if (j < gids.length - 1) {
                    try { Thread.sleep(300); } catch (Throwable e) { }
                }
            }
            return any;
        } else if ("card".equals(type)) {
            String[] wxids = content0.split(";;;");
            boolean any = false;
            for (int j = 0; j < wxids.length; j++) {
                String wid = wxids[j].trim();
                if (wid.isEmpty()) continue;
                sendShareCard(talker, wid);
                any = true;
                if (j < wxids.length - 1) {
                    try { Thread.sleep(300); } catch (Throwable e) { }
                }
            }
            return any;
        } else if ("file".equals(type)) {
            if (!new java.io.File(content0).exists()) return false;
            sendFile(talker, content0);
            return true;
        } else if ("netText".equals(type)) {
            long nt0 = System.currentTimeMillis();
            String resp = httpGet(content0, 20000);
            long ntCost = System.currentTimeMillis() - nt0;
            if (resp == null) {
                selfLog("netText失败 返回null 耗时=" + ntCost + "ms url=" + content0);
                return false;
            }
            if (resp.isEmpty()) {
                selfLog("netText失败 空响应 耗时=" + ntCost + "ms url=" + content0);
                return false;
            }
            if (resp.length() > 1500) {
                selfLog("netText响应较大 len=" + resp.length() + " 前100=" + resp.substring(0, 100));
            }
            sendText(talker, buildText(resp, isGroup, msg));
            return true;
        } else if ("netImage".equals(type)) {
            String p = downloadNet(content0, "jpg");
            if (p == null) return false;
            String got = sniffMediaType(p);
            selfLog("netImage下载嗅探 got=" + got + " url=" + content0);
            if ("image".equals(got)) {
                sendImage(talker, p);
                return true;
            }
            selfLog("netImage下载内容非图片 got=" + got + " url=" + content0);
            return false;
        } else if ("netGif".equals(type)) {
            String p = downloadNet(content0, "gif");
            if (p == null) return false;
            String got = sniffMediaType(p);
            if ("image".equals(got)) {
                if (isRealGif(p)) {
                    sendEmoji(talker, p);
                    return true;
                }
                selfLog("netGif下载内容非GIF动画(静态图片) 建议改用网络图片类型 url=" + content0);
                return false;
            }
            selfLog("netGif下载内容非图片 got=" + got + " url=" + content0);
            return false;
        } else if ("netVideo".equals(type)) {
            String p = downloadNet(content0, "mp4");
            if (p == null) return false;
            String got = sniffMediaType(p);
            if ("video".equals(got)) {
                sendVideo(talker, p);
                return true;
            }
            selfLog("netVideo下载内容非视频 got=" + got + " url=" + content0);
            return false;
        } else if ("netAudio".equals(type)) {
            String p = downloadNet(content0, "mp3");
            if (p == null) return false;
            String got = sniffMediaType(p);
            selfLog("netAudio下载嗅探 got=" + got + " url=" + content0);
            if ("voice".equals(got)) {
                return sendLocalAudioAsVoice(talker, p);
            }
            if ("video".equals(got)) {
                selfLog("netAudio下载到视频内容 改按视频发送 url=" + content0);
                sendVideo(talker, p);
                return true;
            }
            selfLog("netAudio下载内容非音频(接口可能返回HTML/文字/JSON) got=" + got + " url=" + content0);
            return false;
        }
    } catch (Throwable e) {
        selfLog("sendOneReply异常 type=" + type + ":" + e.getMessage());
        return false;
    }
    return false;
}

// 清理 Hchat/Cache 下插件自己产生的临时文件: 网络媒体下载 kr_*、TTS语音下载 ws_/mf_/fa_/ms_*、识图图片回调 Hchat_ImageCallback_*
// 只删除早于各自保留阈值的旧文件(网络/TTS 10分钟, 图片回调 30分钟覆盖会话回溯期), 避免误删正在发送或回溯识图引用的文件
void tryPluginCacheCleanIfDue() {
    try {
        long now = System.currentTimeMillis();
        if (now - lastPluginCacheClean < 120000L) return;
        lastPluginCacheClean = now;
        String dir = cacheDir;
        if (dir == null || dir.isEmpty()) dir = "/sdcard";
        java.io.File d = new java.io.File(dir);
        if (!d.isDirectory()) return;
        java.io.File[] fs = d.listFiles();
        if (fs == null || fs.length == 0) return;
        long keepNet = 10 * 60 * 1000L;
        long keepImgCb = 30 * 60 * 1000L;
        int removed = 0;
        for (int i = 0; i < fs.length; i++) {
            java.io.File f = fs[i];
            if (f == null || !f.isFile()) continue;
            String n = f.getName();
            if (n == null) continue;
            boolean isNet = n.startsWith("kr_") || n.startsWith("ws_") || n.startsWith("mf_") || n.startsWith("fa_") || n.startsWith("ms_");
            boolean isImgCb = n.startsWith("Hchat_ImageCallback_");
            if (!isNet && !isImgCb) continue;
            long age = now - f.lastModified();
            long threshold = isImgCb ? keepImgCb : keepNet;
            if (age > threshold) {
                try { if (f.delete()) removed++; } catch (Throwable e) {}
            }
        }
        if (removed > 0) selfLog("清理Hchat/Cache旧文件 " + removed + " 个 dir=" + dir);
    } catch (Throwable e) {
        selfLog("清理Hchat/Cache异常:" + e.getMessage());
    }
}

String downloadNet(String url, String ext) {
    tryPluginCacheCleanIfDue();
    Object[] hit = null;
    try { hit = (Object[]) dlUrlCache.get(url); } catch (Throwable e) {}
    if (hit != null) {
        long ts = ((Long) hit[1]).longValue();
        if (System.currentTimeMillis() - ts < 60000) {
            String cp = (String) hit[0];
            if (cp != null && new java.io.File(cp).exists()) {
                selfLog("downloadNet 命中60s缓存 复用 url=" + url);
                return cp;
            }
        } else {
            dlUrlCache.remove(url);
        }
    }
    try {
        String dir = cacheDir;
        if (dir == null || dir.isEmpty()) dir = "/sdcard";
        String lastErr = "";
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                String name = "kr_" + System.currentTimeMillis() + "_" + new java.util.Random().nextInt(100000) + "." + ext;
                String p = downloadFile(url, dir + "/" + name, 20000);
                if (p == null) {
                    lastErr = "downloadFile返回null";
                } else {
                    String resolved = extractRealMedia(p, url, ext);
                    if (resolved != null) {
                        try { dlUrlCache.put(url, new Object[]{resolved, new Long(System.currentTimeMillis())}); if (dlUrlCache.size() > 200) dlUrlCache.clear(); } catch (Throwable e2) {}
                        return resolved;
                    }
                    lastErr = "非媒体内容且提取不到媒体URL";
                }
            } catch (Throwable e) {
                lastErr = String.valueOf(e.getMessage());
            }
            selfLog("downloadNet 第" + attempt + "次失败(" + lastErr + ") url=" + url);
            if (attempt < 3) {
                try { Thread.sleep(1000L * attempt); } catch (Throwable e2) {}
            }
        }
        selfLog("downloadNet 重试3次均失败 url=" + url);
        return null;
    } catch (Throwable e) {
        selfLog("downloadNet异常 url=" + url + ":" + e.getMessage());
        return null;
    }
}

// 下载内容若不是直接媒体(HTML/JSON包装), 提取其中媒体URL二次下载
String extractRealMedia(String path, String baseUrl, String ext) {
    try {
        String sniff = sniffMediaType(path);
        if ("image".equals(sniff) || "video".equals(sniff) || "voice".equals(sniff)) return path;
        java.io.File f = new java.io.File(path);
        if (f == null || !f.exists() || f.length() <= 0 || f.length() > 2L * 1024 * 1024) return null;
        byte[] bytes = new byte[(int) f.length()];
        java.io.FileInputStream fis = new java.io.FileInputStream(f);
        int n = 0;
        try { n = fis.read(bytes); } catch (Throwable e) {} finally { try { fis.close(); } catch (Throwable e) {} }
        if (n <= 0) return null;
        String text = new String(bytes, 0, n, "UTF-8").replace("\\/", "/").replace("\\u002F", "/");
        String inner = pickMediaUrl(text, baseUrl, ext);
        if (inner == null || inner.length() < 12) {
            selfLog("下载内容非媒体也提取不到媒体URL size=" + f.length() + " url=" + baseUrl);
            try { f.delete(); } catch (Throwable e2) {}
            return null;
        }
        selfLog("下载内容为包装文本 提取到媒体URL: " + (inner.length() > 100 ? inner.substring(0, 100) : inner) + " url=" + baseUrl);
        try { f.delete(); } catch (Throwable e2) {}
        String dir = cacheDir;
        if (dir == null || dir.isEmpty()) dir = "/sdcard";
        String name = "kr_" + System.currentTimeMillis() + "_" + new java.util.Random().nextInt(100000) + "." + ext;
        return downloadFile(inner, dir + "/" + name, 20000);
    } catch (Throwable e) {
        selfLog("extractRealMedia异常:" + e.getMessage());
        return null;
    }
}

String pickMediaUrl(String text, String baseUrl, String ext) {
    String want = "image";
    if ("mp3".equals(ext) || "wav".equals(ext) || "amr".equals(ext) || "aac".equals(ext)) want = "voice";
    else if ("mp4".equals(ext)) want = "video";
    String prefix = "";
    try {
        if (baseUrl != null) {
            int s = baseUrl.indexOf("://");
            if (s > 0) {
                int e = baseUrl.indexOf("/", s + 3);
                prefix = e > 0 ? baseUrl.substring(0, e) : baseUrl;
            }
        }
    } catch (Throwable e) {}
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://[^\\s\"'<>]+").matcher(text);
    while (m.find()) {
        String u = m.group().trim();
        if (u.length() < 12) continue;
        String lo = u.toLowerCase();
        int k = mediaUrlKind(lo);
        if (k == 1 && "image".equals(want)) return u;
        if (k == 2 && "video".equals(want)) return u;
        if (k == 3 && "voice".equals(want)) return u;
    }
    java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("//[^\\s\"'<>]+\\.(jpg|jpeg|png|gif|webp|bmp|mp4|mov|webm|mkv|mp3|wav|m4a|amr|aac|silk)[^\\s\"'<>]*").matcher(text);
    while (m2.find()) {
        String u = m2.group().trim();
        int k = mediaUrlKind(u.toLowerCase());
        String full = u.startsWith("//") ? "https:" + u : (u.startsWith("/") ? prefix + u : u);
        if (k == 1 && "image".equals(want)) return full;
        if (k == 2 && "video".equals(want)) return full;
        if (k == 3 && "voice".equals(want)) return full;
    }
    return null;
}

int mediaUrlKind(String lo) {
    if (lo.contains(".jpg") || lo.contains(".jpeg") || lo.contains(".png") || lo.contains(".gif") || lo.contains(".webp") || lo.contains(".bmp") || lo.contains(".avif")) return 1;
    if (lo.contains(".mp4") || lo.contains(".webm") || lo.contains(".mov") || lo.contains(".mkv") || lo.contains("video/") || lo.contains("mimetype=video")) return 2;
    if (lo.contains(".mp3") || lo.contains(".wav") || lo.contains(".amr") || lo.contains(".m4a") || lo.contains(".aac") || lo.contains(".silk") || lo.contains("audio/") || lo.contains("mimetype=audio")) return 3;
    return 0;
}

boolean isRealGif(String path) {
    try {
        java.io.File f = new java.io.File(path);
        if (f == null || !f.exists() || f.length() < 6) return false;
        java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r");
        byte[] h = new byte[6];
        int n = raf.read(h);
        raf.close();
        if (n < 6) return false;
        String s = new String(h, 0, 6, "ISO-8859-1");
        return "GIF87a".equals(s) || "GIF89a".equals(s);
    } catch (Throwable e) {
        selfLog("isRealGif异常:" + e.getMessage());
        return false;
    }
}

String sniffMediaType(String path) {
    try {
        java.io.File f = new java.io.File(path);
        if (f == null || !f.exists() || f.length() < 8) return "unknown";
        java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r");
        byte[] h = new byte[12];
        int n = raf.read(h);
        raf.close();
        if (n < 8) return "unknown";
        int b0 = h[0] & 0xFF, b1 = h[1] & 0xFF, b2 = h[2] & 0xFF, b3 = h[3] & 0xFF;
        if (b0 == 0xFF && b1 == 0xD8) return "image";
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return "image";
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46) return "image";
        if (b0 == 0x42 && b1 == 0x4D) return "image";
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46) {
            if (h[8] == 0x57 && h[9] == 0x41 && h[10] == 0x56 && h[11] == 0x45) return "voice";
            if (h[8] == 0x41 && h[9] == 0x56 && h[10] == 0x49 && h[11] == 0x20) return "video";
            return "image";
        }
        if (h[4] == 0x66 && h[5] == 0x74 && h[6] == 0x79 && h[7] == 0x70) return mp4TrackType(path);
        if (b0 == 0x1A && b1 == 0x45 && b2 == 0xDF && b3 == 0xA3) return "video";
        if (b0 == 0x23 && b1 == 0x21 && b2 == 0x41 && b3 == 0x4D) return "voice";
        if (b0 == 0x49 && b1 == 0x44 && b2 == 0x33) return "voice";
        if (b0 == 0x46 && b1 == 0x4C && b2 == 0x56) return "voice";
        if (b0 == 0xFF && (b1 & 0xE0) == 0xE0 && (b1 & 0x06) != 0) return "voice";
        return "unknown";
    } catch (Throwable e) {
        selfLog("sniffMediaType异常:" + e.getMessage());
        return "unknown";
    }
}

String mp4TrackType(String path) {
    try {
        java.io.File f = new java.io.File(path);
        if (f == null || !f.exists() || f.length() < 12) return "video";
        long maxLen = Math.min(f.length(), 2 * 1024 * 1024L);
        byte[] buf = new byte[(int) maxLen];
        java.io.FileInputStream fis = new java.io.FileInputStream(f);
        int m = 0;
        try { m = fis.read(buf); } catch (Throwable e) {} finally { try { fis.close(); } catch (Throwable e) {} }
        if (m < 12) return "video";
        String txt = new String(buf, 0, m, "ISO-8859-1");
        boolean hasVideo = txt.indexOf("vide") >= 0;
        boolean hasAudio = txt.indexOf("soun") >= 0;
        if (hasAudio && !hasVideo) return "voice";
        return "video";
    } catch (Throwable e) {
        selfLog("mp4TrackType异常:" + e.getMessage());
        return "video";
    }
}

String resolveSenderWxid(Object msg, String talker) {
    try {
        Object s = invokeMethod(msg, "getSendTalker");
        if (s != null && s.toString().trim().length() > 0) return s.toString().trim();
        Object f = invokeMethod(msg, "getFromUser");
        if (f != null && f.toString().trim().length() > 0) return f.toString().trim();
    } catch (Throwable e) { }
    return talker == null ? "" : talker.trim();
}

void replyDirect(final String talker, final boolean isGroup, final Object msg, final String query) {
    new Thread(new Runnable() {
        public void run() {
            try {
                processDirectChat(talker, query);
                bumpDaily();
            } catch (Throwable e) { }
        }
    }).start();
}

// 点歌机器人：调用多平台点歌引擎搜索并发音乐卡片/语音
void replyMusic(final String talker, final boolean isGroup, final Object msg, final String content) {
    new Thread(new Runnable() {
        public void run() {
            try {
                randomDelay();
                String sender = "";
                long msgId = 0;
                try { sender = (String) msg.getSendTalker(); } catch (Throwable e) { }
                try { msgId = msg.getMsgId(); } catch (Throwable e) { }
                String dgText = content == null ? "" : content.trim();
                String dgClean = stripAtPrefix(dgText);
                selfLog("点歌触发 talker=" + talker + " text=" + (dgClean.length() > 24 ? dgClean.substring(0, 24) : dgClean));
                String vkw = getString("voice_music_commands", "语音点歌");
                if (vkw != null && !vkw.isEmpty()) {
                    int vidx = dgClean.indexOf(vkw);
                    if (vidx >= 0) {
                        String payload = dgClean.substring(vidx + vkw.length()).trim();
                        if (!payload.isEmpty()) {
                            selfLog("语音点歌命令 processVoiceCommand payload=" + payload);
                            processVoiceCommand("点歌 " + payload, talker, msgId, sender);
                            selfLog("语音点歌 processVoiceCommand 已返回");
                            bumpDaily();
                            return;
                        }
                    }
                }
                String mkw = getString("card_music_commands", "点歌");
                boolean dgKnown = dgText.startsWith("点歌") || dgText.startsWith("QQ点歌")
                    || dgText.startsWith("网易点歌") || dgText.startsWith("酷狗点歌")
                    || dgText.startsWith("酷我点歌") || dgText.startsWith("汽水点歌")
                    || dgText.startsWith("咪咕点歌");
                if (!dgKnown && mkw != null && !mkw.isEmpty()) {
                    String song = "";
                    if (dgText.startsWith(mkw)) {
                        song = dgText.substring(mkw.length()).trim();
                    } else {
                        int idx = dgText.indexOf(mkw);
                        if (idx >= 0) song = dgText.substring(idx + mkw.length()).trim();
                    }
                    if (!song.isEmpty()) dgText = "点歌 " + song;
                }
                processMusicCommand(dgText, talker, msgId, sender);
                selfLog("点歌 processMusicCommand 已返回");
                bumpDaily();
            } catch (Throwable e) {
                selfLog("replyMusic异常:" + e.getMessage());
            }
        }
    }).start();
}

// 网易云搜索并发送音乐卡片
boolean sendSongCard(String talker, String song) {
    try {
        String u = "https://music.163.com/api/cloudsearch/pc/?type=1&limit=1&s="
            + java.net.URLEncoder.encode(song, "UTF-8");
        String json = httpGet(u, 15000);
        if (json == null || json.isEmpty()) return false;
        com.alibaba.fastjson2.JSONObject obj = JSON.parseObject(json);
        com.alibaba.fastjson2.JSONObject result = obj == null ? null : obj.getJSONObject("result");
        if (result == null) return false;
        com.alibaba.fastjson2.JSONArray songs = result.getJSONArray("songs");
        if (songs == null || songs.isEmpty()) return false;
        com.alibaba.fastjson2.JSONObject first = songs.getJSONObject(0);
        String title = first.getString("name");
        if (title == null || title.isEmpty()) return false;
        long id = first.getLongValue("id");
        String author = "";
        com.alibaba.fastjson2.JSONArray ar = first.getJSONArray("ar");
        if (ar != null && !ar.isEmpty()) {
            com.alibaba.fastjson2.JSONObject a0 = ar.getJSONObject(0);
            String an = a0.getString("name");
            if (an != null) author = an;
        }
        String album = "";
        com.alibaba.fastjson2.JSONObject al = first.getJSONObject("al");
        if (al != null) {
            String pu = al.getString("picUrl");
            if (pu != null) album = pu;
        }
        String playUrl = "https://music.163.com/song?id=" + id;
        sendXmlMsg(talker, musicCardXml(title, author, playUrl, album));
        selfLog("点歌成功: " + title + " - " + author + " id=" + id);
        return true;
    } catch (Throwable e) {
        selfLog("sendSongCard异常:" + e.getMessage());
        return false;
    }
}

// 微信音乐卡片 XML（type=76）
String musicCardXml(String title, String singer, String url, String album) {
    String appid = "wxf0a80d0ac2e82aa7";
    String safeTitle = escapeXml(title);
    String safeSinger = escapeXml(singer);
    String safeUrl = escapeXml(url);
    String safeAlbum = escapeXml(album);
    return "<msg>"
        + "<appmsg appid=\"" + appid + "\" sdkver=\"\">"
        + "<title>" + safeTitle + "</title>"
        + "<des>" + safeSinger + "</des>"
        + "<action>view</action>"
        + "<type>76</type>"
        + "<url>" + safeUrl + "</url>"
        + "<dataurl>" + safeUrl + "</dataurl>"
        + "<songalbumurl>" + safeAlbum + "</songalbumurl>"
        + "<songlyric></songlyric>"
        + "<musicShareItem>"
        + "<mvCoverUrl>" + safeAlbum + "</mvCoverUrl>"
        + "<mvSingerName>" + safeSinger + "</mvSingerName>"
        + "<mid>getlinkmid_</mid>"
        + "</musicShareItem>"
        + "</appmsg>"
        + "</msg>";
}

String escapeXml(String s) {
    if (s == null) return "";
    return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
}

// AI 消息自动回复
void replyAi(final String talker, final boolean isGroup, final Object msg, final String content) {
    new Thread(new Runnable() {
        public void run() {
            try {
                randomDelay();
                selfLog("AI兜底回复 触发 talker=" + talker + " content=" + (content.length() > 24 ? content.substring(0, 24) : content));
                processDirectChat(talker, content);
                selfLog("AI兜底 DeepSeek 已返回");
                bumpDaily();
            } catch (Throwable e) { selfLog("AI兜底异常:" + e.getMessage()); }
        }
    }).start();
}
