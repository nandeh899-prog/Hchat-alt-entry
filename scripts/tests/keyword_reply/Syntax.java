import java.nio.file.*;
public class Syntax {
 public static void main(String[] args) throws Exception {
  for (String name : new String[]{"main.java", "ai_engine.java", "diange_engine.java"}) {
   bsh.ScriptSyntaxValidator.Result result = bsh.ScriptSyntaxValidator.validate(Files.readString(Path.of(args[0],name)));
   if (result.error != null) throw new AssertionError(name+":"+result.line+":"+result.column+" "+result.error);
   System.out.println("Bundled grammar PASS: "+name);
  }
 }
}
