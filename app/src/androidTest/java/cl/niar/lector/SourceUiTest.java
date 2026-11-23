package cl.niar.lector;

import android.app.Activity;
import android.database.sqlite.SQLiteDatabase;
import android.test.ActivityInstrumentationTestCase2;
import android.view.*;
import android.widget.*;
import java.util.concurrent.TimeUnit;

/** Explore -> native results -> details -> import -> offline jobs, with a temporary library. */
public class SourceUiTest extends ActivityInstrumentationTestCase2<MainActivity> {
 public SourceUiTest(){super(MainActivity.class);}
 public void testExploreImportAndDownloadUseSelectedSource()throws Throwable{
  MainActivity activity=getActivity();Store previous=activity.store;var prefs=activity.getSharedPreferences("sources",Activity.MODE_PRIVATE);String selected=prefs.getString("selected","x");
  try(SQLiteDatabase db=SQLiteDatabase.create(null);Store fixture=new Store(activity){@Override public SQLiteDatabase getReadableDatabase(){return db;}@Override public SQLiteDatabase getWritableDatabase(){return db;}}){
   fixture.onCreate(db);FreeSearchActivity search=null;BookDetailsActivity details=null;
   try{
    runTestOnUiThread(()->{activity.store=fixture;activity.explore();Spinner picker=findPicker(activity.content);assertNotNull(picker);assertEquals(3,picker.getCount());picker.setSelection(1);});getInstrumentation().waitForIdleSync();long selectedUntil=android.os.SystemClock.elapsedRealtime()+3000;while(!"p".equals(activity.selectedSource())&&android.os.SystemClock.elapsedRealtime()<selectedUntil)Thread.sleep(50);assertEquals("p",activity.selectedSource());
    var monitor=getInstrumentation().addMonitor(FreeSearchActivity.class.getName(),null,false);runTestOnUiThread(()->activity.sourceSearchPage("中世纪的猎魔人"));search=(FreeSearchActivity)getInstrumentation().waitForMonitorWithTimeout(monitor,15000);assertNotNull(search);getInstrumentation().removeMonitor(monitor);
    FreeSearchActivity opened=search;waitForText(opened,"Ver ficha →");var detailMonitor=getInstrumentation().addMonitor(BookDetailsActivity.class.getName(),null,false);runTestOnUiThread(()->assertTrue(press(opened.getWindow().getDecorView(),"Ver ficha →")));details=(BookDetailsActivity)getInstrumentation().waitForMonitorWithTimeout(detailMonitor,15000);assertNotNull(details);getInstrumentation().removeMonitor(detailMonitor);BookDetailsActivity openedDetails=details;
    long until=android.os.SystemClock.elapsedRealtime()+30000;boolean[] loaded={false};while(android.os.SystemClock.elapsedRealtime()<until){runTestOnUiThread(()->loaded[0]=contains(openedDetails.getWindow().getDecorView(),"capítulos")&&!contains(openedDetails.getWindow().getDecorView(),"Contando catálogo"));if(loaded[0])break;Thread.sleep(100);}assertTrue("Details loaded chapter count",loaded[0]);
    runTestOnUiThread(()->assertTrue("Add button exists",press(openedDetails.getWindow().getDecorView(),"Añadir a mi biblioteca")));getInstrumentation().waitForIdleSync();long importUntil=android.os.SystemClock.elapsedRealtime()+30000;while(!fixture.activeBook("p11526")&&android.os.SystemClock.elapsedRealtime()<importUntil)Thread.sleep(100);activity.io.submit(()->{}).get(40,TimeUnit.SECONDS);getInstrumentation().waitForIdleSync();assertTrue("Result callback imported into temporary library",fixture.activeBook("p11526"));assertTrue("Imported complete catalog",fixture.chapterCount("p11526")>300);
    var jobs=OfflineWorker.chapterJobs(fixture,"p11526","","","test-token",10,2);assertEquals(2,jobs.size());assertTrue(jobs.get(0).getWorkSpec().input.getString("url").startsWith("https://www.piaotia.com/html/11/11526/"));assertTrue(jobs.get(0).getWorkSpec().input.getString("url").endsWith("8176708.html"));
    runTestOnUiThread(()->{activity.downloads();assertTrue(contains(activity.content,"Descargar más capítulos"));});
   }finally{
    Activity closeDetails=details,closeSearch=search;runTestOnUiThread(()->{if(closeDetails!=null)closeDetails.finish();if(closeSearch!=null)closeSearch.finish();activity.screen="dashboard";activity.store=previous;});prefs.edit().putString("selected",selected).commit();
   }
  }
 }
 private void waitForText(Activity activity,String text)throws Throwable{long until=android.os.SystemClock.elapsedRealtime()+30000;boolean[] found={false};while(android.os.SystemClock.elapsedRealtime()<until){runTestOnUiThread(()->found[0]=contains(activity.getWindow().getDecorView(),text));if(found[0])return;Thread.sleep(100);}fail("Missing UI: "+text);}
 private static Spinner findPicker(View v){if(v instanceof Spinner)return (Spinner)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){Spinner found=findPicker(g.getChildAt(i));if(found!=null)return found;}}return null;}
 private static boolean press(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText())&&v.isClickable())return v.performClick();if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(press(g.getChildAt(i),text))return true;}return false;}
 private static boolean contains(View v,String text){if(v instanceof TextView&&((TextView)v).getText().toString().contains(text))return true;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),text))return true;}return false;}
}
