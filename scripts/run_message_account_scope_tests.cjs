const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const base=path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra');
const policy=path.join(base,'MessageDetailsVisibility.kt');
const source=fs.readFileSync(path.join(base,'AeonLabExtraFeature.kt'),'utf8');
if(!source.includes('MessageDetailsVisibility.excludedAccount(details.talker, officialIds)') ||
   !source.includes('val talker = readMessageString(message, "getTalker"')) throw Error('account policy not wired');
const bind=source.slice(source.indexOf('private fun bindBottomMessageDetails('),source.indexOf('private fun resolveMessageFromBindArgs('));
const guard=bind.indexOf('MessageDetailsVisibility.excludedAccount(details.talker, officialIds)');
const native=bind.indexOf('val label = findHolderTextView');
if(guard<0 || native<=guard || !bind.slice(guard,native).includes('return true')) throw Error('native label touched before account exclusion');
const dir=fs.mkdtempSync(path.join(os.tmpdir(),'account-scope-'));
const fixture=path.join(dir,'Accounts.kt');
fs.writeFileSync(fixture,`
package com.aeonlab.toolkit.hooks.items.aeonlabextra
fun main() {
 val policy=MessageDetailsVisibility
 val ids=setOf("verified","gh_group@chatroom","room@im.chatroom","")
 for (id in listOf("gh_example"," verified ","newsapp","officialaccounts","service_officialaccounts","example@app"))
  check(policy.excludedAccount(id,ids))
 for (id in listOf("friend","gh_group@chatroom","room@im.chatroom","","wxid_friend","room@chatroom"))
  check(!policy.excludedAccount(id,ids))
 check(!policy.excludedAccount("verified",emptySet()))
 check(policy.shouldShow(1) && !policy.shouldShow(10000))
 println("PASS message account scope: private, group, verified, aliases, reset")
}
`);
const artifact=path.join(dir,'group.jar');
for(const args of [['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,policy,fixture],['-cp',[artifact,stdlib].join(path.delimiter),'com.aeonlab.toolkit.hooks.items.aeonlabextra.AccountsKt']]){
 const res=spawnSync('java',args,{cwd:root,stdio:'inherit',timeout:60000});
 if(res.error || res.status!==0) throw res.error || Error('account check failed: '+res.status);
}
