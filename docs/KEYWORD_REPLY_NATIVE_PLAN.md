# 关键词回复全原生化：AI 与点歌复用核对

状态：用户已选择 A 全原生方案。识图、TTS、表情和语音点歌女声配置已原生接线，生产入口与原生设置页已切换，关键词回复专用 BeanShell 资源已清理；JVM 原生回归 375 项通过。待完成全套件回归、单次 R8 云构建和 user 999 真机验收。1109 仅作为历史回退记录。

## 决策

关键词回复并入模块原生规则执行与 Miuix 设置体系，复用智聊、小智、音乐发送和网络内容处理；最终关键词回复路径不依赖 BeanShell。共用服务、配置和 UI 组件，触发策略分别管理。共享 ScriptMessageHook/ScriptSendButtonHook 的 Kotlin 工具类名称不等于执行脚本，需按实际调用链判断依赖。

## 已核对源码与修正

- `hooks/items/autoreply/AutoReplyRuntime.kt`：`requestAi` 已实现按 talker 的多轮历史、system prompt 更新、contextLimit 裁剪、流式/非流式互相回退。此前“原生只有单轮”的说法错误。
- `hooks/items/musicorder/QQMusicClient.kt`、`QQMusicOrderRuntime.kt`：独立原生 QQ 点歌已存在，之前只盘点小智的酷狗脚本桥接，遗漏了这条实现。
- `AutoReplySettings.kt`：智聊有多配置档案与当前激活配置。小智使用独立 WebSocket/OTA/控制台配置，不能把旧 OpenAI HTTP 地址直接填入小智。
- 原生 AI 的请求、回复发送函数和 QQ 点歌 `process/submit` 多为 private；现有代码可复用，但尚无面向其它功能的完整公共服务接口。
- `countAndCheck` 的键为 rule.id|talker|sender，使用内存 Map，无日期；与旧插件每日上限不等价。`excludedKeywords` 已在原生规则模型中存在，无需重复新增。
- 只删除关键词专属引擎装载和 assets；`CompatRuntime.moduleApkPath()` 属于共享兼容层，不因本功能迁移而直接删除。

## AI 能力对比

| 能力 | 模块原生 | 关键词插件 | 处理方式 |
| --- | --- | --- | --- |
| OpenAI 兼容文本请求 | 智聊，支持模型、地址、Key、人设、多配置 | DeepSeek 命名的兼容 chat completions 请求 | 复用智聊，不再维护插件 HTTP 客户端 |
| 多轮历史 | 按会话存 user/assistant/system，并按轮数裁剪 | 收集群内消息，带发言人、时间、过期、人设后拼成提示词 | 复用传输，补机器人上下文策略；二者不能直接视为相同 |
| 流式 | 支持 SSE，累计完成后返回文本；失败回退非流式 | 主聊天请求设置 stream=false | 复用原生；不能宣称已经逐 token 发微信 |
| 小智 | WebSocket、会话与连接复用、语音分段/合并、Opus/SILK、MCP | 此 ai_engine 主聊天不是小智协议 | 作为可选原生后端，沿用模块小智设置 |
| 群聊陪聊 | 规则触发 | 概率、名称/@触发、焦点续聊、500/1000ms 消息合并 | 在规则/机器人策略层补齐，不另写请求引擎 |
| 回复表现 | 文字/引用/小智语音 | 概率引用、分句气泡、打字延迟、表情情绪策略 | 策略层保留对应语义 |
| 识图 | 当前 AutoReply 请求体是字符串 content，未实现此插件的图文联动 | onImageDownload、等待图片、image_url 请求与独立识图配置 | 需要原生多模态适配，不能以小智语音替代识图 |
| TTS | 小智语音、Android TTS 相关链路 | system、悟声、Fa、微软等语音服务（失效魔方服务已移除） | 不等价；独有服务若保留须增加原生适配器 |

智聊历史当前按 talker 组织，抽公共服务时需决定配置/账号/用途隔离，避免不同模型、人设或机器人混用上下文；按会话有序执行，不能让一个慢 AI 请求阻塞所有本地规则发送。关闭功能或账号切换须取消待执行发送并清理相应资源。

## 点歌能力对比

