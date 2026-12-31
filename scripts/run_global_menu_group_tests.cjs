const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const base = path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup');
const source = fs.readFileSync(path.join(base,'ConversationGlobalMenu.kt'),'utf8');
const runtime = fs.readFileSync(path.join(base,'ConversationGroupRuntime.kt'),'utf8');
const start = source.indexOf('    private class GroupChatEntry');
const end = source.indexOf('    private fun isLauncherActivity',start);
const routing = source.match(/        val group = entry.tag as\? GroupChatEntry\n        val anchor = .*/);
if(start < 0 || end < 0 || !routing || !runtime.includes('ConversationGlobalMenu.ensureGroupChatEntry(activity, talker, adapter)')) throw Error('missing group entry path');
const dir = fs.mkdtempSync(path.join(os.tmpdir(),'group-menu-'));
const fixture = path.join(dir,'Group.kt');
fs.writeFileSync(fixture,`
class Activity { var isFinishing=false; var isDestroyed=false; val window=Window() }
class Window { var decorView:View?=ViewGroup() }
open class View(val context:Activity? = null) {
 companion object { const val INVISIBLE=4 }
 var isAttachedToWindow=true; var isShown=false; var visibility=0; var tag:Any? = null; var parent:ViewGroup? = null
}
class ViewTreeObserver {
 interface OnPreDrawListener { fun onPreDraw():Boolean }
 val guards=mutableListOf<OnPreDrawListener>()
 fun addOnGlobalLayoutListener(f:()->Unit) { f() }
 fun addOnPreDrawListener(g:OnPreDrawListener){guards.add(g)}
 fun draw(){guards.forEach{check(it.onPreDraw())}}
}
class ViewGroup:View() {
 class LayoutParams(val w:Int,val h:Int)
 var focus=true
 val viewTreeObserver=ViewTreeObserver()
 val children=mutableListOf<View>()
 val childCount get()=children.size
 fun getChildAt(i:Int)=children[i]
 fun hasWindowFocus()=focus
 fun invalidate(){}
 fun addView(v:View,p:LayoutParams){children.add(v);v.parent=this}
}
object SystemClock {fun elapsedRealtime()=100L}
object ConversationGroupRuntime {fun isVirtualTalker(s:String)=s.startsWith("virtual")}
class Page { var active=false; var id:String? = null; fun isInChatPage()=active; fun currentTalker()=id }
object WeChatApis { var page:Page? = null; fun chatPage()=page }
object GlobalMenuChatTitleAnchor {
 class Scene(val anchor:View?)
 var host:ViewGroup? = null
 var ready=false
 fun scene(h:ViewGroup,t:Long,groupWindow:Boolean)=if(groupWindow && h===host) Scene(if(ready) View() else null) else null
 fun invalidate(){}
}
object HLog { fun i(msg:String) {} }
object Menu {
 const val TAG="menu"
 fun buildEntryView(a:Activity)=View(a)
 fun resolveOverlayAnchor(h:ViewGroup):View?=error("group borrowed home anchor")
 fun positionOverlayEntry(a:Activity,host:ViewGroup,entry:View){
  check(entry.context===a)
${routing[0]}
  entry.visibility=if(anchor == null) 4 else 0
 }
${source.slice(start,end)}
}
fun main(){
 val a=Activity();val h=a.window.decorView as ViewGroup
 Menu.ensureGroupChatEntry(a,"virtual1");check(h.childCount==0)
 val list=View(a)\n Menu.ensureGroupChatEntry(a,"friend",list)
 val v=h.children.single()
 fun expect(show:Boolean){h.viewTreeObserver.draw();check((v.visibility==0)==show)}
 expect(false)
 val p=Page();WeChatApis.page=p;p.id="friend"
 GlobalMenuChatTitleAnchor.host=h;expect(false)
 p.active=true;expect(false)
 GlobalMenuChatTitleAnchor.ready=true;expect(true)
 p.active=false;p.id=null;repeat(120){expect(true)}
 p.id="virtual1";expect(true)
 list.isShown=true;expect(false);list.isShown=false;expect(false)
 p.active=true;p.id="friend";expect(true)
 p.id="unrelated";expect(false)
 p.id="friend";expect(true)
 Menu.ensureGroupChatEntry(a,"other");expect(false)
 check(h.childCount==1 && h.viewTreeObserver.guards.size==1)
 p.id="other";expect(true)
 p.active=false;expect(false)
 p.active=true;h.focus=false;expect(false);h.focus=true;expect(true)
 val b=Activity();Menu.ensureGroupChatEntry(b,"other")
 val second=b.window.decorView as ViewGroup
 GlobalMenuChatTitleAnchor.host=second;expect(false)
 second.viewTreeObserver.draw();check(second.children.single().visibility==0)
 GlobalMenuChatTitleAnchor.host=h;a.window.decorView=ViewGroup();expect(false)
 a.window.decorView=h;a.isFinishing=true;expect(false)
 println("Group entry: target, list, title, reuse, focus, owner, replacement and finish checks passed")
}
`);
const artifact=path.join(dir,'group.jar');
for(const args of [['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,fixture],['-cp',[artifact,stdlib].join(path.delimiter),'GroupKt']]){
 const res=spawnSync('java',args,{cwd:root,stdio:'inherit',timeout:60000});
 if(res.error || res.status!==0) throw res.error || Error('group check failed: '+res.status);
}
