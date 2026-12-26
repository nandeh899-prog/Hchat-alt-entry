package com.tencent.mm.ui.conversation

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RelativeLayout
import android.widget.TextView
import com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView

open class MainUiBase {
    open fun onResume() = Unit
    open fun onDestroy() = Unit
}
class OtherUi : MainUiBase()

// Title sits outside id/jlt. The optional bounce wrapper sits inside that frame.
class MainUI : MainUiBase() {
    var nativeRoot: MainUIView? = null
    var inflationCount = 0
    val window = FrameLayout()
    val contentLayer = FrameLayout().apply { id = 1002 }
    val bounce = FrameLayout()
    val actionBar = View().apply { id = 1001 }
    init {
        window.measureAndLayout(height = 1200, top = 11)
        contentLayer.measureAndLayout(height = 1000, top = 29)
        bounce.measureAndLayout(height = 1000)
        actionBar.measureAndLayout(height = 56, top = 29 + 24)
        window.addView(contentLayer, FrameLayout.LayoutParams(400, 1000))
        contentLayer.addView(bounce, FrameLayout.LayoutParams(400, 1000))
        window.addView(actionBar, FrameLayout.LayoutParams(400, 56))
        window.dispatchAttachedToWindow()
    }
    fun getLayoutView(): View {
        inflationCount++
        return MainUIView().also { nativeRoot = it }
    }
    override fun onResume() {
        if (nativeRoot?.parent !== bounce) {
            bounce.removeAllViews()
            nativeRoot?.let {
                bounce.addView(it, FrameLayout.LayoutParams(400, 1000))
                it.measureAndLayout(height = 1000)
            }
        }
    }
}

class MainUIView : RelativeLayout() {
    var list: View = ConversationListView()
        private set
    val mask = View()
    val backgroundView = View().apply { visibility = View.GONE }
    init {
        addView(backgroundView, LayoutParams(400, 1000))
        addView(list, LayoutParams(400, 1000).apply {
            topMargin = 20
            addRule(ALIGN_PARENT_TOP)
        })
        addView(mask, LayoutParams(400, 24).apply { addRule(ALIGN_PARENT_TOP) })
    }
    fun replaceWithRecycler(reuseParams: Boolean): View {
        val old = list
        val params = if (reuseParams) old.layoutParams else LayoutParams(400, 1000).apply {
            topMargin = 32
            addRule(ALIGN_PARENT_TOP)
        }
        removeView(old)
        list = ConversationRecyclerView()
        addView(list, 1, params)
        return old
    }
}
class ConversationListView : ViewGroup() {
    var panelOpen = false
    var failPanelState = false
    fun k(): Boolean { check(!failPanelState) { "native state failure" }; return panelOpen }
    // Synthetic collapsed-header baseline: 60 px remains in the list viewport.
    // Together with the native 20 px list margin this puts the first conversation
    // below this fixture's 24 + 56 px status/title area. This is not device evidence.
    // 真机层级：列表页头 cg7 内另有一份数量标题，与标签带同属列表体系。
    val nativeHeader = FrameLayout().apply { id = 1003; measureAndLayout(top = -940, height = 1000) }
    val duplicateTitle = TextView().apply { id = 1004; measureAndLayout(top = 960, height = 24) }
    val unrelatedHeader = RelativeLayout().apply { id = 1006 }
    val unrelatedTitle = TextView().apply { id = 1004; measureAndLayout(height = 24) }
    val miniPanelHeader = FrameLayout().apply { id = 1005; measureAndLayout(height = 1000); visibility = View.GONE }
    val firstConversation = View().apply { measureAndLayout(top = 60, height = 56) }
    init {
        unrelatedHeader.addView(unrelatedTitle, LayoutParams(400, 24))
        addView(unrelatedHeader, LayoutParams(400, 100))
        addView(miniPanelHeader, LayoutParams(400, 1000))
        val countContent = RelativeLayout().apply { id = 1006; measureAndLayout(height = 1000) }
        countContent.addView(duplicateTitle, LayoutParams(400, 24))
        nativeHeader.addView(countContent, LayoutParams(400, 1000))
        addView(nativeHeader, LayoutParams(400, 1000))
        addView(firstConversation, LayoutParams(400, 56))
    }
}
