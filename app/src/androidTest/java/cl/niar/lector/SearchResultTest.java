package cl.niar.lector;
import android.app.Activity;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.test.ActivityInstrumentationTestCase2;
import android.view.KeyEvent;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.ValueCallback;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;

public class SearchResultTest extends ActivityInstrumentationTestCase2<MainActivity> {
 public SearchResultTest(){super(MainActivity.class);}

 public void testDeviceBackFromSourceBookRestoresResultsAndScroll() throws Throwable {
  MainActivity activity=getActivity();
  String queryUrl="https://xszj.org/s/?keyword=fixture-history";
  String bookUrl="https://xszj.org/b/123";
  WebView[] source={null};
  LinearLayout[] cards={null};
  java.util.concurrent.CountDownLatch detailReady=new java.util.concurrent.CountDownLatch(1);
  runTestOnUiThread(()->{
   if(android.os.Build.VERSION.SDK_INT>=27){activity.setShowWhenLocked(true);activity.setTurnScreenOn(true);}
   activity.sourceSearchPage("fixture");
   for(int i=0;i<activity.content.getChildCount();i++){
    View child=activity.content.getChildAt(i);
    if(child instanceof WebView){source[0]=(WebView)child;cards[0]=(LinearLayout)activity.content.getChildAt(i-1);break;}
   }
   assertNotNull(source[0]);
   WebView web=source[0];
   web.stopLoading();
   WebViewClient original=web.getWebViewClient();
   web.setWebViewClient(new WebViewClient(){
    @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
     String html=queryUrl.equals(request.getUrl().toString())
      ?"<main><section class='card'><ol><li>没有找到相关小说</li></ol></section></main>"
      :"<main><h1>Ficha de prueba</h1></main>";
     return new WebResourceResponse("text/html","UTF-8",new java.io.ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    @Override public void onPageFinished(WebView view,String url){
     original.onPageFinished(view,url);
     if(bookUrl.equals(url))detailReady.countDown();
    }
   });
   web.loadUrl(queryUrl);
  });
  waitForResults(cards[0]);
  ScrollView resultsScroll=activity.scroll;
  int offset=activity.dp(350);
  runTestOnUiThread(()->cards[0].addView(new View(activity),new LinearLayout.LayoutParams(-1,activity.dp(1800))));
  getInstrumentation().waitForIdleSync();
  runTestOnUiThread(()->{
   resultsScroll.scrollTo(0,offset);
   assertEquals(offset,resultsScroll.getScrollY());
   ((TextView)cards[0].getTag()).performClick();
   source[0].loadUrl(bookUrl);
  });
  assertTrue("Source book was opened",detailReady.await(10,java.util.concurrent.TimeUnit.SECONDS));
  getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
  waitForResults(cards[0]);
  waitForOffset(resultsScroll,offset);
  runTestOnUiThread(()->{
   assertEquals("source",activity.screen);
   assertSame(resultsScroll,activity.scroll);
   assertEquals(queryUrl,source[0].getUrl());
   ((TextView)cards[0].getTag()).performClick();
  });
  getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
  waitForResults(cards[0]);
  waitForOffset(resultsScroll,offset);

  android.app.Instrumentation.ActivityMonitor monitor=getInstrumentation().addMonitor(BookDetailsActivity.class.getName(),null,false);
  try{
   runTestOnUiThread(()->activity.startActivityForResult(new Intent(activity,BookDetailsActivity.class).putExtra("url",bookUrl),431));
   BookDetailsActivity detail=(BookDetailsActivity)getInstrumentation().waitForMonitorWithTimeout(monitor,10000);
   assertNotNull(detail);
   runTestOnUiThread(()->{if(android.os.Build.VERSION.SDK_INT>=27)detail.setShowWhenLocked(true);});
   getInstrumentation().waitForIdleSync();
   getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
   getInstrumentation().waitForIdleSync();
   runTestOnUiThread(()->{
    assertTrue("Android Back closes the translated book details",detail.isFinishing());
    assertEquals("source",activity.screen);
    assertSame(resultsScroll,activity.scroll);
    assertEquals(offset,resultsScroll.getScrollY());
   });
  }finally{getInstrumentation().removeMonitor(monitor);}
 }

 private void waitForResults(LinearLayout cards) throws Throwable {
  long deadline=android.os.SystemClock.elapsedRealtime()+10000;
  boolean[] ready={false};
  do{
   runTestOnUiThread(()->ready[0]=cards.getVisibility()==View.VISIBLE);
   if(ready[0])return;
   Thread.sleep(100);
  }while(android.os.SystemClock.elapsedRealtime()<deadline);
  fail("Translated results did not become visible");
 }

 private void waitForOffset(ScrollView scroll,int offset) throws Throwable {
  long deadline=android.os.SystemClock.elapsedRealtime()+5000;
  int[] actual={0};
  do{
   runTestOnUiThread(()->actual[0]=scroll.getScrollY());
   if(actual[0]==offset)return;
   Thread.sleep(100);
  }while(android.os.SystemClock.elapsedRealtime()<deadline);
  assertEquals("Scroll position was restored",offset,actual[0]);
 }

 public void testAddingFromDetailsKeepsSearchResultsAndScroll() throws Throwable {
  MainActivity activity=getActivity();
  String url="https://xszj.org/b/123";
  Store originalStore=activity.store;
  try(SQLiteDatabase database=SQLiteDatabase.create(null);
      Store fixture=new Store(activity){
       @Override public SQLiteDatabase getReadableDatabase(){return database;}
       @Override public SQLiteDatabase getWritableDatabase(){return database;}
       @Override org.jsoup.nodes.Document fetch(String requested){
        return org.jsoup.Jsoup.parse("<h1>Fixture</h1><a href='/b/123/c/1'>First chapter</a>",requested);
       }
      }){
   fixture.onCreate(database);
   runTestOnUiThread(()->{
    activity.store=fixture;
    activity.screen="source";
    activity.base("Buscar libros","xszj.org · «Fixture»");
    activity.content.addView(activity.text("Fixture",18,activity.ink),
     new LinearLayout.LayoutParams(-1,activity.dp(2500)));
   });
   try{
    getInstrumentation().waitForIdleSync();
    ScrollView results=activity.scroll;
    LinearLayout cards=activity.content;
    int offset=activity.dp(400);
    runTestOnUiThread(()->{
     results.scrollTo(0,offset);
     assertEquals(offset,results.getScrollY());
     activity.onActivityResult(431,Activity.RESULT_OK,new Intent().putExtra("url",url));
    });
    activity.io.submit(()->{}).get(10,java.util.concurrent.TimeUnit.SECONDS);
    getInstrumentation().waitForIdleSync();
    runTestOnUiThread(()->{
     assertTrue(fixture.activeBook("x123"));
     assertEquals("source",activity.screen);
     assertSame(results,activity.scroll);
     assertSame(cards,activity.content);
     assertEquals(offset,results.getScrollY());
    });
   }finally{
    runTestOnUiThread(()->activity.store=originalStore);
   }
  }
 }

 public void testTranslatedResultsAndOriginal() throws Throwable {
  MainActivity activity=getActivity();final LinearLayout[] holder=new LinearLayout[1];final TextView[] notice=new TextView[1];final WebView[] web=new WebView[1];java.util.concurrent.CountDownLatch loaded=new java.util.concurrent.CountDownLatch(1);
  runTestOnUiThread(()->{
   activity.screen="source";activity.base("Buscar libros","Prueba");
   LinearLayout results=new LinearLayout(activity);results.setOrientation(LinearLayout.VERTICAL);activity.content.addView(results);TextView toggle=new TextView(activity);results.setTag(toggle);
   WebView source=new WebView(activity){@Override public String getUrl(){return "https://xszj.org/s/?keyword=test";}};source.getSettings().setJavaScriptEnabled(true);source.setWebViewClient(new android.webkit.WebViewClient(){@Override public void onPageFinished(WebView v,String url){loaded.countDown();}});activity.content.addView(source);TextView guidance=new TextView(activity);activity.content.addView(guidance);holder[0]=results;notice[0]=guidance;web[0]=source;
   source.loadDataWithBaseURL("https://xszj.org/s/?keyword=test","""
    <main><section class="card"><ol><li>
    <a href="/b/414923" title="哈利不想当巫师，只想当超级英雄">
     <img src="/static/default/img/nocover.jpg"><h2>哈利不想当巫师，只想当超级英雄</h2>
     <p class="line-clamp-2">哈利收到了一封神秘的信。</p><p><time>2025-11-30</time></p>
    </a></li><li><a href="/b/414923" title="duplicate"></a></li></ol></section>
    <section aria-labelledby="sec-rec"><ul><li><a href="/b/999" title="Recommended">Recommended</a></li></ul></section></main>
    ""","text/html","UTF-8",null);
  });
  assertTrue("WebView fixture did not load",loaded.await(20,java.util.concurrent.TimeUnit.SECONDS));
  final String[] probe=new String[2];java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);runTestOnUiThread(()->{probe[0]=web[0].getUrl();web[0].evaluateJavascript("JSON.stringify({origin:location.origin,href:document.querySelector('a').href})",v->{probe[1]=v;done.countDown();});});assertTrue(done.await(10,java.util.concurrent.TimeUnit.SECONDS));assertTrue("page "+probe[0]+" probe "+probe[1],probe[0].startsWith("https://xszj.org/s/"));runTestOnUiThread(()->activity.showSearchResults(web[0],holder[0],notice[0],true));
  getInstrumentation().waitForIdleSync();long deadline=System.currentTimeMillis()+20000;String[] cardText={""};
  do{
   runTestOnUiThread(()->{StringBuilder b=new StringBuilder();collectText(holder[0],b);cardText[0]=b.toString();});
   if(cardText[0].toLowerCase().contains("harry")&&cardText[0].matches("(?s).*\\b[1-9][0-9]* capítulos\\b.*")&&cardText[0].toLowerCase().contains("letter"))break;
   Thread.sleep(500);
  }while(System.currentTimeMillis()<deadline);
  assertTrue("English title and excerpt: "+cardText[0],cardText[0].toLowerCase().contains("harry")&&cardText[0].toLowerCase().contains("letter"));
  assertTrue("Chapter count and cover placeholder: "+cardText[0],cardText[0].matches("(?s).*\\b[1-9][0-9]* capítulos\\b.*")&&cardText[0].contains("Sin portada"));
  assertTrue(cardText[0].contains("哈利不想当巫师，只想当超级英雄"));
  assertFalse(cardText[0].contains("2025-11-30"));
  assertEquals(1,holder[0].getChildCount());
  android.app.Instrumentation.ActivityMonitor monitor=getInstrumentation().addMonitor(BookDetailsActivity.class.getName(),null,false);
  runTestOnUiThread(()->holder[0].getChildAt(0).performClick());
  BookDetailsActivity detail=(BookDetailsActivity)getInstrumentation().waitForMonitorWithTimeout(monitor,10000);assertNotNull("Tapping a search result opens its detail page",detail);
  long limit=System.currentTimeMillis()+60000;final String[] snapshot=new String[1];
  do{runTestOnUiThread(()->{StringBuilder b=new StringBuilder();collectText(detail.getWindow().getDecorView(),b);snapshot[0]=b.toString();});if(snapshot[0].matches("(?s).*\\b[1-9][0-9]* capítulos\\b.*")&&!snapshot[0].contains("Traduciendo descripción"))break;Thread.sleep(500);}while(System.currentTimeMillis()<limit);
  assertTrue("Live catalog count: "+snapshot[0],snapshot[0].matches("(?s).*\\b[1-9][0-9]* capítulos\\b.*"));assertTrue("Status: "+snapshot[0],snapshot[0].contains("En publicación")||snapshot[0].contains("Finalizada"));assertTrue("Update: "+snapshot[0],snapshot[0].matches("(?s).*\\b[0-9]{4}-[0-9]{2}-[0-9]{2}.*"));assertTrue("Add action: "+snapshot[0],snapshot[0].contains("Añadir a mi biblioteca"));assertFalse("Description translated: "+snapshot[0],snapshot[0].contains("Traduciendo descripción"));assertFalse("Description translation failed: "+snapshot[0],snapshot[0].contains("No se pudo traducir la descripción"));
  Thread.sleep(600);getInstrumentation().waitForIdleSync();final android.graphics.Bitmap[] capture=new android.graphics.Bitmap[1];runTestOnUiThread(()->{View root=detail.getWindow().getDecorView();int w=root.getWidth(),h=root.getHeight();if(w>0&&h>0){root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);capture[0]=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);root.draw(new android.graphics.Canvas(capture[0]));}});if(capture[0]!=null){try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(getActivity().getCacheDir(),"detail-live-check.png"))){capture[0].compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}}
  runTestOnUiThread(detail::finish);getInstrumentation().waitForIdleSync();assertEquals(View.VISIBLE,holder[0].getVisibility());assertEquals(1,holder[0].getChildCount());getInstrumentation().removeMonitor(monitor);
 }
 private static void collectText(View view,StringBuilder text){if(view instanceof TextView)text.append(((TextView)view).getText()).append('\n');if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)collectText(group.getChildAt(i),text);}}
}
