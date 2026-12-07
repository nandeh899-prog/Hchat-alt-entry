package com.aeonlab.toolkit.hooks.items.keywordreply
import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
fun runRuleEngineRegression(): Int {
 var checks = 0
 fun verify(value: Boolean, label: String) { check(value) { label }; checks++ }
 val p = Properties().apply { setProperty("kr_master", "true"); setProperty("kr_max_enable", "true"); setProperty("kr_max_daily", "2") }
 val input = KeywordReplyPolicy.Input("self", "friend", "friend", "hello", false, false, false, false, true, "", 720, 0)
 fun rules(cool: Long = 0) = JSONArray().put(JSONObject().put("id", "one").put("keyword", "hello").put("cooldownSeconds", cool))
 val counts = ConcurrentHashMap<String, Int>()
 val sent = AtomicInteger()
 val errors = AtomicInteger()
 var now = 1000L
 var today = "day1"
 val e = KeywordReplyRuleEngine({now}, {counts[it] ?: 0}, {counts.merge(it, 1, Int::plus)}, {errors.incrementAndGet()}, {it - 1})
 fun submit(rs: JSONArray = rules(), msg: KeywordReplyPolicy.Input = input, valid: () -> Boolean = {true},
  send: (JSONObject, () -> Boolean) -> Boolean = { _, v -> if(v()) {sent.incrementAndGet(); true} else false }) =
   e.submit(p, rs, msg, {today}, valid=valid, send=send)
 try {
  p.setProperty("kr_rules_master", "false")
  verify(submit() == KeywordReplyRuleEngine.Decision.NO_MATCH, "rule sub-master closed")
  p.remove("kr_rules_master")
  verify(submit(msg=input.copy(account="")) == KeywordReplyRuleEngine.Decision.DENIED, "unknown account")
  verify(submit(msg=input.copy(content="unmatched")) == KeywordReplyRuleEngine.Decision.NO_MATCH, "no match")
  verify(submit(valid={false}) == KeywordReplyRuleEngine.Decision.DENIED, "cancelled before queue")
  verify(submit(rules(10)) == KeywordReplyRuleEngine.Decision.QUEUED && e.barrier(), "complete first reply")
  verify(sent.get() == 1 && counts["self|day1"] == 1, "one actual reply accounted")
  verify(submit(rules(10), input.copy(talker="other", sender="other")) == KeywordReplyRuleEngine.Decision.COOLING, "rule cooldown global across talkers")
  now += 10001
  val two = rules().put(JSONObject().put("id", "two").put("keyword", "hello"))
  var chosen = ""
  verify(submit(two, send={rule, _ -> chosen=rule.getString("id"); sent.incrementAndGet(); true}) == KeywordReplyRuleEngine.Decision.QUEUED && e.barrier(), "random selector dispatch")
  verify(chosen == "two" && sent.get() == 2, "only chosen rule sent")
  verify(submit() == KeywordReplyRuleEngine.Decision.DENIED, "daily limit")
  today = "day2"
  verify(submit(send={_, _ -> false}) == KeywordReplyRuleEngine.Decision.QUEUED && e.barrier(), "failed send completed")
  verify(counts["self|day2"] == null, "failed send not charged")
  verify(submit(send={_, _ -> error("injected")}) == KeywordReplyRuleEngine.Decision.QUEUED && e.barrier(), "exception completed")
  verify(errors.get() == 1 && counts["self|day2"] == null, "exception reported without count")
  verify(submit() == KeywordReplyRuleEngine.Decision.QUEUED && e.barrier(), "new day allowed")
  verify(counts["self|day2"] == 1, "date reset")
  val other = input.copy(account="another")
  verify(submit(rules(10), other) == KeywordReplyRuleEngine.Decision.QUEUED && e.barrier(), "account cooldown isolated")
  verify(counts["another|day2"] == 1, "account count isolated")
  val entered = CountDownLatch(1); val release = CountDownLatch(1)
  val before = sent.get()
  verify(submit(send={_, valid -> entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); if(valid()) sent.incrementAndGet(); false}) == KeywordReplyRuleEngine.Decision.QUEUED, "start slow work")
  verify(entered.await(10, TimeUnit.SECONDS), "worker really entered")
  repeat(19) { verify(submit() == KeywordReplyRuleEngine.Decision.QUEUED, "bounded admission $it") }
  verify(submit() == KeywordReplyRuleEngine.Decision.SATURATED, "twenty total tasks maximum")
  e.invalidate(); release.countDown()
  verify(e.barrier(), "cancel barrier")
  verify(sent.get() == before, "cancel drops queue and late result")
  // 入队后账号变化：valid 回调必须在执行前再次检查。
  val busy = CountDownLatch(1); val go = CountDownLatch(1)
  var validAccount = true
  submit(send={_, _ -> busy.countDown(); check(go.await(10, TimeUnit.SECONDS)); false})
  verify(busy.await(10, TimeUnit.SECONDS), "account blocker entered")
  submit(valid={validAccount})
  validAccount=false; go.countDown()
  verify(e.barrier() && sent.get() == before, "account switch drops queued result")
 } finally { e.close() }
 verify(submit() == KeywordReplyRuleEngine.Decision.CLOSED, "closed engine rejects work")
 return checks
}
