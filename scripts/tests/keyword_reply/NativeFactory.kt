package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import org.json.JSONObject
/** Android AI/media factory is substituted; lifecycle and subscription are production classes. */
internal object KeywordReplyRuntimeFactory {
 fun create(context:Context,snapshot:JSONObject,enabled:()->Boolean):KeywordReplyNativeRuntime =
  KeywordReplyNativeRuntime(context,JSONObject(snapshot.toString()).put("activationReady",true),enabled)
}
