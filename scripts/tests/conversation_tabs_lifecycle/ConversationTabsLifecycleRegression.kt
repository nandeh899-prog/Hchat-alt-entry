package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.RelativeLayout
import com.tencent.mm.ui.conversation.MainUI
import com.tencent.mm.ui.conversation.MainUIView
import com.tencent.mm.ui.conversation.ConversationListView
import com.tencent.mm.ui.conversation.OtherUi
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector

private var checks = 0
private var scenarios = 0
private fun expect(condition: Boolean, message: String) {
    checks++
    check(condition) { message }
}
private fun scenario(name: String, block: () -> Unit) {
    ConversationTabsRuntime.reset()
    block()
    scenarios++
    println("PASS: $name")
}
private val registry get() = HookRegistry.get()
private val loader get() = MainUI::class.java.classLoader!!
private fun install() = ConversationTabsRuntime.installUiHooks(loader)
private fun invoke(owner: Any, name: String): Any? =
    registry.invoke(owner, KavaReflector.findMethodRecursive(owner.javaClass, name)!!)
private fun MainUIView.listParams() = list.layoutParams as RelativeLayout.LayoutParams
private fun MainUI.resume() = invoke(this, "onResume")
private fun MainUI.strip() = checkNotNull(ConversationTabsRuntime.strip(this)) {
    "Lifecycle recovery must attach a strip to the retained native root"
}
private fun View.windowTop(): Int = IntArray(2).also(::getLocationInWindow)[1]
private fun MainUI.observer() = nativeRoot!!.viewTreeObserver
private fun ViewTreeObserver.expectListeners(count: Int) {
    expect(layoutListenerCount == count && drawListenerCount == count,
        "Expected $count geometry listener pair(s), found $layoutListenerCount/$drawListenerCount")
}

// A native traversal lays out the changed list margin, measures the strip, then
// dispatches global layout/pre-draw. A canceled pre-draw needs another traversal.
private fun MainUI.frame(): Boolean {
    val root = nativeRoot!!
    val listParams = root.listParams()
    root.list.measureAndLayout(top = listParams.topMargin, height = 1000 - listParams.topMargin - listParams.bottomMargin)
    val maskParams = root.mask.layoutParams as RelativeLayout.LayoutParams
    root.mask.measureAndLayout(top = maskParams.topMargin, height = maskParams.height)
    val strip = strip()
    strip.layout(top = (strip.layoutParams as FrameLayout.LayoutParams).topMargin, height = strip.measuredHeight)
    observer().dispatchOnGlobalLayout()
    return observer().dispatchOnPreDraw()
}
private fun MainUI.settle() {
    repeat(4) { if (frame()) return }
    error("Geometry never settled: production repeatedly canceled draw")
}
private fun ready(): MainUI {
    ConversationTabsRuntime.initialize(FeatureContext())
    return MainUI().also {
        invoke(it, "getLayoutView")
        it.resume()
        it.strip().measuredHeight = 48
        it.settle()
    }
}
private fun MainUI.expectBelowTitle(message: String) {
    expect(strip().visibility == View.VISIBLE, "$message: strip must be visible")
    expect(strip().windowTop() == actionBar.windowTop() + actionBar.height,
        "$message: tag top ${strip().windowTop()} must match title bottom ${actionBar.windowTop() + actionBar.height}")
}

