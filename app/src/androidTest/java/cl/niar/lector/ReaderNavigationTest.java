package cl.niar.lector;

import android.database.sqlite.SQLiteDatabase;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public class ReaderNavigationTest extends ActivityInstrumentationTestCase2<MainActivity> {
 public ReaderNavigationTest(){super(MainActivity.class);}

 public void testNavigateFromBothEndsOfChapter() throws Throwable {
  MainActivity activity=getActivity();
  Store original=activity.store;
  try(SQLiteDatabase db=SQLiteDatabase.create(null);Store fixture=new Store(activity){
   @Override public SQLiteDatabase getReadableDatabase(){return db;}
   @Override public SQLiteDatabase getWritableDatabase(){return db;}
  }){
   fixture.onCreate(db);
   db.execSQL("INSERT INTO books(id,title) VALUES('novel','Novel'),('other','Another novel')");
   db.execSQL("INSERT INTO chapters(url,book,title,ord,original) VALUES"
    +"('first','novel','First',0,'First chapter text'),('second','novel','Second',0,'Second chapter text'),"
    +"('third','novel','Third',7,'Third chapter text'),('unrelated','other','Other',1,'Other chapter text')");
   try{
    runTestOnUiThread(()->{
     activity.store=fixture;
     activity.book="novel";
     activity.chapter="first";
     activity.reader(false);
     List<TextView> next=buttons(activity.content,"Siguiente capítulo →");
     assertEquals("Next appears at the start and the end",2,next.size());
     next.get(0).performClick();
     assertEquals("second",activity.chapter);
     buttons(activity.content,"← Capítulo anterior").get(0).performClick();
     assertEquals("first",activity.chapter);
     buttons(activity.content,"Siguiente capítulo →").get(1).performClick();
     assertEquals("second",activity.chapter);
     buttons(activity.content,"Siguiente capítulo →").get(0).performClick();
     assertEquals("third",activity.chapter);
    });
    getInstrumentation().waitForIdleSync();
   }finally{
    runTestOnUiThread(()->{activity.screen="dashboard";activity.store=original;});
   }
  }
 }

 private static List<TextView> buttons(View parent,String label){
  List<TextView> matching=new ArrayList<>();
  collectButtons(parent,label,matching);
  return matching;
 }

 private static void collectButtons(View view,String label,List<TextView> matching){
  if(view instanceof TextView&&view.isClickable()&&label.contentEquals(((TextView)view).getText()))matching.add((TextView)view);
  if(view instanceof ViewGroup){
   ViewGroup group=(ViewGroup)view;
   for(int i=0;i<group.getChildCount();i++)collectButtons(group.getChildAt(i),label,matching);
  }
 }
}