原生 QQMusicClient：Desktop 搜索，失败用 smartbox+详情；歌词请求；Obtain/CgiGetTempVkey/UrlGetVkey 获取播放地址。原生 QQMusicOrderRuntime：卡片、歌曲转语音、封面/歌手替换、自定义歌手、会话名单、自己指令拦截、临时音频清理。语音发送仍依赖宿主现有语音 API 能力和有效播放地址，源码具备不等于本轮已验证接口可用。

插件 diange_engine：网易云、QQ、酷狗、酷我、汽水、咪咕六平台；指定平台指令、通用点歌、平台失败切换、单独语音指令；按平台自定义 API URL 与 JSON 字段映射、解析源及语音可用状态、QQ UIN 等。

因此 QQ 卡片/语音可以复用原生，另外五个平台与自定义 API/跨平台回退不能直接由原生 QQ 替代。统一 MusicService，QQMusicProvider 复用现成 QQMusicClient；其余能力逐个成为原生 Provider，不再放回脚本。

插件 AI 内的 `runMusicPlugin` 名字有误导：卡片分支直接调用自身 `getQQMusic`；语音分支走 QQ/酷我等优先级处理，未统一调用 diange_engine 六平台分发。原生化应合并这两份重复音乐实现。

## 小智 MCP 的三个路径

1. 官方 Music MCP：上游服务能力，不等于本地六平台搜索实现。
2. `aeonlab_share_music`：原生分享已有播放直链，只负责发卡片，不负责根据歌名搜索。
3. `aeonlab_kugou_order_music` 和 `maybeFallbackKugouTool`：两处旧脚本调用已改为 NativeMusicTool → MusicService 的原生酷狗调用，保留 session TTL 和模型工具调用后的兜底抑制。

全原生后，本地点歌工具与兜底统一调用 MusicService；显式酷狗请求须调用酷狗 Provider，不能静默用 QQ 冒充。通用点歌可按配置选择平台/回退顺序。工具返回应报告搜索/发送的真实结果，不把任务入队当作发送成功。

## 调用边界与接线约束（部分服务已抽取，入口尚未接通）

- 原生规则处理器负责权限、@、白黑名单、后台/电脑端过滤、每日限额、冷却、AI 兜底与快捷指令。
- AiReplyService 复用智聊/小智实现，输入账号/会话/发送者/请求内容/配置引用，返回文本或有明确所有权的音频结果。
- MusicService 输入真实目标、发送者、歌名、平台、卡片/语音模式，返回搜索/发送结果；独立 QQ 点歌和小智 MCP 均接此服务。
- 公共发送层复用 WeChatApis 与定时任务网络内容处理；收到同一消息只能由一个权威入口进行关键词处理，禁止以合成消息重新投递到所有监听器。
- 服务是否可调用与各自动触发入口的开关分开；关键词功能获准调用服务不应顺带开启独立 QQ 指令监听或普通自动回复，避免重复发送。
- 界面复用 Miuix 组件与现有配置管理入口；补充插件独有策略，不重造另一套 AI/点歌设置。

## 配置与验收

旧 config.prop 和数据目录保留只读备份；API URL 拆分时保留自定义完整路径，不靠固定 /v1 猜测；旧 AI 配置作为新命名智聊配置导入，不覆盖用户已有配置或激活项。图片模型、多 TTS、多平台字段需完整迁移或给出明确未完成状态，不静默丢弃。

已集中完成规则/UI/配置迁移、AI/识图/TTS/表情策略与生产单入口接线；女声按旧语义作为语音点歌来源配置保留。关键词专用 BeanShell 路径已删除，旧目录仅作为迁移输入。

验收覆盖：智聊多轮与跨会话隔离、小智文字/语音/MCP、QQ卡片/语音、六平台选择与失败切换、自定义 API、AI 自然语言点歌、图片等待/识别、旧配置迁移重试、关闭后在途结果、账号切换、同消息一次响应。运行端网络接口和微信发送仅 user 999 验证，不触碰 user 0/10；云端 R8 构建，不本地 Gradle。


## 实施检查点：共用服务与规则调度内核（未提交）

本检查点只记录已写入工作区并执行回归的内容，不代表第一期或全原生验收完成。

