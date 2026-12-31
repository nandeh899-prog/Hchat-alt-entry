/* Production positioning + spacing in a deterministic geometry model.
 * Not Android rendering or a claim of reproducing the device jitter. */
const fs = require('node:fs'), path = require('node:path'), os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const dependency = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const {compiler, stdlib} = new Function('fs','path','os', dependency.slice(dependency.indexOf('const cache ='), dependency.indexOf('const source =')) + ';return {compiler,stdlib};')(fs,path,os);
const source = fs.readFileSync(path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/AeonLabExtraFeature.kt'),'utf8');
function take(a,b) {
 const s=source.indexOf(a), e=source.indexOf(b,s);
 if(s<0 || e<0) throw Error('Missing production boundary '+a);
 return source.slice(s,e);
}
let position=take('    private fun positionAvatarDetailsLabel(', '    private fun configureAvatarDetailsLabel(');
if(process.argv.includes('--mutate')) {
 const old='avatarBounds.top - label.measuredHeight - gap';
 if(!position.includes(old)) throw Error('Mutation target missing');
 position=position.replace(old,'avatarBounds.bottom + gap');
}
const state=take('    private data class AvatarDetailsSpacing(', '    private data class MessageDetailsConfig(');
const apply=take('    private fun applyAvatarDetailsSpacing(', '    private fun disableAvatarDetailsClipping(');
let expand=take('    private fun expandAvatarAboveSpacing(', '    private fun restoreAvatarDetailsSpacingsAround(');
if(process.argv.includes('--mutate-reserve')) {
 const marker='spacing.originalTop + spacing.aboveBaseSpace.coerceAtLeast(0) + extra';
 if(!expand.includes(marker)) throw Error('Reserve mutation boundary missing');
 expand=expand.replace(marker,'spacing.appliedTop + extra');
}
const measure=take('    private fun measureAvatarDetailsLabel(', '    private fun addBottomDetailsView(');
const dir=fs.mkdtempSync(path.join(os.tmpdir(),'avatar-position-'));
const fixture=path.join(dir,'Position.kt');
fs.writeFileSync(fixture,`
import java.lang.ref.WeakReference
open class View {
 var parent: ViewGroup? = null
 var width=300; var height=100; var measuredWidth=300; var measuredHeight=100
 var left=0; var top=0
 var writes=0
 var layoutParams: Any? = null
  set(value) { field=value; writes++ }
 object MeasureSpec {
  const val UNSPECIFIED=0
  fun makeMeasureSpec(size:Int, mode:Int)=size
 }
}
open class ViewGroup: View() {
 var clipChildren=true
 fun offsetDescendantRectToMyCoords(v:View,r:Rect) {
  var c:View?=v
  while(c!==this) {
   val current=c ?: error("Not a descendant")
   r.offset(current.left,current.top); c=current.parent
  }
 }
 fun offsetRectIntoDescendantCoords(v:View,r:Rect) {
  val offset=Rect(0,0,0,0); offsetDescendantRectToMyCoords(v,offset)
  r.offset(-offset.left,-offset.top)
 }
}
class RelativeLayout: ViewGroup() {
 var paddingTop=5; var paddingBottom=9; var paddingLeft=0; var paddingRight=0
 var clipToPadding=true; var paddingWrites=0
 fun setPadding(l:Int,t:Int,r:Int,b:Int) {
  paddingLeft=l; paddingTop=t; paddingRight=r; paddingBottom=b; paddingWrites++
 }
 class LayoutParams {
  var width=-2; var leftMargin=0; var marginStart=0; var topMargin=0
 }
}
class TextView: View() {
 fun measure(w:Int,h:Int) { measuredWidth=60; measuredHeight=16 }
}
class Rect(var left:Int,var top:Int,var right:Int,var bottom:Int) {
 fun width()=right-left
 fun offset(x:Int,y:Int) { left+=x;right+=x;top+=y;bottom+=y }
}
object AeonLabExtraSettings {
 const val POSITION_AVATAR_ABOVE="above"
 const val POSITION_AVATAR_BELOW="below"
}
class Harness {
 ${state}
 private val avatarDetailsSpacings=mutableMapOf<RelativeLayout,AvatarDetailsSpacing>()
 private data class AvatarDetailsAnchor(val parent:RelativeLayout,val positionView:View,val hidden:Boolean)
 private enum class AvatarPositionResult { STABLE, ABOVE_PLACED, NEEDS_LAYOUT, UNAVAILABLE }
 private fun restoreAvatarDetailsSpacingsAround(root:View,keep:RelativeLayout) {}
 private fun disableAvatarDetailsClipping(root:View,parent:RelativeLayout)=emptyList<AvatarDetailsClipState>()
 private fun isViewWithinRoot(v:View,r:View):Boolean {
  var c:View?=v
  while(true) {
    val current = c ?: return false
    if(current === r) return true
    c = current.parent
   }
  return false
 }
 ${apply}
 ${expand}
 ${position}
 ${measure}
 fun repeatedDelayedHostLayout() {
  val p=RelativeLayout()
  val avatar=View().apply { parent=p; top=0; left=20; width=40; height=40 }
  val label=TextView().apply { parent=p; layoutParams=RelativeLayout.LayoutParams() }
  val anchor=AvatarDetailsAnchor(p,avatar,false)
  applyAvatarDetailsSpacing(p,p,"above",20)
  val initial=p.paddingTop
  repeat(2) {
   check(positionAvatarDetailsLabel(label,p,anchor,null,"above",4,false,false)==AvatarPositionResult.NEEDS_LAYOUT)
  }
  check(p.paddingTop==initial+20) { "REPEATED_ABOVE_RESERVE: "+p.paddingTop }
  val writes=p.paddingWrites
  repeat(10) {
   check(positionAvatarDetailsLabel(label,p,anchor,null,"above",4,false,false)==AvatarPositionResult.NEEDS_LAYOUT)
  }
  check(p.paddingTop==initial+20 && p.paddingWrites==writes) { "REPEATED_ABOVE_RESERVE_WRITES" }
  println("PASS MODEL: fixed avatar geometry waits without repeated reserve growth")
 }
 fun delayedHostLayout() {
  val p=RelativeLayout()
  val avatar=View().apply { parent=p; top=0; left=20; width=40; height=40 }
  val label=TextView().apply { parent=p; layoutParams=RelativeLayout.LayoutParams() }
  val anchor=AvatarDetailsAnchor(p,avatar,false)
  applyAvatarDetailsSpacing(p,p,"above",20)
  fun place(fallback:Boolean)=positionAvatarDetailsLabel(label,p,anchor,null,"above",4,false,fallback)
  check(place(false)==AvatarPositionResult.NEEDS_LAYOUT)
  check(place(false)==AvatarPositionResult.NEEDS_LAYOUT)
  check(place(true)==AvatarPositionResult.NEEDS_LAYOUT)
  val lp=label.layoutParams as RelativeLayout.LayoutParams
  val fallbackTop=p.paddingTop+lp.topMargin
  check(fallbackTop==avatar.top+avatar.height+4) { "Delayed-host fallback path changed" }
  avatar.top=p.paddingTop
  check(place(true)==AvatarPositionResult.NEEDS_LAYOUT)
  val recoveredTop=p.paddingTop+lp.topMargin
  check(recoveredTop==avatar.top-20 && recoveredTop!=fallbackTop) { "Expected delayed-host coordinate transition missing" }
  check(place(true)==AvatarPositionResult.STABLE)
  println("OBSERVED MODEL ONLY: delayed host layout permits below-to-above transition: "+fallbackTop+" -> "+recoveredTop)
 }
 fun scenario(above:Boolean,nested:Boolean,hidden:Boolean,self:Boolean,reserve:Int=20) {
  val p=RelativeLayout()
  val holder=ViewGroup().apply { parent=p }
  val avatar=View().apply {
   width=40; height=40; left=if(self) 240 else 20
   parent=if(nested) holder else p
  }
  val label=TextView().apply { parent=p;layoutParams=RelativeLayout.LayoutParams() }
  val content=View().apply { parent=p;left=80;top=30;width=120;height=32 }
  val mode=if(above) "above" else "below"
  applyAvatarDetailsSpacing(p,p,mode,if(above) reserve else 0)
  fun nativeLayout() {
   holder.top=p.paddingTop
   avatar.top=if(nested) 0 else p.paddingTop
   p.height=if(above) 100+p.paddingTop else 100
  }
  fun place()=positionAvatarDetailsLabel(label,p,AvatarDetailsAnchor(p,avatar,hidden),content,mode,4,self,false)
  nativeLayout()
  var result=place()
  repeat(8) { if(result!=AvatarPositionResult.STABLE) { nativeLayout();result=place() } }
  check(result==AvatarPositionResult.STABLE) { "Position did not converge" }
  val lp=label.layoutParams as RelativeLayout.LayoutParams
  val avatarTop=if(nested) holder.top+avatar.top else avatar.top
  val expected=if(above) avatarTop-16-4 else avatarTop+40+4
  check(p.paddingTop+lp.topMargin==expected) { "Wrong side or padding counted twice" }
  if(hidden) check(lp.leftMargin==if(self) 140 else 80) { "Hidden-avatar content alignment lost" }
  val writes=label.writes;val paddingWrites=p.paddingWrites
  repeat(20) {
   applyAvatarDetailsSpacing(p,p,mode,if(above) reserve else 0)
   nativeLayout()
   check(place()==AvatarPositionResult.STABLE)
  }
  check(label.writes==writes && p.paddingWrites==paddingWrites) { "Settled layout keeps requesting geometry writes" }
 }
}
fun main() {
 Harness().repeatedDelayedHostLayout()
 Harness().delayedHostLayout()
 for(above in listOf(true,false))
 for(nested in listOf(true,false))
 for(hidden in listOf(true,false))
 for(self in listOf(true,false)) {
  Harness().scenario(above,nested,hidden,self)
  if(above) Harness().scenario(above,nested,hidden,self,reserve=0)
 }
 println("PASS: 24 production positioning/spacing scenarios; repeated settled placement has no geometry writes")
}
`);
function run(args) {
 const r=spawnSync('java',args,{cwd:root,encoding:'utf8',timeout:60000});
 process.stdout.write(r.stdout||'');process.stderr.write(r.stderr||'');
 if(r.error||r.status!==0) throw r.error||Error('Position model failed: '+r.status);
}
const jar=path.join(dir,'position.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',jar,fixture]);
run(['-cp',[jar,stdlib].join(path.delimiter),'PositionKt']);
