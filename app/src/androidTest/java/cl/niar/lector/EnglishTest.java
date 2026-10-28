package cl.niar.lector;
import android.test.InstrumentationTestCase;
public class EnglishTest extends InstrumentationTestCase {
 public void testPunctuationAndTextRemainReadable() throws Exception {
  try(English en=new English()){
   String actual=en.text("……\n你好\n！");
   assertTrue(actual.startsWith("……\n"));
   assertTrue(actual.toLowerCase().contains("hello"));
   assertTrue(actual.endsWith("！"));
  }
 }
}