- `AiReplyService.kt` 已从自动回复抽取，`AutoReplyRuntime` 委托同一套请求实现；按账号、用途、会话和模型/地址/凭据/人设隔离历史，清空上下文后丢弃旧代次返回结果。仍是累计完整回答后返回文本，未实现逐 token 微信发送。
- `MusicService.kt` 已抽取 QQ 搜索、卡片与音频下载/发送。独立 QQ 点歌入口委托服务，入队时捕获账号，搜索及每次发送前复查有效性，销毁使在途结果失效；取消不等于中断底层网络调用。另五个平台已有 NativeMusicProvider 的搜索、解析和自定义字段映射，已做注入网络回归；真实接口可用性未验证。
- `KeywordReplyLegacyConfig.kt` 保留全部原始键和规则/步骤原件；`fullMatch` 保留为词边界包含、同词随机单规则、按规则 ID 全局冷却。候选快照始终 `activationReady=false`，没有自动启用发送。
- `KeywordReplyConfigMigration.kt` 使用内容指纹备份、临时文件 fsync 与原子改名，所有源文件复查均受 8 MiB 上限约束；重试同时验证原始备份。运行端接线必须传入与 `ScriptPluginBridge` 一致的 `script_plugin_locks/<目录路径 hash>.lock`，以避免读取写入中的 Properties。当前迁移器未调用运行端配置目录，不会修改真机旧配置。
- `KeywordReplyPolicy.kt` 提供原生门禁、关键词词边界、跨午夜时段和有限延迟解析。未知账号、目标、好友身份或前台状态涉及发送门禁时失败关闭；无效时间段也拒绝，属于相对旧插件容错逻辑的明确收紧。
- `KeywordReplyRuleEngine.kt` 提供规则子开关、随机单规则、跨会话冷却、账号隔离的按日期计数、有界串行队列（总计 20 任务）与代次失效。入队不记冷却/限额，真正执行时再次复查，成功发送后记账。`day` 在执行时读取；运行端必须注入真实持久化计数、当前账号/功能开关/实时门禁有效性以及微信发送。待切换的 KeywordReplyNativeRuntime 已通过单一 message 新增入口调用该内核；生产 KeywordReplyRuntime 尚未启用它。

### 回归边界

原始 `scripts/tests/keyword_reply/baseline.json` 保留不重录。严格 `verify` 会继续报告原生化有意改变的文件；新增 `verify-native` 只允许 `KeywordReplyFeature.kt`、`MiuixSettingsPage.kt`、`AutoReplyRuntime.kt` 和 `QQMusicOrderRuntime.kt` 四处原生化改动，逐项打印待审查差异，其余 17 个保护文件必须保持原指纹。设置页白名单仅供关键词迁移入口及小智废弃点歌插件字段清理；主题、分组、免打扰、悬浮图标、定时任务和 QQ 客户端/配置均未放宽保护。允许列表仅限定范围，不替代代码审查和运行验证。

回归跑手从 10 套扩为 13 套，新增原生迁移/策略/调度、AI 本地 HTTP、音乐服务/真实独立点歌运行时。一次完整运行 13/13 通过；随后修改的原生与音乐套件须单独重新通过。音乐测试只用本地 HTTP 和微信 API fixture，真实平台网络、微信发送和 Android 音频解码仍待 user 999 验证。

### 仍需完成，完成前不集中提交或触发云构建

1. 单一权威原生消息入口与执行器接线；实现并验证旧入口退出、规则发送、功能关闭/重开、账号切换和同消息一次响应。
2. Miuix 原生规则、门禁、迁移预检和机器人配置入口；复用现有选择器及设置组件。
3. 原始 AI 配置导入为独立命名档案，不覆盖现有激活项；机器人上下文、快捷指令、兜底/概率、识图及多 TTS 策略。
4. 六平台 Provider、自定义 API 字段映射、跨平台失败切换以及小智两处脚本点歌调用的原生替换。
5. 覆盖未适配项后移除关键词专属 BeanShell 装载及 assets；最终集中代码审查、提交、一次 R8 云构建和 user 999 验收。

当前 `KeywordReplyFeature.kt` 已使用原生运行端，`MiuixSettingsPage.kt` 已直接渲染原生关键词回复设置页；尚未完成本轮 R8 构建与真机验收。


## 运行端与策略回归检查点（继续实施，未提交）

