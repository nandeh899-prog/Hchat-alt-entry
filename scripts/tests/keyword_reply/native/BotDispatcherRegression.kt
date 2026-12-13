package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

fun runBotDispatcherRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val config = Properties().apply {
        setProperty("kr_bot_enable", "true")
        setProperty("rai_enable_music_plugin", "true")
        setProperty("rai_context_length", "20")
    }
    fun input(text: String, talker: String = "room@chatroom", account: String = "a", sender: String = "member") =
        KeywordReplyPolicy.Input(account, talker, sender, text, true, false, false, false, true, "", 10, 0, "成员")
    var active = "a"
    val requests = Collections.synchronizedList(mutableListOf<KeywordReplyBotDispatcher.Request>())
    val sent = Collections.synchronizedList(mutableListOf<String>())
    val songs = Collections.synchronizedList(mutableListOf<String>())
    val errors = Collections.synchronizedList(mutableListOf<Throwable>())
    var sendOk = true
    fun dispatcher(request: (KeywordReplyBotDispatcher.Request, () -> Boolean) -> String = { r, _ -> requests.add(r); "thought</think>[AtWx=bad] 回答" }) =
        KeywordReplyBotDispatcher(config, {active}, request,
            { _, text, valid -> if (valid() && sendOk) { sent.add(text); true } else false },
            { _, command, valid -> if (valid()) { songs.add(command); true } else false }, {errors.add(it)}, musicMatches = { it.startsWith("点歌") })
    dispatcher().use { d ->
        verify(d.receive(input("ordinary")) {true} == KeywordReplyBotDispatcher.Result.REMEMBERED, "nontrigger only remembers")
        verify(d.receive(input("#first")) {true} == KeywordReplyBotDispatcher.Result.QUEUED, "hash queued")
        verify(!d.awaitIdle(5), "merge future counts as unfinished work")
        verify(d.receive(input("second")) {true} == KeywordReplyBotDispatcher.Result.QUEUED, "focus text merged")
        verify(d.awaitIdle(), "merged work completed")
        verify(requests.size == 1 && requests.last().question == "first | second", "one request for merged burst")
        verify(requests.last().context.contains("成员: ordinary"), "untriggered conversation context retained")
        verify(sent == listOf("回答"), "thinking and at directives removed")
        d.receive(input("&direct")) {true}
        verify(d.awaitIdle(), "direct finished")
        verify(requests.last().direct && requests.last().context.isEmpty(), "direct memory isolated")
        d.receive(input("&follow")) {true}; verify(d.awaitIdle(), "follow finished")
        verify(requests.last().context.contains("direct") && requests.last().context.contains("我: 回答"), "successful direct history retained")
        val before = requests.size
        d.receive(input("&cancel pending")) {true}
        verify(d.receive(input("&new")) {true} == KeywordReplyBotDispatcher.Result.RESET, "direct reset accepted")
        verify(d.awaitIdle() && requests.size == before, "reset cancels pending direct")
        d.receive(input("&fresh")) {true}; verify(d.awaitIdle(), "new direct finished")
        verify(requests.last().context.isEmpty(), "reset clears only direct history")
        d.receive(input("#点歌晴天")) {true}; verify(d.awaitIdle(), "music completed")
        verify(songs == listOf("点歌晴天") && requests.size == before + 1, "successful music skips AI")
        val valid = AtomicBoolean(true)
        d.receive(input("#cancel")) {valid.get()}; valid.set(false)
        verify(d.awaitIdle() && requests.size == before + 1, "canceled merge never requests")
        d.receive(input("#account change")) {true}
        active = "b"
        d.receive(input("#new account", account = "b")) {true}
        verify(d.awaitIdle(), "account change completed")
        verify(requests.last().input.account == "b" && !requests.last().context.contains("ordinary"), "account switch clears memory and old pending work")
        verify(requests.none { it.question == "account change" }, "old account never submitted")
        active = "a"
    }
    val reached = CountDownLatch(1); val release = CountDownLatch(1)
    dispatcher { r, _ -> requests.add(r); reached.countDown(); check(release.await(5, TimeUnit.SECONDS)); "late" }.use { d ->
        d.receive(input("&hold")) {true}
        verify(reached.await(5, TimeUnit.SECONDS), "AI request entered")
        val before = sent.size
        d.receive(input("&reset")) {true}; release.countDown()
        verify(d.awaitIdle(), "reset inflight completed")
        verify(sent.size == before, "reset discards inflight answer")
    }
    val closeEntered = CountDownLatch(1); val closeRelease = CountDownLatch(1)
    val d = dispatcher { _, _ ->
        closeEntered.countDown()
        // 模拟底层网络不响应中断，close 仍须使回调失效。
        var complete = false
        while (!complete) try { complete = closeRelease.await(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { }
        "late close"
    }
    try {
        d.receive(input("#hold close")) {true}
        verify(closeEntered.await(5, TimeUnit.SECONDS), "close request entered")
        val before = sent.size
        d.close()
        verify(!d.awaitIdle(5), "close does not claim blocking request finished")
        closeRelease.countDown()
        verify(d.awaitIdle() && sent.size == before, "close discards late result")
        verify(d.receive(input("#closed")) {true} == KeywordReplyBotDispatcher.Result.CLOSED, "closed rejects work")
    } finally {closeRelease.countDown(); d.close()}
    dispatcher().use { bounded ->
        repeat(32) { bounded.receive(input("&part$it")) {true} }
        verify(bounded.receive(input("&overflow")) {true} == KeywordReplyBotDispatcher.Result.SATURATED, "per merge item bound")
        verify(bounded.receive(input("&" + "x".repeat(16_385), "other")) {true} == KeywordReplyBotDispatcher.Result.SATURATED, "question size bound")
    }
    val failed = dispatcher { _, _ -> error("injected") }
    failed.use { it.receive(input("#failure")) {true}; verify(it.awaitIdle(), "failure releases work counter") }
    verify(errors.size == 1 && errors.single().message == "injected", "failure reaches error reporter")
    var naturalRequests = 0
    var naturalSongs = 0
    val naturalText = mutableListOf<String>()
    val naturalContext = mutableListOf<String>()
    config.setProperty("rai_enable_girlfc_plugin", "true")
    KeywordReplyBotDispatcher(config, {"a"}, {req,_->naturalRequests++; naturalContext += req.context; if(req.question.contains("聊天")) "text" else "[MUSIC_GIRL:晴天]"},
        {_, text, _ -> naturalText += text; true},
        {_, command, valid -> if(valid() && command == "语音点歌 女生翻唱 晴天"){naturalSongs++;true}else false},
        {throw it}, musicMatches={it.startsWith("语音点歌")}).use { bridge ->
        bridge.receive(input("#你随便给我推荐一首歌")){true}
        verify(bridge.awaitIdle() && naturalSongs == 1 && naturalRequests == 1, "normal AI action dispatched once")
        bridge.receive(input("#普通聊天")){true}
        verify(bridge.awaitIdle() && naturalRequests == 2 && naturalText == listOf("text"), "ordinary chat normal reply")
        verify(naturalContext.last().contains("[已发送歌曲]"), "song success included in context")
        val valid = AtomicBoolean(true)
        bridge.receive(input("#发一首歌")){valid.get()}; valid.set(false)
        verify(bridge.awaitIdle() && naturalRequests == 2 && naturalSongs == 1, "canceled natural music never requests or sends")
    }
    val failures = mutableListOf<String>()
    KeywordReplyBotDispatcher(config, {"a"}, {_,_->"[MUSIC:晴天]"}, {_,text,_->failures += text;true},
        {_,_,_->false}, {throw it}, musicMatches={it.startsWith("点歌")}).use { bridge ->
        bridge.receive(input("#推荐一首")){true}
        verify(bridge.awaitIdle() && failures.single().contains("未能发送成功"), "failed action has visible feedback")
    }
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":true,\"keyword\":\"晴天\",\"girl\":true}",true)=="语音点歌 女生翻唱 晴天", "music action preserves explicit girl voice")
    // 翻唱开关关闭时不再拒绝请求，而是降级为内置语音点歌（失败再回退卡片）。
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":true,\"keyword\":\"晴天\",\"girl\":true}",false)=="点歌 晴天", "disabled girl plugin falls back to builtin card")
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":false,\"keyword\":\"晴天\"}",true)==null, "negative music intent rejected")
    verify(KeywordReplyMusicPolicy.intentCommand("not json",true)==null, "invalid music action rejected")
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":true,\"keyword\":\"\"}",true)==null, "unspecified song does not fabricate a command")
    return checks
}
