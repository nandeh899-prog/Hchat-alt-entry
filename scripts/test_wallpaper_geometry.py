"""Exercise production wallpaper transforms with JVM affine and view substitutes."""
from pathlib import Path
import subprocess, tempfile
root = Path(__file__).resolve().parents[1]
s = (root/'app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ScreenAnchoredBitmapDrawable.kt').read_text()
def method(name):
    i = s.index('fun '+name+'(')
    return s[i:s.index(chr(10)+chr(32)*4+chr(125),i)+6]+chr(10)
code = '''import java.awt.geom.AffineTransform
class Matrix: AffineTransform(){
 fun reset()=setToIdentity()
 fun setScale(x:Float,y:Float)=setToScale(x.toDouble(),y.toDouble())
 fun setTranslate(x:Float,y:Float)=setToTranslation(x.toDouble(),y.toDouble())
 fun postTranslate(x:Float,y:Float)=preConcatenate(getTranslateInstance(x.toDouble(),y.toDouble()))
 fun setConcat(a:Matrix,b:Matrix){val t=AffineTransform(a);t.concatenate(b);setTransform(t)}
 fun invert(m:Matrix):Boolean {m.setTransform(createInverse());return true}
}
class View(val top:Int=0,val tag:Int=0,val scrollY:Int=0,val parent:View?=null){
 val left=0;val scrollX=0;fun getTag(key:Int):Any=tag
}
class Paint
class Bitmap(val width:Int,val height:Int){val isRecycled=false}
class Canvas(val isHardwareAccelerated:Boolean){
 val cm=Matrix();val result=Matrix()
 fun getMatrix(m:Matrix)=m.setTransform(cm)
 fun drawBitmap(b:Bitmap,m:Matrix,p:Paint)=result.setConcat(cm,m)
}
val matrix=Matrix();var bitmap=Bitmap(741,1600);val anchorWidth=1240;val anchorHeight=2772
''' + ''.join(method(n) for n in ['rebuild','staticLocInWindow','drawListSlice','drawWindowBitmap']).replace('android.graphics.Matrix','Matrix').replace('com.aeonlab.toolkit.hooks.items.conversationtabs.ConversationTabsRuntime.WALLPAPER_Y_TAG','1') + '''
fun main(){
 rebuild()
 for(hw in listOf(true,false)) for(tag in listOf(0,-167)) for(scroll in listOf(0,33)){
  val c=Canvas(hw);c.cm.translate(7.0,91.0);c.cm.scale(0.9,0.9)
  check(drawListSlice(View(167,tag,parent=View(scrollY=scroll)),c,Paint()))
  val y=if(hw) 167+tag-scroll else 0
  val p=doubleArrayOf(0.0,0.0,741.0,1600.0);c.result.transform(p,0,p,0,2)
  check(kotlin.math.abs(p[0])<0.001 && kotlin.math.abs(p[1]+y)<0.001)
  check(kotlin.math.abs(p[2]-1240)<0.001 && kotlin.math.abs(p[3]+y-2772)<0.001)
 }
 bitmap=Bitmap(1600,900);rebuild();check(matrix.scaleX==matrix.scaleY && matrix.translateX<0)
 println("wallpaper: 8 geometry cases and wide fallback passed")
}
'''
lib=Path('/root/work/kotlinlib')
with tempfile.TemporaryDirectory() as tmp:
    src=Path(tmp)/'Wall.kt';src.write_text(code)
    dep=str(lib/'kotlin-stdlib-2.4.0.jar')
    subprocess.run(['java','-cp',str(lib/'*'),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',dep,'-d',tmp,str(src)],check=True)
    subprocess.run(['java','-cp',tmp+':'+dep,'WallKt'],check=True)