- `KeywordReplyNativeRuntime`、`KeywordReplyIngress`、`KeywordReplyRuleExecutor` 与 `KeywordReplySender` 已纳入 JVM 编译及本地 HTTP 回归。覆盖安装幂等、未就绪拒绝、去重、规则顺序、签名/艾特、关闭、账号切换、持久化计数和网络临时文件清理。微信发送仍使用 fixture，不属于真机验收。
- 网络媒体补齐头部嗅探：HTML/JSON 不得冒充图片/音频/视频，网络 GIF 拒绝静态图片；网络音频实际为视频时保留旧版按视频发送的行为。MP4 轨道嗅探与旧版一样使用最多 2 MiB 的有界扫描，并不等同完整媒体解码校验。
- `KeywordReplyMusicPolicy` 已实现旧指令别名、卡片/语音区分、临时歌手、六平台优先顺序和失败切换。它目前为待接线策略，不能描述为机器人点歌已经切换。
- `MusicService` 自定义源失败后会尝试同平台内置源；取消后不再继续下一次搜索，封面/音频读取与发送前均复查有效性。不能据此宣称取消已中断阻塞中的底层网络调用。
- `KeywordReplyBotPolicy` 已实现 `&` / `ask` 快捷指令、`#` / @ / 名称触发、60 秒同发送者焦点、概率触发及按账号/会话隔离的带昵称和过期时间上下文。它尚未连接 AI 调度、合并消息、识图等待及 TTS，不能把策略回归视为机器人端到端完成。
- `KeywordReplyActivation` 在分配运行资源前检查版本、规则结构、重复标识和未适配类型；机器人现已具备调度与服务装配；开启机器人时检查所选 AI 档案的地址、密钥和模型。识图、语音、表情、引用和女声仍由门禁明确拒绝，不能以人工改写 `activationReady` 绕过。
- 本轮曾完整运行 13/13 套件通过；新增媒体、机器人策略及激活核对后，重新执行受影响的 native/music 套件。最终计数以回归日志和交付记录为准。

下一步为跑完整回归、集中提交、触发一次 R8 云构建并在 user 999 单次安装验证；当前未提交、未构建、未安装。


## 原生配置编辑基础（已接入生产入口，待构建验收）

已执行撤回不完整实验入口的脚本，`native_engine` 开关和要求切回旧引擎编辑的限制已移除。生产入口已统一切换为原生运行端；旧路径只保留迁移读取，不再作为运行或编辑入口。

- `KeywordReplyConfigStore` 将可编辑 `config.json` 与内容寻址的只读迁移候选分开。首次导入后不再用旧配置覆盖编辑结果；以修订号阻止过期页面覆盖，文件锁保护读写，临时文件 fsync 后原子改名，读取与写入均限制 8 MiB。损坏文件明确报错，不当作首次初始化覆盖。
- `KeywordReplySettingsModel` 提供规则及步骤增删、规则排序、类型联动和机器人字段编辑。排序重建数组，防止 JSONObject 数组的索引替换导致丢规则；会话提示词增删保留其他字段；冷却值保留旧配置支持范围，不强行裁到一天。
- `KeywordReplyRuleEditorPage`、`KeywordReplyStepEditorPage` 与 `KeywordReplyBotEditorPage` 已拆分为 Miuix 页面组件。当前仅落盘，尚未接入父页面路由、联系人/文件选择器与统一保存流程，也尚未经过 Android/Compose 编译验证。未提供手填联系人 ID 的替代入口。
- 新增 ConfigStoreRegression 与 SettingsModelRegression，并纳入 native JVM 跑手；这不构成 Android UI 或真机验收。本轮全量 13/13 套件通过，日志为 `/root/work/keyword-native-current-suites.log`。页面组件不在这些 JVM 套件的编译范围内。

剩余工作仍包括父页面与统一保存、AI 档案编辑、权限与媒体选择器、识图/TTS/表情/引用/女声能力，以及生产单入口切换和旧资源清理。当前原生能力已完成接线，提交构建前仍需通过本轮全套件回归。

女声运行链路已补齐：语音点歌按 `rai_voice_priority` 的 QQ/酷我/女声三档顺序执行，女声仅在插件启用且触发词命中或默认女声开启时参与；语音全部失败后回退 QQ 卡片。女声接口支持重定向、200 纯文本及 JSON `url`，仅实际发送成功才结束尝试，取消后不再发送。