fun main() {
    scenario("official plus restores delayed clickable loss without replacing listener") {
        val bar = FrameLayout(); val group = FrameLayout(); val plus = View()
        bar.addView(group, ViewGroup.LayoutParams(298,149)); group.addView(plus, ViewGroup.LayoutParams(149,149))
        bar.dispatchAttachedToWindow()
        plus.contentDescription = "更多功能按钮"
        fun frame(lift: Int = 303, pressed: Boolean = false) = ConversationTabsRuntime.moreTest(bar, plus, lift, pressed)
        frame(); expect(!plus.isClickable, "no synthetic menu")
        val listener: () -> Unit = {}; plus.nativeClick = listener
        frame(0); frame(303, true); expect(!plus.isClickable, "no offset or active gesture")
        plus.isEnabled = false; frame(); expect(!plus.isClickable, "respect disabled state")
        plus.isEnabled = true; plus.contentDescription = "搜索"; frame(); expect(!plus.isClickable, "ignore search")
        plus.contentDescription = "更多功能按钮"; plus.isClickable = true
        repeat(120) { if (it == 100) plus.isClickable = false; frame() }
        expect(plus.isClickable && plus.nativeClick === listener, "native plus restored")
        group.removeView(plus); plus.isClickable = false; frame(); expect(!plus.isClickable, "detached button ignored")
    }
    scenario("official to private keeps header clipped until layout catches up") {
        val owner = ready()
        val list = android.widget.ListView().apply {
            headerViewsCount = 1; count = 2
            repeat(2) { addView(View(), ViewGroup.LayoutParams(400, 150)) }
        }
        val header = list.getChildAt(0); val row = list.getChildAt(1)
        fun leave() {
            header.layout(top = 200, height = 391); row.layout(top = 591, height = 150)
            ConversationTabsRuntime.shiftTest(owner, list, 303)
            ConversationTabsRuntime.startExitTest(owner)
        }
        leave()
        expect(row.translationY == 0f && header.clipBounds?.bottom == 88, "no flash before refresh")
        repeat(5) { ConversationTabsRuntime.exitFrameTest(owner, list, 110L + it * 16L) }
        expect(header.clipBounds?.bottom == 88, "stale frames still clipped")
        header.layout(top = -103, height = 391)
        ConversationTabsRuntime.exitFrameTest(owner, list, 200L)
        expect(header.clipBounds == null, "native alignment releases immediately")
        leave(); ConversationTabsRuntime.exitFrameTest(owner, null, 120L)
        expect(header.clipBounds == null, "panel interrupts exit")
        leave(); ConversationTabsRuntime.exitFrameTest(owner, list, 1700L)
        expect(header.clipBounds == null, "bounded fallback")
    }
    scenario("official header overlap clips only until native panel or tab resumes") {
        val owner = ready()
        val list = android.widget.ListView().apply {
            headerViewsCount = 2; count = 3
            repeat(3) { addView(View(), ViewGroup.LayoutParams(400, 150)) }
        }
        val upper = list.getChildAt(0); upper.layout(top = 0, height = 100)
        val header = list.getChildAt(1); header.layout(top = 200, height = 391)
        val row = list.getChildAt(2); row.layout(top = 591, height = 150)
        val base = android.graphics.Rect(3, 4, 380, 389); header.clipBounds = base
        repeat(120) { ConversationTabsRuntime.shiftTest(owner, list, 303) }
        expect(header.clipBounds == android.graphics.Rect(3, 4, 380, 88), "header ends at visual first row")
        expect(upper.clipBounds == null && row.clipBounds == null && list.clipBounds == null, "other layers untouched")
        ConversationTabsRuntime.shiftTest(owner, null, 0)
        expect(header.clipBounds == base, "restore original clip for panel")
        header.clipBounds = null
        ConversationTabsRuntime.shiftTest(owner, list, 303)
        ConversationTabsRuntime.shiftTest(owner, list, 0)
        expect(header.clipBounds == null, "restore null on native recovery")
        ConversationTabsRuntime.shiftTest(owner, list, 303)
        header.clipBounds = base
        ConversationTabsRuntime.shiftTest(owner, null, 0)
        expect(header.clipBounds == base, "preserve native changes")
    }
    scenario("empty filtered footer is reversible without scrolling or changing list padding") {
        val owner = ready()
        val list = android.widget.ListView().apply {
            count = 2; headerViewsCount = 1; footerViewsCount = 1
            measureAndLayout(height = 1000)
            paddingBottom = 20
        }
        val box = FrameLayout()
        val spacer = View()
        box.addView(spacer, ViewGroup.LayoutParams(400, 60))
        list.addView(View(), ViewGroup.LayoutParams(400, 100))
        list.addView(box, ViewGroup.LayoutParams(400, -2))
        fun fit(active: Boolean = true) = ConversationTabsRuntime.emptyTest(owner, list, active)
        fit(false)
        expect(spacer.layoutParams.height == 60, "inactive")
        spacer.isClickable = true
        fit()
        expect(spacer.layoutParams.height == 60, "interactive footer ignored")
        spacer.isClickable = false
        list.isPressed = true
        fit()
        expect(spacer.layoutParams.height == 60, "press ignored")
        list.isPressed = false
        fit()
        expect(spacer.layoutParams.height == 880, "fill below strip")
        val requests = spacer.layoutRequests
        repeat(120) { fit() }
        expect(spacer.layoutRequests == requests, "no repeated layout")
        list.count = 3
        fit()
        expect(spacer.layoutParams.height == 60, "nonempty restored")
        list.count = 2
        fit()
        fit(false)
        expect(spacer.layoutParams.height == 60, "disabled restored")
        fit()
        spacer.layoutParams.height = 77
        repeat(120) { fit() }
        expect(spacer.layoutParams.height == 77, "native height wins across frames")
        fit(false)
        fit()
        expect(spacer.layoutParams.height == 880, "new activation can claim again")
        fit(false)
        expect(spacer.layoutParams.height == 77, "native change preserved")
        expect(list.selection == null && list.paddingBottom == 20, "scroll and padding unchanged")
    }
    scenario("official rows move without shifting wallpaper, header or footer") {
        val owner = ready()
        val list = android.widget.ListView().apply {
            headerViewsCount = 1; footerViewsCount = 1; count = 4
            measureAndLayout(top = 0, height = 2772)
            repeat(4) { addView(View(), ViewGroup.LayoutParams(400, 150)) }
        }
        val row = list.getChildAt(1); row.translationY = 5f
        repeat(120) { ConversationTabsRuntime.shiftTest(owner, list, 303) }
        expect(list.translationY == 0f && list.height == 2772 && list.getTag(ConversationTabsRuntime.WALLPAPER_Y_TAG) == null, "full wallpaper bounds")
        expect(list.getChildAt(0).translationY == 0f && list.getChildAt(3).translationY == 0f, "skip headers and footers")
        expect(row.translationY == -298f && list.getChildAt(2).translationY == -303f, "no accumulated lift")
        list.removeView(row); list.count--
        ConversationTabsRuntime.shiftTest(owner, list, 303)
        expect(row.translationY == 5f, "recycled row restored")
        ConversationTabsRuntime.shiftTest(owner, null, 0)
        expect(list.getChildAt(1).translationY == 0f, "restore on panel open or tab exit")
    }
    scenario("wallpaper follows only stable list correction and resets on exit") {
        val list = android.widget.ListView().apply { headerViewsCount = 1; dispatchAttachedToWindow() }
        val header = View(); val row = View()
        for (child in listOf(header, row)) list.addView(child, ViewGroup.LayoutParams(400, 120))
        val key = ConversationTabsRuntime.WALLPAPER_Y_TAG
        ConversationTabsRuntime.backdropTest(list, -303)
        expect(list.getTag(key) == -303, "wallpaper takes the same 303px correction as content")
        val reads = list.childReads
        repeat(120) { ConversationTabsRuntime.backdropTest(list, -303) }
        expect(list.childReads == reads, "stationary frames skip traversal")
        ConversationTabsRuntime.backdropTest(list, -96)
        expect(list.getTag(key) == -96 && header.redrawCount > 0 && row.redrawCount == 0, "panel replaces rather than adds offset; only header refreshed")
        ConversationTabsRuntime.backdropTest(list, 0)
        expect(list.getTag(key) == null, "no offset retained")
    }
    scenario("official list: delayed 303px gap with 14 headers does not accumulate") {
        val list = android.widget.ListView().apply {
            count = 16; headerViewsCount = 14
            measureAndLayout(top = 0, height = 2772)
            repeat(14) { addView(View(), ViewGroup.LayoutParams(400, 1)) }
            for (y in listOf(288, 1772)) addView(View().apply { measureAndLayout(top = y, height = 1000) }, ViewGroup.LayoutParams(400, 1000))
        }
        expect(ConversationTabsRuntime.gapTest(list, 288) == 0, "no gap at first draw")
        list.getChildAt(14).layout(top = 591)
        var lift = 0
        repeat(120) {
            val screenY = -lift
            lift = ConversationTabsRuntime.gapTest(list, 288 - screenY - lift)
            check(lift == 303)
        }
        expect(lift == 303, "stable offset over 120 frames")
        list.count = 40
        expect(ConversationTabsRuntime.gapTest(list, 288) == 0, "leave long lists alone")
        list.count = 16; list.getChildAt(14).layout(top = 288)
        expect(ConversationTabsRuntime.gapTest(list, 288) == 0, "release on native recovery")
    }
    scenario("short official list with 224px gap reserves only missing space and restores padding") {
        val owner = ready()
        val list = android.widget.ListView().apply {
            count = 2; paddingBottom = 16; paddingTop = 8
            measureAndLayout(top = 0, height = 1000)
            for (y in listOf(284, 634)) addView(View().apply { measureAndLayout(top = y, height = 350) }, ViewGroup.LayoutParams(400, 350))
            dispatchAttachedToWindow()
        }
        list.isPressed = true
        ConversationTabsRuntime.alignTest(owner, list) { expect(list.selection == null, "do not move pressed list") }
        list.isPressed = false
        ConversationTabsRuntime.alignTest(owner, list) {
            expect(list.paddingBottom == 240, "reserve exactly 224px")
            expect(list.selection == (0 to 52), "subtract existing top padding")
        }
        expect(list.paddingBottom == 16, "restore native padding on exit")
        list.count = 30
        ConversationTabsRuntime.alignTest(owner, list) { expect(list.paddingBottom == 16, "no reservation for long list") }
    }
    scenario("conversation scene hides duplicate title and restores native state outside it") {
        val owner = ready()
        val list = owner.nativeRoot!!.list
        val nativeList = list as ConversationListView
        val header = nativeList.nativeHeader
        val title = nativeList.duplicateTitle
        // 真机证伪：整张列表裁剪会连带切掉下拉小程序面板的“最近 / 搜索”。
        expect(list.clipBounds != null, "Conversation rows are clipped below the tag band")
        expect(header.isShown && header.parent === list, "Native list header stays attached and visible")
        expect(title.visibility == View.INVISIBLE, "Duplicate title inside the tag band is hidden")
        expect(title.windowTop() >= owner.strip().windowTop(),
            "Fixture title begins at or below the tag band")
        owner.contentLayer.translationY = 17f
        owner.settle()
        expect(title.visibility == View.INVISIBLE, "Hidden title follows translated content")
        owner.actionBar.translationY = 900f
        owner.observer().dispatchOnPreDraw()
        expect(owner.strip().visibility == View.INVISIBLE && title.visibility == View.VISIBLE,
            "Pulling the panel away restores the native title immediately")
        owner.actionBar.translationY = 0f
        owner.contentLayer.translationY = 0f
        owner.observer().dispatchOnPreDraw()
        expect(title.visibility == View.INVISIBLE, "Returning to conversations hides it again")
        ConversationTabsRuntime.setEnabled(false)
        expect(title.visibility == View.VISIBLE, "Disabling restores the original visibility")
        expect(list.clipBounds == null, "Disabling never leaves a clip behind")
    }

    scenario("multiple cg7 headers only hide the count title under wk") {
        val owner = ready()
        val list = owner.nativeRoot!!.list as ConversationListView
        expect(list.findViewById<View>(1006) === list.unrelatedHeader, "First cg7 is an unrelated mini-program card")
        expect(list.unrelatedTitle.visibility == View.VISIBLE, "Unrelated text1 stays visible")
        expect(list.duplicateTitle.visibility == View.INVISIBLE, "Only wk count title is hidden")
        expect(list.clipBounds != null, "Conversation clip prevents rows crossing title and tabs")
    }

    scenario("mini-program header hides overlay and closing restores it") {
        val owner = ready()
        val list = owner.nativeRoot!!.list as ConversationListView
        list.miniPanelHeader.visibility = View.VISIBLE
        owner.observer().dispatchOnPreDraw()
        owner.expectBelowTitle("Visible wn without native open state")
        expect(list.duplicateTitle.visibility == View.INVISIBLE, "A mounted wn must not restore duplicate title")
        list.panelOpen = true
        owner.settle()
        expect(owner.strip().visibility == View.INVISIBLE, "Native open state hides entire overlay")
        expect(list.duplicateTitle.visibility == View.VISIBLE, "Opening panel restores native title")
        expect(list.unrelatedTitle.visibility == View.VISIBLE && list.clipBounds == null, "Panel cards stay visible and unclipped")
        expect(owner.nativeRoot!!.listParams().topMargin == 68 && list.translationY == -48f, "Expanded panel offsets spacing without relayout")
        list.panelOpen = false
        list.miniPanelHeader.visibility = View.GONE
        owner.settle()
        owner.expectBelowTitle("Closing mini-program panel")
        expect(list.duplicateTitle.visibility == View.INVISIBLE, "Closing panel resumes count title masking")
        list.removeView(list.miniPanelHeader)
        owner.settle()
        list.miniPanelHeader.visibility = View.VISIBLE
        list.addView(list.miniPanelHeader, ViewGroup.LayoutParams(400, 1000))
        list.panelOpen = true
        owner.settle()
        expect(owner.strip().visibility == View.INVISIBLE, "Dynamically attached wn also hides overlay")
        list.removeView(list.miniPanelHeader)
        list.panelOpen = false
        owner.settle()
        owner.expectBelowTitle("Removing mini-program header")
        ConversationTabsRuntime.setEnabled(false)
        expect(list.duplicateTitle.visibility == View.VISIBLE, "Disabling restores title after panel transitions")
    }

    scenario("expanded panel restores clipping and spacing even with hidden action bar") {
        val owner = ready()
        val list = owner.nativeRoot!!.list as ConversationListView
        val clip = checkNotNull(list.clipBounds)
        expect(clip.top + list.windowTop() == owner.strip().windowTop() + owner.strip().height,
            "Conversation clip starts exactly below tabs and protects native title from scrolled rows")
        list.panelOpen = true
        owner.actionBar.visibility = View.INVISIBLE
        owner.settle()
        expect(list.clipBounds == null, "Hidden action bar cannot leave a stale panel clip")
        expect(list.translationY == -48f, "Hidden action bar does not block panel spacing compensation")
        expect(list.duplicateTitle.visibility == View.VISIBLE, "Panel native title is restored")
        list.panelOpen = false
        owner.actionBar.visibility = View.VISIBLE
        owner.settle()
        owner.expectBelowTitle("Panel closed after action bar returns")
        expect(list.clipBounds != null, "Conversation clip is reinstalled on close")
    }

    scenario("native panel transitions never relayout the list or cancel its pull") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val list = root.list as ConversationListView
        val requests = list.layoutRequests
        val nativeMargin = root.listParams().topMargin
        repeat(3) {
            list.panelOpen = true
            owner.settle()
            // 模拟微信 onScroll 的 isInLayout -> a(0) 分支；旧版占位切换必定触发。
            if (list.layoutRequests != requests) list.panelOpen = false
            expect(list.panelOpen, "The native open state must survive the next layout")
            expect(list.layoutRequests == requests && root.listParams().topMargin == nativeMargin,
                "Opening must not request a list layout")
            expect(list.translationY == -48f && list.clipBounds == null,
                "Panel offsets the reservation and draws without clipping")
            list.panelOpen = false
            owner.settle()
            expect(list.translationY == 0f && list.layoutRequests == requests,
                "Closing restores translation without relayout")
            owner.expectBelowTitle("Repeated native panel close")
        }
        list.panelOpen = true
        owner.settle()
        ConversationTabsRuntime.setEnabled(false)
        expect(list.translationY == 0f && root.listParams().topMargin == 20,
            "Disabling in the expanded panel restores native margin and translation")
    }

    scenario("panel bottom coverage survives repeated opens and restores native bottom updates") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val list = root.list as ConversationListView
        expect(root.listParams().bottomMargin == -48, "Bottom extends by one measured tag height")
        repeat(3) {
            list.panelOpen = true
            owner.settle()
            expect(list.height == 980, "List retains its full native height")
            expect(list.windowTop() + list.height >= root.windowTop() + 1000,
                "Translated expanded panel covers the native bottom")
            list.panelOpen = false
            owner.settle()
        }
        root.listParams().bottomMargin = 12
        owner.settle()
        expect(root.listParams().bottomMargin == -36, "Native bottom update becomes the baseline")
        ConversationTabsRuntime.setEnabled(false)
        expect(root.listParams().bottomMargin == 12, "Disable restores latest native bottom margin")
    }

    scenario("panel translation restores on detach and preserves native updates") {
        val owner = ready()
        val list = owner.nativeRoot!!.list as ConversationListView
        list.translationY = 13f
        owner.settle()
        list.panelOpen = true
        owner.settle()
        expect(list.translationY == -35f, "Panel compensation preserves the native translation baseline")
        owner.bounce.removeView(owner.nativeRoot!!)
        expect(list.translationY == 13f && list.clipBounds == null,
            "Detaching restores the native transform and clipping")
        owner.resume()
        owner.settle()
        expect(list.translationY == -35f, "Reattachment applies exactly one offset")
        list.translationY = 27f
        ConversationTabsRuntime.setEnabled(false)
        expect(list.translationY == 27f, "Disabling respects an unseen native translation update")
    }

    scenario("count title below tag band stays hidden while tags are active") {
        val owner = ready()
        val list = owner.nativeRoot!!.list as ConversationListView
        list.duplicateTitle.measureAndLayout(top = 1100, height = 24)
        owner.settle()
        expect(list.duplicateTitle.visibility == View.INVISIBLE, "Shifted native count title cannot reappear below tags")
        ConversationTabsRuntime.setEnabled(false)
        expect(list.duplicateTitle.visibility == View.VISIBLE && list.clipBounds == null,
            "Disabling restores native title and clipping")
    }

    scenario("native panel state failure restores native drawing and logs only once") {
        val owner = ready()
        val list = owner.nativeRoot!!.list as ConversationListView
        val errors = HLog.errors.size
        list.failPanelState = true
        owner.settle()
        repeat(3) { owner.observer().dispatchOnPreDraw() }
        expect(owner.strip().visibility == View.INVISIBLE && list.clipBounds == null,
            "Unreadable native state fails closed without clipping the panel")
        expect(list.translationY == -48f, "Failure offsets tag spacing without relayout")
        expect(HLog.errors.size == errors + 1, "Native state failure produces a single error")
    }

    scenario("fixture keeps translation, scroll, measurement and layout distinct") {
        val parent = FrameLayout().apply { measureAndLayout(top = 30, height = 500); translationY = 9f; scrollY = 7 }
        val child = View().apply { measuredHeight = 40; translationY = 4f }
        parent.addView(child, FrameLayout.LayoutParams(100, 40))
        expect(child.height == 0, "Measured height does not imply that layout has run")
        child.layout(top = 20, height = 40)
        val requests = child.layoutRequests
        expect(child.windowTop() == 56, "Window location includes own/parent translation and subtracts parent scroll")
        child.y = 31f
        expect(child.top == 20 && child.translationY == 11f, "setY must preserve native layout top")
        expect(child.layoutRequests == requests, "Property translation must not request another layout")
        expect(!child.isAttachedToWindow && !child.isShown, "Detached views must not appear shown")
        parent.dispatchAttachedToWindow()
        expect(child.isShown && child.viewTreeObserver === parent.viewTreeObserver, "Attached hierarchy shares its observer")
    }
    scenario("early layout waits for fixed layer and never flashes at the status bar") {
        expect(install(), "Install early without FeatureContext")
        val owner = MainUI()
        val root = invoke(owner, "getLayoutView") as MainUIView
        expect(ConversationTabsRuntime.hostCount() == 0, "Detached layout waits for controller attachment")
        expect(root.childCount == 3, "Native root children stay intact")
        ConversationTabsRuntime.initialize(FeatureContext())
        owner.resume()
        val strip = owner.strip()
        expect(strip.getTag(ConversationTabsRuntime.hostTagKey()) === ConversationTabsRuntime.retainedHost(owner),
            "The live strip strongly retains the same host stored in the weak global index")
        expect(strip.tag == "aeonlab:conversation-tabs-root", "Keyed host storage preserves the ordinary root tag")
        expect(strip.parent === owner.contentLayer && strip.parent !== root, "Overlay belongs outside the bounce wrapper")
        expect(strip.visibility == View.INVISIBLE, "An enabled but unmeasured strip must start invisible")
        expect(owner.frame() && strip.visibility == View.INVISIBLE, "No measured strip means no zero-origin draw")
        expect(root.listParams().topMargin == 20, "No spacing is added before measurement")
        strip.measuredHeight = 48
        expect(!owner.frame() && strip.visibility == View.INVISIBLE, "Reserve the measured height before allowing a draw")
        expect(root.listParams().topMargin == 68, "Native margin receives exactly the measured strip height")
        expect(owner.frame(), "Draw resumes after the native list lays out")
        owner.expectBelowTitle("first visible frame")
        expect(strip.y == 80f, "Account for status/title height and fixed-parent window origin")
        expect(root.childCount == 3 && registry.count == 3, "No native child or lifecycle hook duplication")
    }
    scenario("resume recovers an existing native field without reinflating") {
        val owner = MainUI()
        val existing = owner.getLayoutView() as MainUIView
        expect(install(), "Late hook installation succeeds")
        owner.resume()
        expect(ConversationTabsRuntime.root(owner) === existing, "Recover the existing MainUIView field")
        expect(owner.inflationCount == 1, "Resume never calls the inflating getter")
        expect(owner.strip().visibility == View.GONE, "Early hosts remain disabled until feature initialization")
        owner.observer().expectListeners(0)
        ConversationTabsRuntime.initialize(FeatureContext())
        owner.strip().measuredHeight = 48
        owner.settle()
        owner.expectBelowTitle("initialization renders an earlier host")
    }
    scenario("collapsed, partial pull, full pull and return follow the native title") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val strip = owner.strip()
        val listRequests = root.list.layoutRequests
        val stripRequests = strip.layoutRequests
        owner.expectBelowTitle("collapsed")
        owner.actionBar.translationY = 175f
        owner.bounce.translationY = 90f
        expect(owner.observer().dispatchOnPreDraw(), "Translation alone must not cancel draw")
        owner.expectBelowTitle("partial pull")
        expect(strip.y == 255f && owner.actionBar.top == 53, "Follow property translation without changing native layout bounds")
        owner.actionBar.translationY = 900f
        owner.observer().dispatchOnPreDraw()
        expect(strip.visibility == View.INVISIBLE, "Hide a strip that would extend beyond the page at full pull")
        owner.actionBar.translationY = -200f
        owner.observer().dispatchOnPreDraw()
        expect(strip.visibility == View.INVISIBLE, "Never show the strip above the fixed content layer")
        owner.actionBar.translationY = 0f
        owner.bounce.translationY = 0f
        owner.observer().dispatchOnPreDraw()
        owner.expectBelowTitle("returned to conversations")
        expect(root.listParams().topMargin == 68, "Pull-down does not repeatedly add list spacing")
        expect(root.list.layoutRequests == listRequests && strip.layoutRequests == stripRequests,
            "Following pull-down translation must not trigger layout")
    }
    scenario("window transforms and parent scrolling preserve title alignment") {
        val owner = ready()
        owner.window.translationY = 13f
        owner.window.scrollY = 6
        owner.contentLayer.translationY = 17f
        owner.contentLayer.scrollY = 9
        owner.bounce.translationY = 73f
        owner.actionBar.translationY = 25f
        expect(owner.observer().dispatchOnPreDraw(), "Coordinate changes need no layout")
        owner.expectBelowTitle("nonzero window, content translation and scroll")
        expect(owner.strip().top == 0, "Only strip translation is updated, not FrameLayout bounds")
    }
    scenario("viewport clipping uses visible coordinates when the fixed parent scrolls") {
        val owner = ready()
        owner.contentLayer.scrollY = 75
        owner.actionBar.translationY = 850f
        owner.observer().dispatchOnPreDraw()
        owner.expectBelowTitle("strip fully inside scrolled viewport")
        expect(owner.strip().y == 1005f, "Child coordinates include parent scroll even when they exceed parent height")
        owner.contentLayer.scrollY = -100
        owner.actionBar.translationY = 900f
        owner.observer().dispatchOnPreDraw()
        expect(owner.strip().visibility == View.INVISIBLE,
            "A strip outside the visible viewport must hide even when its child coordinates fit")
        owner.actionBar.translationY = 0f
        owner.contentLayer.scrollY = 0
        owner.observer().dispatchOnPreDraw()
        owner.expectBelowTitle("viewport restored")
    }
    scenario("title, status bar and strip sizes use measured geometry") {
        val owner = ready()
        val root = owner.nativeRoot!!
        owner.actionBar.measureAndLayout(top = 29 + 37, height = 71)
        owner.strip().measuredHeight = 63
        expect(!owner.frame(), "Changed strip measurement reserves space before drawing")
        expect(root.listParams().topMargin == 83, "Replace the old strip height rather than stacking both heights")
        owner.settle()
        owner.expectBelowTitle("new title and status dimensions")
        expect(owner.strip().y == 108f, "Use the actual title bottom instead of fixed dp constants")
        root.listParams().topMargin = 36
        root.list.layoutParams = root.listParams()
        owner.settle()
        expect(root.listParams().topMargin == 99, "Native margin update becomes the new base")
        ConversationTabsRuntime.setEnabled(false)
        expect(root.listParams().topMargin == 36, "Disable restores the most recent native base")
    }
    scenario("missing dimensions or hidden native page never display misplaced tags") {
        val owner = ready()
        owner.actionBar.layout(height = 0)
        owner.frame()
        expect(owner.strip().visibility == View.INVISIBLE, "Unlaid title hides tags despite its measured height")
        owner.actionBar.layout(height = 56)
        owner.contentLayer.layout(height = 0)
        owner.frame()
        expect(owner.strip().visibility == View.INVISIBLE, "Unlaid content frame hides tags")
        owner.contentLayer.layout(height = 1000)
        owner.actionBar.visibility = View.INVISIBLE
        owner.frame()
        expect(owner.strip().visibility == View.INVISIBLE, "Hidden native title hides tags")
        owner.actionBar.visibility = View.VISIBLE
        owner.nativeRoot!!.visibility = View.GONE
        owner.frame()
        expect(owner.strip().visibility == View.INVISIBLE, "Other pages cannot reveal a detached-looking tag strip")
        owner.nativeRoot!!.visibility = View.VISIBLE
        owner.settle()
        owner.expectBelowTitle("page visible again")
    }
    scenario("absent title and unsupported list params hide until native geometry returns") {
        val owner = ready()
        val root = owner.nativeRoot!!
        owner.window.removeView(owner.actionBar)
        owner.frame()
        expect(owner.strip().visibility == View.INVISIBLE, "A missing native title cannot leave stale visible coordinates")
        owner.window.addView(owner.actionBar, FrameLayout.LayoutParams(400, 56))
        owner.settle()
        owner.expectBelowTitle("native title restored")
        val nativeParams = root.listParams()
        root.list.layoutParams = ViewGroup.LayoutParams(400, 900)
        owner.observer().dispatchOnGlobalLayout()
        expect(owner.observer().dispatchOnPreDraw(), "Unsupported params must not block native drawing")
        expect(owner.strip().visibility == View.INVISIBLE, "Unsupported list geometry must not leave a visible overlay")
        root.list.layoutParams = nativeParams
        owner.settle()
        owner.expectBelowTitle("native list params restored")
    }
    scenario("only conversation list spacing changes; masks, rules and native params survive") {
        val owner = MainUI()
        val root = owner.getLayoutView() as MainUIView
        val listParams = root.listParams()
        val maskParams = root.mask.layoutParams as RelativeLayout.LayoutParams
        val maskRequests = root.mask.layoutRequests
        val backgroundParams = root.backgroundView.layoutParams
        ConversationTabsRuntime.initialize(FeatureContext())
        ConversationTabsRuntime.setEnabled(false)
        owner.resume()
        val nativeList = root.list as ConversationListView
        owner.frame()
        expect(nativeList.firstConversation.windowTop() == owner.actionBar.windowTop() + owner.actionBar.height,
            "Synthetic collapsed-header baseline places the first conversation below the native title")
        val headerTop = nativeList.nativeHeader.top
        val headerHeight = nativeList.nativeHeader.height
        val conversationTop = nativeList.firstConversation.top
        ConversationTabsRuntime.setEnabled(true)
        owner.strip().measuredHeight = 48
        owner.settle()
        expect(root.listParams() === listParams, "Keep the native list LayoutParams instance")
        expect(listParams.getRule(RelativeLayout.ALIGN_PARENT_TOP) == -1 && listParams.getRule(RelativeLayout.BELOW) == 0,
            "Preserve native positioning rules")
        expect(maskParams.topMargin == 0 && maskParams.height == 24,
            "Status mask must not shift or resize with tag spacing")
        expect(root.mask.layoutParams === maskParams && root.mask.layoutRequests == maskRequests,
            "Do not reassign status-mask layout params")
        expect(maskParams.getRule(RelativeLayout.ALIGN_PARENT_TOP) == -1 && maskParams.getRule(RelativeLayout.BELOW) == 0,
            "Do not re-anchor the native status mask")
        expect(root.backgroundView.layoutParams === backgroundParams && root.childCount == 3,
            "Preserve all native direct children")
        expect(root.list.top == 68 && owner.strip().height == 48,
            "The native list's laid-out origin moves by the measured tag height")
        expect(nativeList.firstConversation.windowTop() == owner.strip().windowTop() + owner.strip().height,
            "Added spacing puts the synthetic first conversation below the entire tag strip")
        expect(nativeList.nativeHeader.top == headerTop && nativeList.nativeHeader.height == headerHeight &&
            nativeList.firstConversation.top == conversationTop,
            "Adding strip space does not change the native header's own offset or child layout")
    }
    for (reuseParams in listOf(false, true)) scenario("recycler replacement handles reused native params=$reuseParams") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val old = root.replaceWithRecycler(reuseParams)
        owner.settle()
        val base = if (reuseParams) 20 else 32
        expect(root.list.javaClass.name.endsWith("ConversationRecyclerView"), "Exercise the parallel native recycler class")
        expect(root.listParams().topMargin == base + 48, "Apply spacing once after native list replacement")
        expect(owner.strip().visibility == View.VISIBLE, "Recycler replacement keeps tags visible")
        if (!reuseParams) expect((old.layoutParams as RelativeLayout.LayoutParams).topMargin == 20,
            "Detached legacy list recovers its original margin")
        ConversationTabsRuntime.setEnabled(false)
        expect(root.listParams().topMargin == base, "Recycler disable restores its own native margin")
    }
    scenario("disable restores native geometry and respects an unseen native margin update") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val observer = owner.observer()
        ConversationTabsRuntime.setEnabled(false)
        expect(owner.strip().visibility == View.GONE && root.listParams().topMargin == 20,
            "Disabled tags consume neither pixels nor native list space")
        observer.expectListeners(0)
        ConversationTabsRuntime.setEnabled(true)
        expect(owner.strip().visibility == View.INVISIBLE, "Re-enable waits for geometry")
        owner.settle()
        expect(root.listParams().topMargin == 68, "Re-enable applies spacing only once")
        root.listParams().topMargin = 44
        root.list.layoutParams = root.listParams()
        ConversationTabsRuntime.setEnabled(false)
        expect(root.listParams().topMargin == 44, "Do not overwrite native changes before our next pre-draw")
        observer.expectListeners(0)
    }
    scenario("repeated resumes and initialization reuse host, observers and children") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val strip = owner.strip()
        val additions = owner.contentLayer.additions
        repeat(5) {
            expect(install(), "Repeated hook installation remains successful")
            ConversationTabsRuntime.initialize(FeatureContext())
            owner.resume()
            owner.settle()
        }
        expect(owner.strip() === strip && owner.contentLayer.additions == additions, "Do not rebuild the fixed overlay")
        expect(root.childCount == 3 && registry.count == 3, "No duplicate native children or hooks")
        expect(owner.inflationCount == 1, "Repeated resume must not inflate another root")
        owner.observer().expectListeners(1)
        expect(root.attachListenerCount == 1, "One root attach listener per host")
    }
    scenario("ordinary scrolling avoids resource lookup, tree scans and layout requests") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val childReads = root.childReads
        val idLookups = owner.window.idLookups
        val resources = root.resources.identifierLookups
        val listRequests = root.list.layoutRequests
        val stripRequests = owner.strip().layoutRequests
        repeat(120) {
            root.list.scrollY = it * 3
            owner.observer().dispatchOnPreDraw()
        }
        expect(root.childReads == childReads, "Scroll-time pre-draw must reuse the cached list")
        expect(owner.window.idLookups == idLookups, "Scroll-time pre-draw must reuse the cached title")
        expect(root.resources.identifierLookups == resources, "Resource IDs must not be resolved each frame")
        expect(root.list.layoutRequests == listRequests && owner.strip().layoutRequests == stripRequests,
            "Stable geometry must not request repeated layout")
    }
    scenario("new native root replaces host and restores the detached old list") {
        val owner = ready()
        val previous = owner.nativeRoot!!
        val oldStrip = owner.strip()
        val current = invoke(owner, "getLayoutView") as MainUIView
        expect(current !== previous && current === owner.nativeRoot, "Return the fresh native layout unchanged")
        expect(oldStrip.parent == null && previous.listParams().topMargin == 20, "Remove old overlay and spacing immediately")
        expect(oldStrip.getTag(ConversationTabsRuntime.hostTagKey()) == null, "Root replacement releases the old strip's host tag")
        expect(previous.attachListenerCount == 0, "Remove old root attach listener")
        owner.resume()
        owner.strip().measuredHeight = 48
        owner.settle()
        expect(ConversationTabsRuntime.root(owner) === current, "Host tracks the replacement root")
        owner.expectBelowTitle("rebuilt page")
        owner.observer().expectListeners(1)
    }
    scenario("externally removed overlay is repaired without stacking list spacing") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val oldStrip = owner.strip()
        owner.contentLayer.removeView(oldStrip)
        owner.resume()
        val fresh = owner.strip()
        expect(fresh !== oldStrip && fresh.parent === owner.contentLayer, "Reattach after native removal")
        fresh.measuredHeight = 48
        owner.settle()
        expect(root.listParams().topMargin == 68 && root.childCount == 3, "Repair never adds the height twice")
        owner.observer().expectListeners(1)
    }
    scenario("content parent remount removes old overlay and installs on the new fixed frame") {
        val owner = ready()
        val oldStrip = owner.strip()
        val root = owner.nativeRoot!!
        val observer = owner.observer()
        owner.contentLayer.removeView(owner.bounce)
        observer.expectListeners(0)
        expect(oldStrip.visibility == View.INVISIBLE, "Detached page immediately hides its overlay")
        val replacement = FrameLayout().apply { id = 1002; measureAndLayout(top = 41, height = 900) }
        owner.window.addView(replacement, FrameLayout.LayoutParams(400, 900))
        replacement.addView(owner.bounce, FrameLayout.LayoutParams(400, 900))
        owner.resume()
        expect(oldStrip.parent == null && owner.strip().parent === replacement, "Resume follows the new fixed content ancestor")
        owner.strip().measuredHeight = 48
        owner.settle()
        owner.expectBelowTitle("remounted fixed parent")
        expect(root.listParams().topMargin == 68 && root.attachListenerCount == 1, "Keep one spacing adjustment and attach listener")
        observer.expectListeners(1)
    }
    scenario("detach, reattach and window observer replacement cleanly manage listeners") {
        val owner = ready()
        val root = owner.nativeRoot!!
        val originalObserver = owner.observer()
        owner.bounce.removeView(root)
        originalObserver.expectListeners(0)
        expect(owner.strip().visibility == View.INVISIBLE, "Detach hides strip before another draw")
        owner.bounce.addView(root, FrameLayout.LayoutParams(400, 1000))
        originalObserver.expectListeners(1)
        owner.settle()
        owner.expectBelowTitle("reattached root")
        owner.window.dispatchDetachedFromWindow()
        expect(!originalObserver.isAlive && originalObserver.drawListenerCount == 0, "Old window observer dies without retained callbacks")
        owner.window.dispatchAttachedToWindow()
        val replacementObserver = owner.observer()
        expect(replacementObserver !== originalObserver, "A recreated window has a fresh tree observer")
        replacementObserver.expectListeners(1)
        owner.settle()
        val destroyedStrip = owner.strip()
        invoke(owner, "onDestroy")
        replacementObserver.expectListeners(0)
        expect(destroyedStrip.getTag(ConversationTabsRuntime.hostTagKey()) == null, "Destroy clears the strong keyed host reference")
        expect(root.attachListenerCount == 0 && root.listParams().topMargin == 20, "Destroy restores geometry and releases root listener")
        expect(ConversationTabsRuntime.hostCount() == 0, "Destroy releases the host")
    }
    scenario("moving the content into another window reacquires that window's native title") {
        val owner = ready()
        val oldObserver = owner.observer()
        val secondWindow = FrameLayout().apply { measureAndLayout(top = 23, height = 1200) }
        val secondTitle = View().apply { id = 1001; measureAndLayout(top = 70, height = 64) }
        secondWindow.addView(secondTitle, FrameLayout.LayoutParams(400, 64))
        secondWindow.dispatchAttachedToWindow()
        owner.window.removeView(owner.contentLayer)
        oldObserver.expectListeners(0)
        secondWindow.addView(owner.contentLayer, FrameLayout.LayoutParams(400, 1000))
        owner.settle()
        expect(owner.actionBar.isAttachedToWindow, "Old title remains attached to the old window")
        expect(owner.strip().visibility == View.VISIBLE && owner.strip().windowTop() == secondTitle.windowTop() + secondTitle.height,
            "A still-attached title from another window must not stay cached")
        owner.observer().expectListeners(1)
        invoke(owner, "onDestroy")
        owner.observer().expectListeners(0)
    }
    scenario("destroy affects only its owner and lifecycle hooks accept another page") {
        val first = ready()
        val second = MainUI()
        invoke(second, "getLayoutView"); second.resume()
        second.strip().measuredHeight = 48
        second.settle()
        val secondStrip = second.strip()
        invoke(first, "onDestroy")
        expect(ConversationTabsRuntime.hostCount() == 1, "Destroy only the matching host")
        expect(secondStrip.parent === second.contentLayer && secondStrip.visibility == View.VISIBLE, "Other live owner remains visible")
        invoke(second, "onDestroy")
        expect(ConversationTabsRuntime.hostCount() == 0, "Last destroy clears hosts")
        val fresh = MainUI()
        invoke(fresh, "getLayoutView"); fresh.resume()
        expect(ConversationTabsRuntime.hostCount() == 1, "Installed lifecycle hooks remain reusable")
    }
    scenario("unrelated lifecycle callbacks, absent roots and native failures are ignored") {
        install()
        invoke(OtherUi(), "onResume")
        invoke(OtherUi(), "onDestroy")
        invoke(MainUI(), "onResume")
        expect(ConversationTabsRuntime.hostCount() == 0, "Only MainUI with an existing root can attach")
        registry.dispatch(MainUI(), KavaReflector.findMethodRecursive(MainUI::class.java, "getLayoutView")!!,
            MainUIView(), IllegalStateException("Native layout failed"))
        expect(ConversationTabsRuntime.hostCount() == 0, "Native failure cannot create a host")
    }
    scenario("partial hook installation rolls back and retries") {
        registry.failOn = "onResume"
        expect(!install(), "Report partial hook failure")
        expect(registry.count == 0 && registry.unhooks == 1, "Unhook the successful prefix")
        expect(HLog.errors.size == 1, "Keep installation errors observable")
        registry.failOn = null
        expect(install() && registry.count == 3, "Retry installs one hook per event")
        val owner = MainUI()
        invoke(owner, "getLayoutView"); owner.resume()
        expect(ConversationTabsRuntime.hostCount() == 1, "Retried hooks mount a host")
    }
    println("Conversation tabs lifecycle: $scenarios scenarios, $checks checks, 0 failures")
}
