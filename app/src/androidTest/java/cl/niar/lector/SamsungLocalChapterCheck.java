package cl.niar.lector;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Optional check using an already downloaded chapter in a temporary library. */
public class SamsungLocalChapterCheck extends ActivityInstrumentationTestCase2<MainActivity> {
 public SamsungLocalChapterCheck(){super(MainActivity.class);}

 public void testTranslateDownloadedChapterThroughReader() throws Throwable {
  File cache=getInstrumentation().getTargetContext().getCacheDir();
  File input=new File(cache,"samsung-chapter-check.json");
  if(!input.isFile())return;
  JSONObject chapter=new JSONObject(new String(Files.readAllBytes(input.toPath()),StandardCharsets.UTF_8));
  String title=chapter.getString("title"), original=chapter.getString("original");
  String paragraphs=original.startsWith(title)?title+"\n\n"+original.substring(title.length()).stripLeading():original;
  String id="samsung-test",url="samsung-test-chapter";
  MainActivity activity=getActivity();
  Store previousStore=activity.store;
  try(SQLiteDatabase db=SQLiteDatabase.create(null);Store fixture=new Store(activity){
   @Override public SQLiteDatabase getReadableDatabase(){return db;}
   @Override public SQLiteDatabase getWritableDatabase(){return db;}
  }){
   fixture.onCreate(db);
   db.execSQL("INSERT INTO books(id,title) VALUES(?,?)",new Object[]{id,chapter.getString("book")});
   db.execSQL("INSERT INTO chapters(url,book,title,ord,original,translated,translation_engine) VALUES(?,?,?,0,?,'previous translation','gemini')",
    new Object[]{url,id,title,original});
   try{
    runTestOnUiThread(()->{
     activity.store=fixture;activity.book=id;activity.chapter=url;activity.reader(false);
     assertTrue("Open the reader's translation menu",press(activity.content,"Traducir de nuevo…"));
    });
    getInstrumentation().waitForIdleSync();
    long started=SystemClock.elapsedRealtime();
    assertTrue("Select Samsung local in the translation menu",selectSamsung());
    activity.io.submit(()->{}).get(4,TimeUnit.MINUTES);
    getInstrumentation().waitForIdleSync();
    String translated;
    try(Cursor row=db.rawQuery("SELECT original,translated,translation_engine FROM chapters WHERE url=?",new String[]{url})){
     assertTrue(row.moveToFirst());
     assertTrue("Original is preserved",original.equals(row.getString(0)));
     assertEquals(SamsungPackTranslator.ID,row.getString(2));
     translated=row.getString(1);
    }
    try(Cursor version=db.rawQuery("SELECT translated,engine FROM translation_versions WHERE url=?",new String[]{url})){
     assertTrue("Previous version is retained",version.moveToFirst());
     assertEquals("previous translation",version.getString(0));
     assertEquals("gemini",version.getString(1));
    }
    long expected=java.util.Arrays.stream(paragraphs.split("\\R+")).filter(line->!line.trim().isEmpty()).count();
    long received=translated.split("\\R+").length;
    assertEquals("Original paragraphs represented in translation",expected,received);
    android.util.Log.i("SamsungChapterCheck","Paragraphs "+received+"/"+expected+", input characters "+original.length()
     +", output characters "+translated.length()+", seconds "+((SystemClock.elapsedRealtime()-started)/1000.0));
    Files.write(new File(cache,"samsung-chapter-result.txt").toPath(),translated.getBytes(StandardCharsets.UTF_8));
   }finally{
    runTestOnUiThread(()->{activity.screen="dashboard";activity.store=previousStore;});
   }
  }
 }

 private boolean selectSamsung(){
  AccessibilityNodeInfo root=getInstrumentation().getUiAutomation().getRootInActiveWindow();
  if(root==null)return false;
  List<AccessibilityNodeInfo> items=root.findAccessibilityNodeInfosByText("Samsung local · sin conexión");
  for(AccessibilityNodeInfo item:items){
   if(item.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
   AccessibilityNodeInfo parent=item.getParent();
   if(parent!=null&&parent.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
  }
  return false;
 }

 private boolean press(View view,String label){
  if(view instanceof TextView&&label.contentEquals(((TextView)view).getText()))return view.performClick();
  if(view instanceof ViewGroup){
   ViewGroup group=(ViewGroup)view;
   for(int i=0;i<group.getChildCount();i++)if(press(group.getChildAt(i),label))return true;
  }
  return false;
 }
}