旧实现来源：用户提供的关键词自动回复 v1.2.30，作者：难得糊涂 คิดถึง。原 BeanShell 文件已移除，配置迁移保留旧数据读取。

首次 R8 云编译因 `MiuixSettingsPageKt` 超过 JVM 单类常量池限制失败；关键词回复入口页已拆到独立 `KeywordReplyMiuixPage.kt`，保持页面和运行端行为不变，随后重新构建验收。

## 1111 真机验收失败与修复（AI 档案未选中导致整机不响应）
user 999 实测「配置了 AI、关键词规则、群聊后，指定群聊测试 AI / 关键词 / 点歌全部无反应」。LSPosed 模块日志给出确定根因：

```
E/LSPosedFramework ... java.lang.RuntimeException: [AeonLab:KeywordReply] 原生运行端启动失败
Caused by: java.lang.IllegalStateException: 机器人已开启但缺少可用的 AI 接口配置
```

`config.json` 中 `aiProfiles` 已有「关键词 AI 1」（地址、模型、密钥齐全），但 `textAiProfile` 为 `null`。`KeywordReplyActivation.issues()` 因此判定机器人缺少可用接口，`KeywordReplyRuntime.reload()` 抛异常，**整个原生运行端（含纯关键词规则）都没有 install**，所以三类能力同时静默失效。手工把 `textAiProfile` 补成该档案并重启微信后，启动失败日志消失，证明根因判断正确。

修复内容：
- `KeywordReplyActivation.textProfileName(snapshot)` 统一解析文本档案：显式选择优先；`JSONObject.NULL` 或字符串 `"null"` 视为未选择；**仅当恰好只有一个 AI 档案时**自动补选，多档案仍要求用户明确选择，避免猜错接口。`issues()` 与 `KeywordReplyBotAi` 的请求/情绪分类都改用该函数，保证门禁与运行端判定同源。
- `KeywordReplySettingsModel` 构造时把单档案的补选结果写回快照，使设置页显示与运行端一致，并在用户保存时落盘为显式选择。
- `KeywordReplyNativeSettingsPage` 新增 `onSaved` 回调，`KeywordReplyMiuixPage` 在保存成功后立即 `reload()`，不再需要重启微信或手动点「重新加载引擎」才能让新 AI 档案与规则生效。
- `ActivationRegression` 增加「单档案未选择自动补选」「多档案未选择仍拒绝」两条断言；`run_keyword_reply_ai_tests.py` 编译源补入 `KeywordReplyActivation.kt`。

回归：native 379、ai 51、music 92、lifecycle 10 断言全部通过；`verify-native` 报告 `native boundary intact`。

另需注意的配置语义陷阱（非代码缺陷）：`kr_wl_mode=exclude` 表示「排除名单内」，此时把目标群填进「群聊名单」会把它排除掉。指定群聊生效应使用 `include`（仅名单内）。


### 1118 候选改动（尚待 user 999 验收）

- 机器人设置按点歌、语音与 TTS、识图、表情分组进入下一层，返回保留机器人页滚动位置。
- 悟声音色按官方 GET https://v1.wusound.cn/api/voice 获取，使用 idForGenerate 合成；接口依据为 https://dev.wusound.cn 的角色列表与同步生成文档。支持当前引擎凭据试听。尚未验证用户实际密钥、配额与服务端角色状态。
- 移除失效配音魔方调用和设置。旧 mofang 引擎值按未知引擎回落系统 TTS，不覆盖旧凭据。
- 近期图片按账号、会话、发图人隔离，后续两分钟内的问题关联图片；网络识别进入有界单线程队列。关闭运行端后拒绝交付晚到结果。图片路径复用公共重发解析器；未下载图片仍可能无可读路径。
- 词边界开关改名为全匹配，规则列表仍按 matchType 显示包含匹配，保持原匹配行为。
- 点歌重启尚未确认根因。现有 tombstone 涉及 libhwui 与 libart，不能据此认定主题或点歌发送是根因。保留既有主题稳定基线，增加不含聊天正文与账号标识的点歌阶段诊断以供复现对齐。
