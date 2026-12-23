package com.aeonlab.toolkit.hooks.items.theme
import android.content.Context
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.hooks.items.roundavatar.RoundAvatarSettings
import com.aeonlab.toolkit.hooks.items.messagebubble.MessageBubbleSlot
import org.json.JSONObject
import java.io.File

fun main(args: Array<String>) {
 val context=Context(File(args[0], "data").apply { mkdirs() })
 val round=AeonLabStorage.preferences(context, RoundAvatarSettings.PREFS_NAME)
 round.edit().putBoolean(RoundAvatarSettings.KEY_ENABLE,true).putFloat(RoundAvatarSettings.KEY_RADIUS_FACTOR,0.32f).putString("secret","do-not-export").apply()
 val global=AeonLabStorage.preferences(context,"AeonLab_global_config")
 global.edit().putBoolean("round_avatar_enabled",false).apply()
 val dir=File(context.dir,"message_bubbles").apply { mkdirs() }
 val image=java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_ARGB)
 image.setRGB(0,0,0x55667788)
 val file=File(dir,MessageBubbleSlot.LEFT_LIGHT.fileName)
 javax.imageio.ImageIO.write(image,"png",file)
 val bytes=file.readBytes()
 val backup=ThemeAppearance.export(context)
 check(backup.length()==7)
 check(!backup.toString().contains("do-not-export"))
 check(backup.getJSONObject("round_avatar").getBoolean("enabled")==false)
 ThemeAppearance.validate(backup)
 round.edit().putFloat(RoundAvatarSettings.KEY_RADIUS_FACTOR,0.5f).apply()
 file.writeBytes(byteArrayOf(1,2,3))
 File(dir,MessageBubbleSlot.RIGHT_LIGHT.fileName).writeBytes(bytes)
 ThemeAppearance.apply(context,backup.toString())
 check(round.all[RoundAvatarSettings.KEY_RADIUS_FACTOR]==0.32f)
 check(round.all["secret"]=="do-not-export")
 check(file.readBytes().contentEquals(bytes))
 check(!File(dir,MessageBubbleSlot.RIGHT_LIGHT.fileName).exists())
 check(!global.getBoolean("round_avatar_enabled",true))
 val current=ThemeAppearance.export(context).toString()
 ThemeAppearance.apply(context,null)
 check(ThemeAppearance.export(context).toString()==current)
 val empty=JSONObject().put("round_avatar",JSONObject().put("enabled",true).put("values",JSONObject()))
 ThemeAppearance.apply(context,empty.toString())
 check(RoundAvatarSettings.KEY_RADIUS_FACTOR !in round.all)
 check(round.all["secret"]=="do-not-export")
 check(file.exists()) // absent bubbleImages keeps existing material
 fun reject(change: (JSONObject)->Unit) {
  val bad=JSONObject(backup.toString());change(bad)
  val before=ThemeAppearance.export(context).toString()
  check(runCatching { ThemeAppearance.apply(context,bad.toString()) }.isFailure)
  check(ThemeAppearance.export(context).toString()==before)
 }
 reject { it.getJSONObject("round_avatar").getJSONObject("values").getJSONObject(RoundAvatarSettings.KEY_ENABLE).put("type","string").put("value","true") }
 reject { it.getJSONObject("round_avatar").getJSONObject("values").put("unknown-key",JSONObject().put("type","boolean").put("value",true)) }
 reject { it.getJSONObject("bubbleImages").put("../../escape","AAAA") }
 reject { it.getJSONObject("bubbleImages").put("LEFT_LIGHT","not base64") }
 reject { it.getJSONObject("bubbleImages").put("LEFT_LIGHT",java.util.Base64.getEncoder().encodeToString("invalid picture".toByteArray())) }
 val defaults=JSONObject().put("bubbleImages",JSONObject())
 ThemeAppearance.apply(context,defaults.toString())
 check(!file.exists())
 println("ThemeAppearance: 20 round-trip/validation/default/material assertions passed")
}
