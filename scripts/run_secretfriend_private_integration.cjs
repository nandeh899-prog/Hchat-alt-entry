const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const {spawnSync}=require('node:child_process');
const root=process.cwd();
const harness=fs.readFileSync('scripts/run_global_menu_sidebar_tests.cjs','utf8');
eval(harness.slice(harness.indexOf('const cache ='),harness.indexOf('const source =')).replaceAll('const ','var '));
const dir=fs.mkdtempSync(path.join(os.tmpdir(),'sf-private-'));
const source=fs.readFileSync('app/src/main/java/com/aeonlab/toolkit/hooks/items/secretfriend/SecretFriendSql.kt','utf8');
const rules=source.slice(source.indexOf('    private class Rule('),source.indexOf('    // ───────────────────── 安装'));
const rewrite=source.slice(source.indexOf('    fun rewriteWrapper('),source.indexOf('    /** FTS 通道'));
if(!rules.includes('private val rules:') || !rewrite.includes('return out')) throw Error('Production boundary missing');
const icons=fs.readFileSync('app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationtabs/ConversationTabIcons.kt','utf8').match(/    const val KEY_[A-Z_]+ = "[^"]*"/g);
fs.writeFileSync(path.join(dir,'Icons.kt'),'package com.aeonlab.toolkit.hooks.items.conversationtabs\ninternal object ConversationTabIcons {\n'+icons.join('\n')+'\n}');
fs.writeFileSync(path.join(dir,'Integration.kt'),`
package com.aeonlab.toolkit.hooks.items.secretfriend
import java.util.concurrent.atomic.AtomicInteger
import com.aeonlab.toolkit.hooks.items.conversationtabs.*
object SecretFriendState {
 var enabled=true
 fun active()=enabled
 fun hidden()=setOf("hidden_friend")
 fun surfaceOn(surface:String)=true
 object Surface {
 const val CONVERSATIONS="conversations"; const val CONTACTS="contacts"
 const val SEARCH="search"; const val NEW_FRIENDS="new"; const val UNREAD="unread"
 const val MOMENTS_INLINE="inline"
 }
}
object SecretFriendPrefs { fun getBool(key:String, default:Boolean)=default }
object SecretFriendKeys { const val SF_DEBUG_SQL="debug" }
object SecretFriendLog { fun w(message:String) {}; fun i(message:String) {} }
object ProductionRules {
 const val TAG="test"
 val rewritten=AtomicInteger()
${rules}
${rewrite}
 fun injectCondition(sql:String, condition:String)=SecretFriendSqlPolicy.injectCondition(sql,condition)
 private fun Set<String>.toSqlList():String=joinToString(",") { "'" + it.replace("'", "''") + "'" }
}
fun main() {
 val filter=ConversationTabFilter(ConversationTab("p","private",ConversationTabKind.PRIVATE))
 val base="SELECT rconversation.username, conversationTime, unReadCount, digestUser FROM rconversation WHERE parentRef IS NULL ORDER BY conversationTime DESC"
 val privateSql=filter.query(base)
 val rewritten=ProductionRules.rewriteWrapper(privateSql) ?: error("Private query not filtered")
 check("/* aeonlab:sf-conversation */" in rewritten)
 check("AND rcontact.username NOT IN" !in rewritten)
 check(ProductionRules.rewriteWrapper(rewritten).isNullOrEmpty()) { "Duplicate rewrite" }
 val minimal=filter.query("SELECT username FROM rconversation WHERE parentRef IS NULL ORDER BY conversationTime DESC")
 check(ProductionRules.rewriteWrapper(minimal).isNullOrEmpty()) { "Nested contact query selected contact surface" }
 val contacts="SELECT rcontact.username FROM rcontact WHERE verifyFlag=0 ORDER BY username"
 check(ProductionRules.rewriteWrapper(contacts)?.contains("rcontact.username NOT IN")==true)
 SecretFriendState.enabled=false
 check(ProductionRules.rewriteWrapper(privateSql).isNullOrEmpty())
 fun emit(name:String,sql:String)=println(name+"\\t"+java.util.Base64.getEncoder().encodeToString(sql.toByteArray()))
 emit("HIDDEN",rewritten); emit("SHOWN",privateSql); emit("MINIMAL",minimal)
 println("SecretFriend PRIVATE: 6 production-rule checks passed")
}
`);
function run(args) { const r=spawnSync('java',args,{encoding:'utf8',timeout:60000}); process.stdout.write(r.stdout||'');process.stderr.write(r.stderr||'');if(r.error||r.status!==0)throw r.error||Error('JVM failed '+r.status); }
const base='app/src/main/java/com/aeonlab/toolkit/hooks/items/';
const artifact=path.join(dir,'integration.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,path.join(dir,'Icons.kt'),path.join(dir,'Integration.kt'),base+'secretfriend/SecretFriendSqlPolicy.kt',base+'conversationtabs/ConversationTab.kt',base+'conversationtabs/ConversationTabFilter.kt']);
run(['-cp',[artifact,stdlib].join(path.delimiter),'com.aeonlab.toolkit.hooks.items.secretfriend.IntegrationKt']);
