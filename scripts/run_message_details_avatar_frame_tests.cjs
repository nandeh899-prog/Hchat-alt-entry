/* Combined production scheduler + positioning; synthetic frame/layout model, not Android rendering. */
const fs = require('node:fs'), path = require('node:path'), Module = require('node:module');
const base = path.join(__dirname, 'run_message_details_avatar_position_tests.cjs');
let code = fs.readFileSync(base, 'utf8');
function replaceOnce(old, value) {
 if (code.split(old).length !== 2) throw Error('Unexpected fixture boundary: ' + old);
 code = code.replace(old, value);
}
replaceOnce("const state=take(", `let schedule=take('    private fun scheduleAvatarDetailsPosition(', '    private fun layoutAvatarDetailsLabelNow(');
if(process.argv.includes('--mutate-gate')) {
 const old='val waitForAbove = position == AeonLabExtraSettings.POSITION_AVATAR_ABOVE && !target.hidden';
 if(!schedule.includes(old)) throw Error('Gate mutation boundary missing');
 schedule=schedule.replace(old,'val waitForAbove = false');
}
if(process.argv.includes('--mutate-fallback')) {
 const old='!waitForAbove && attempt >= 2';
 if(!schedule.includes(old)) throw Error('Fallback mutation boundary missing');
 schedule=schedule.replace(old,'attempt >= 2');
}
if(process.argv.includes('--mutate-blink')) {
 const marker='AvatarPositionResult.ABOVE_PLACED -> {';
 if(!schedule.includes(marker)) throw Error('Missing blink mutation boundary');
 const next=schedule.indexOf("AvatarPositionResult.NEEDS_LAYOUT -> {",schedule.indexOf(marker));
 if(next<0) throw Error("Missing waiting branch");
 schedule=schedule.slice(0,schedule.indexOf(marker))+"AvatarPositionResult.ABOVE_PLACED, "+schedule.slice(next);
}
const state=take(`);
replaceOnce(' var parent: ViewGroup? = null', ` companion object { const val VISIBLE=0; const val INVISIBLE=4 }
 var visibility=INVISIBLE
 var parent: ViewGroup? = null`);
replaceOnce('private fun restoreAvatarDetailsSpacingsAround(root:View,keep:RelativeLayout) {}',
 'private fun restoreAvatarDetailsSpacingsAround(root:View,keep:RelativeLayout) {} private fun restoreAvatarDetailsSpacingsAround(root:View) {}');
replaceOnce('class Harness {', `class FrameQueue {
 val actions=java.util.ArrayDeque<() -> Unit>()
 fun schedule(key:View, parent:View, action:() -> Unit):Boolean { actions.add(action); return true }
 fun frame() { val snapshot=actions.toList(); actions.clear(); snapshot.forEach { it() } }
}
class Harness {
 fun removeMessageDetailsLabel(label:TextView) { label.visibility=View.INVISIBLE }
 val messageDetailsPositionListeners=FrameQueue()
 val MESSAGE_DETAILS_POSITION_MAX_RETRY=4
 fun messageDetailsBindToken(root:View)=root
 fun isCurrentMessageDetailsLabel(label:View,root:View,parent:View,token:View)=true
 fun layoutAvatarDetailsLabelNow(label:TextView,parent:RelativeLayout) {
  val lp=label.layoutParams as RelativeLayout.LayoutParams
  label.top=parent.paddingTop+lp.topMargin${process.argv.includes('--mutate-frame') ? ' + 1' : ''}
 }
 \${schedule}
 fun frames(delay:Int) {
  val p=RelativeLayout()
  val avatar=View().apply { parent=p; top=0; left=20; width=40; height=40 }
  val label=TextView().apply { parent=p; layoutParams=RelativeLayout.LayoutParams() }
  val anchor=AvatarDetailsAnchor(p,avatar,false)
  applyAvatarDetailsSpacing(p,p,"above",20)
  check(scheduleAvatarDetailsPosition(label,p,anchor,null,"above",4,false,0))
  val trace=mutableListOf<String>()
  val visibleTops=mutableSetOf<Int>()
  repeat(14) { frame ->
   val oldTop=avatar.top
   if(frame>=delay) avatar.top=p.paddingTop
   // Synthetic host-change dispatch, NOT the real Android observer.
   if(avatar.top!=oldTop && messageDetailsPositionListeners.actions.isEmpty()) {
    check(scheduleAvatarDetailsPosition(label,p,anchor,null,"above",4,false,0))
   }
   messageDetailsPositionListeners.frame()
   check(p.paddingTop <= 45) { "FRAME_REPEATED_RESERVE delay="+delay+" padding="+p.paddingTop }
   if(frame<delay) check(label.visibility==View.INVISIBLE) { "FRAME_PREMATURE_VISIBLE delay="+delay+" frame="+frame }
   if(label.visibility==View.VISIBLE) {
    check(label.top==avatar.top-20) { "FRAME_WRONG_SIDE_OR_COORDINATE delay="+delay+" frame="+frame }
    visibleTops.add(label.top)
   }
   trace.add("f="+frame+",avatar="+avatar.top+",padding="+p.paddingTop+",label="+label.top+",visible="+label.visibility)
  }
  check(messageDetailsPositionListeners.actions.isEmpty()) { "Frame retry failed to terminate" }
  check(label.visibility==View.VISIBLE && visibleTops.size==1) { "FRAME_NEVER_SETTLED_OR_VISIBLE_JUMP delay="+delay }
  val fixedTop=label.top
  repeat(10) { n ->
   val lp=label.layoutParams as RelativeLayout.LayoutParams
   lp.leftMargin=-100-n
   if(messageDetailsPositionListeners.actions.isEmpty()) {
    check(scheduleAvatarDetailsPosition(label,p,anchor,null,"above",4,false,0))
   }
   messageDetailsPositionListeners.frame()
   check(label.visibility==View.VISIBLE && label.top==fixedTop) { "FRAME_VALID_COORDINATE_BLINK delay="+delay+" n="+n }
  }
  messageDetailsPositionListeners.frame()
  check(messageDetailsPositionListeners.actions.isEmpty())
  println("MODEL delay="+delay+" "+trace.joinToString(" | "))
 }
`);
replaceOnce(' Harness().repeatedDelayedHostLayout()', ' for(delay in listOf(0,1,3,10)) Harness().frames(delay)\\n Harness().repeatedDelayedHostLayout()');
const fixtureModule = new Module(base, module);
fixtureModule.filename = base;
fixtureModule.paths = module.paths;
fixtureModule._compile(code, base);
