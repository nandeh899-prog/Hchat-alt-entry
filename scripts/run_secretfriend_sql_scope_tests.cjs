const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = process.cwd();
const harness = fs.readFileSync('scripts/run_global_menu_sidebar_tests.cjs', 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sf-sql-scope-'));
const fixture = path.join(dir, 'Scope.kt');
fs.writeFileSync(fixture, `
package com.aeonlab.toolkit.hooks.items.secretfriend
fun main() {
 val cases = listOf(
  "SELECT username FROM rcontact ORDER BY showHead" to "rcontact",
  "SELECT username FROM rconversation WHERE EXISTS (SELECT 1 FROM rcontact) ORDER BY flag" to "rconversation",
  "SELECT 'FROM rcontact' FROM rconversation" to "rconversation",
  "SELECT 'it''s FROM rcontact' FROM rconversation" to "rconversation",
  "/* FROM rcontact */ SELECT username FROM rconversation" to "rconversation",
  "SELECT username -- FROM rcontact\\n FROM rconversation" to "rconversation",
  "WITH c AS (SELECT * FROM rcontact) SELECT * FROM rconversation" to "rconversation",
  "SELECT * FROM (SELECT * FROM rcontact)" to null,
  "SELECT * FROM main.rcontact" to null,
  "SELECT * FROM \\"rcontact\\"" to "rcontact",
  "SELECT * FROM [rcontact]" to "rcontact",
  "SELECT * FROM \`rcontact\`" to "rcontact",
  "SELECT (SELECT username FROM rcontact) FROM rconversation" to "rconversation"
 )
 cases.forEachIndexed { i, (sql, expected) ->
  val actual = SecretFriendSqlPolicy.outerFromTable(sql)
  check(actual == expected) { "case $i: expected $expected, got $actual" }
 }
 println("SecretFriend SQL scope: \${cases.size} production checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {encoding:'utf8', timeout:60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('JVM check failed: '+r.status);
}
const artifact = path.join(dir, 'scope.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,'app/src/main/java/com/aeonlab/toolkit/hooks/items/secretfriend/SecretFriendSqlPolicy.kt',fixture]);
run(['-cp',[artifact,stdlib].join(path.delimiter),'com.aeonlab.toolkit.hooks.items.secretfriend.ScopeKt']);
