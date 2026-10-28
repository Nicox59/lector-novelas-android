package cl.niar.lector;
import android.test.ActivityInstrumentationTestCase2;
import android.webkit.WebView;
import android.webkit.ValueCallback;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;

public class SearchResultTest extends ActivityInstrumentationTestCase2<MainActivity> {
 public SearchResultTest(){super(MainActivity.class);}
 public void testTranslatedResultsAndOriginal() throws Throwable {
  MainActivity activity=getActivity();final LinearLayout[] holder=new LinearLayout[1];final TextView[] notice=new TextView[1];final WebView[] web=new WebView[1];java.util.concurrent.CountDownLatch loaded=new java.util.concurrent.CountDownLatch(1);
  runTestOnUiThread(()->{
   activity.screen="source";activity.base("Buscar libros","Prueba");
   LinearLayout results=new LinearLayout(activity);results.setOrientation(LinearLayout.VERTICAL);activity.content.addView(results);TextView toggle=new TextView(activity);results.setTag(toggle);
   WebView source=new WebView(activity){@Override public String getUrl(){return "https://xszj.org/s/?keyword=test";}};source.getSettings().setJavaScriptEnabled(true);source.setWebViewClient(new android.webkit.WebViewClient(){@Override public void onPageFinished(WebView v,String url){loaded.countDown();}});activity.content.addView(source);TextView guidance=new TextView(activity);activity.content.addView(guidance);holder[0]=results;notice[0]=guidance;web[0]=source;
   source.loadDataWithBaseURL("https://xszj.org/s/?keyword=test","<html><body><a href='/b/414923'>哈利不想当巫师，只想当超级英雄</a><a href='/b/414923'>duplicate</a><a href='https://example.com/b/1'>external</a></body></html>","text/html","UTF-8",null);
  });
  assertTrue("WebView fixture did not load",loaded.await(20,java.util.concurrent.TimeUnit.SECONDS));
  final String[] probe=new String[2];java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);runTestOnUiThread(()->{probe[0]=web[0].getUrl();web[0].evaluateJavascript("JSON.stringify({origin:location.origin,href:document.querySelector('a').href})",v->{probe[1]=v;done.countDown();});});assertTrue(done.await(10,java.util.concurrent.TimeUnit.SECONDS));assertTrue("page "+probe[0]+" probe "+probe[1],probe[0].startsWith("https://xszj.org/s/"));runTestOnUiThread(()->activity.showSearchResults(web[0],holder[0],notice[0],true));
  getInstrumentation().waitForIdleSync();long deadline=System.currentTimeMillis()+12000;String translated="";
  while(System.currentTimeMillis()<deadline){final String[] value=new String[1];runTestOnUiThread(()->{LinearLayout card=(LinearLayout)holder[0].getChildAt(0);value[0]=card==null?"Traduciendo…":((TextView)card.getChildAt(0)).getText().toString();});translated=value[0];if(!translated.equals("Traduciendo…"))break;Thread.sleep(500);}
  assertTrue("English title should be translated: "+translated,translated.toLowerCase().contains("harry"));
  final String[] original=new String[1];runTestOnUiThread(()->{LinearLayout card=(LinearLayout)holder[0].getChildAt(0);original[0]=((TextView)card.getChildAt(1)).getText().toString();assertEquals(View.VISIBLE,holder[0].getVisibility());});
  assertEquals("哈利不想当巫师，只想当超级英雄",original[0]);assertEquals(1,holder[0].getChildCount());
 }
}
