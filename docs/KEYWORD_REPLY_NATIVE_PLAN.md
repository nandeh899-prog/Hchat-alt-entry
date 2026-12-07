# 关键词回复全原生化：AI 与点歌复用核对

状态：用户已选择 A 全原生方案。本文件是源码评估与实现约束，尚未完成运行时代码改造或真机验证。以 1109 已验收的设置与资源加载为回退基线。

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
| TTS | 小智语音、Android TTS 相关链路 | system、无声、魔方、Fa、微软等语音服务 | 不等价；独有服务若保留须增加原生适配器 |

智聊历史当前按 talker 组织，抽公共服务时需决定配置/账号/用途隔离，避免不同模型、人设或机器人混用上下文；按会话有序执行，不能让一个慢 AI 请求阻塞所有本地规则发送。关闭功能或账号切换须取消待执行发送并清理相应资源。

## 点歌能力对比

原生 QQMusicClient：Desktop 搜索，失败用 smartbox+详情；歌词请求；Obtain/CgiGetTempVkey/UrlGetVkey 获取播放地址。原生 QQMusicOrderRuntime：卡片、歌曲转语音、封面/歌手替换、自定义歌手、会话名单、自己指令拦截、临时音频清理。语音发送仍依赖宿主现有语音 API 能力和有效播放地址，源码具备不等于本轮已验证接口可用。

插件 diange_engine：网易云、QQ、酷狗、酷我、汽水、咪咕六平台；指定平台指令、通用点歌、平台失败切换、单独语音指令；按平台自定义 API URL 与 JSON 字段映射、解析源及语音可用状态、QQ UIN 等。

因此 QQ 卡片/语音可以复用原生，另外五个平台与自定义 API/跨平台回退不能直接由原生 QQ 替代。统一 MusicService，QQMusicProvider 复用现成 QQMusicClient；其余能力逐个成为原生 Provider，不再放回脚本。

插件 AI 内的 `runMusicPlugin` 名字有误导：卡片分支直接调用自身 `getQQMusic`；语音分支走 QQ/酷我等优先级处理，未统一调用 diange_engine 六平台分发。原生化应合并这两份重复音乐实现。

## 小智 MCP 的三个路径

1. 官方 Music MCP：上游服务能力，不等于本地六平台搜索实现。
2. `aeonlab_share_music`：原生分享已有播放直链，只负责发卡片，不负责根据歌名搜索。
3. `aeonlab_kugou_order_music` 和 `maybeFallbackKugouTool`：现存两处 ScriptPluginRuntime.callPluginFunction，仍依赖指定插件。

全原生后，本地点歌工具与兜底统一调用 MusicService；显式酷狗请求须调用酷狗 Provider，不能静默用 QQ 冒充。通用点歌可按配置选择平台/回退顺序。工具返回应报告搜索/发送的真实结果，不把任务入队当作发送成功。

## 计划中的调用边界（尚未实现）

- 原生规则处理器负责权限、@、白黑名单、后台/电脑端过滤、每日限额、冷却、AI 兜底与快捷指令。
- AiReplyService 复用智聊/小智实现，输入账号/会话/发送者/请求内容/配置引用，返回文本或有明确所有权的音频结果。
- MusicService 输入真实目标、发送者、歌名、平台、卡片/语音模式，返回搜索/发送结果；独立 QQ 点歌和小智 MCP 均接此服务。
- 公共发送层复用 WeChatApis 与定时任务网络内容处理；收到同一消息只能由一个权威入口进行关键词处理，禁止以合成消息重新投递到所有监听器。
- 服务是否可调用与各自动触发入口的开关分开；关键词功能获准调用服务不应顺带开启独立 QQ 指令监听或普通自动回复，避免重复发送。
- 界面复用 Miuix 组件与现有配置管理入口；补充插件独有策略，不重造另一套 AI/点歌设置。

## 配置与验收

旧 config.prop 和数据目录保留只读备份；API URL 拆分时保留自定义完整路径，不靠固定 /v1 猜测；旧 AI 配置作为新命名智聊配置导入，不覆盖用户已有配置或激活项。图片模型、多 TTS、多平台字段需完整迁移或给出明确未完成状态，不静默丢弃。

分阶段实现但以全原生为最终验收：规则/UI/配置迁移与共用服务接线；AI 独有机器人/识图/TTS 策略；六平台与自定义接口；全部覆盖后删除关键词专用 BeanShell 路径。过渡期间保持单一运行通路，1109 回退版本可用。

验收覆盖：智聊多轮与跨会话隔离、小智文字/语音/MCP、QQ卡片/语音、六平台选择与失败切换、自定义 API、AI 自然语言点歌、图片等待/识别、旧配置迁移重试、关闭后在途结果、账号切换、同消息一次响应。运行端网络接口和微信发送仅 user 999 验证，不触碰 user 0/10；云端 R8 构建，不本地 Gradle。
