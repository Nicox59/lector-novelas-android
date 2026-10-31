package cl.niar.lector;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.test.AndroidTestCase;
import androidx.work.OneTimeWorkRequest;
import java.util.List;

/** Uses in-memory fixtures only; never requests a translation or reads the user's library. */
public class OfflineRangeTest extends AndroidTestCase {
 private static final class MemoryStore extends Store {
  final SQLiteDatabase db=SQLiteDatabase.create(null);
  MemoryStore(Context context){super(context);onCreate(db);}
  @Override public SQLiteDatabase getReadableDatabase(){return db;}
  @Override public SQLiteDatabase getWritableDatabase(){return db;}
  @Override public synchronized void close(){db.close();super.close();}
 }
 private void chapters(MemoryStore store,int count){
  store.db.execSQL("INSERT INTO books(id,title,last,scroll) VALUES('b','Book','u150',123)");
  for(int i=0;i<count;i++)store.db.execSQL("INSERT INTO chapters(url,book,title,ord,original,translated,translation_engine,translation_model) VALUES(?,'b',?,?,'original','saved','mlkit','zh-en')",new Object[]{"u"+i,"Chapter "+(i+1),i});
 }
 public void testNextDownloadFollowsLastSavedEvenWithGaps(){
  try(MemoryStore store=new MemoryStore(getContext())){
   chapters(store,6);store.db.execSQL("UPDATE chapters SET translated=NULL");
   assertEquals(0,store.nextDownloadIndex("b"));
   store.db.execSQL("UPDATE chapters SET translated='saved' WHERE url IN ('u0','u2')");
   assertEquals(3,store.nextDownloadIndex("b"));assertEquals(1,store.missingBeforeDownloadIndex("b",3));
   store.db.execSQL("UPDATE chapters SET translated='saved' WHERE url='u5'");
   assertEquals(6,store.nextDownloadIndex("b"));assertEquals(3,store.missingBeforeDownloadIndex("b",6));
   assertEquals(0,store.nextDownloadIndex("other"));
  }
 }
 public void testQueueContainsExactlyChosenChaptersBeyond100(){
  try(MemoryStore store=new MemoryStore(getContext())){
   chapters(store,387);
   List<OneTimeWorkRequest> jobs=OfflineWorker.chapterJobs(store,"b","gemini","model","token",120,150);
   assertEquals(150,jobs.size());
   assertEquals("u120",jobs.get(0).getWorkSpec().input.getString("url"));
   assertEquals("u269",jobs.get(149).getWorkSpec().input.getString("url"));
   assertFalse(jobs.get(0).getWorkSpec().input.getBoolean("last",false));
   assertTrue(jobs.get(149).getWorkSpec().input.getBoolean("last",false));
   assertEquals("model",jobs.get(149).getWorkSpec().input.getString("model"));
   assertEquals(1,OfflineWorker.chapterJobs(store,"b","","","token",386,1).size());
   assertEquals(387,OfflineWorker.chapterJobs(store,"b","","","token",0,387).size());
  }
 }
 public void testSavedRangeControlsProgressIssuesAndResumedJobs(){
  try(MemoryStore store=new MemoryStore(getContext())){
   chapters(store,387);
   store.db.execSQL("INSERT INTO batches(book,target,target_model,start_index,chapter_count) VALUES('b','gemini','model',120,150)");
   store.recordTranslationFailure("u119","gemini","model","before");
   store.recordTranslationFailure("u120","gemini","model","inside");
   store.recordTranslationFailure("u270","gemini","model","after");
   store.saveTranslation("u121",new NovelTranslator.Result("improved","gemini","model"),null);
   assertEquals(150,store.batchProgress("b")[0]);assertEquals(1,store.batchProgress("b")[1]);
   assertTrue(store.batchIssues("b").contains("inside"));assertFalse(store.batchIssues("b").contains("before"));assertFalse(store.batchIssues("b").contains("after"));
   List<OneTimeWorkRequest> resumed=OfflineWorker.chapterJobs(store,"b","gemini","model","new-token",store.batchStart("b"),store.batchCount("b"));
   assertEquals(150,resumed.size());assertEquals("u120",resumed.get(0).getWorkSpec().input.getString("url"));assertEquals("u269",resumed.get(149).getWorkSpec().input.getString("url"));
   try(Cursor c=store.db.rawQuery("SELECT last,scroll FROM books",null)){assertTrue(c.moveToFirst());assertEquals("u150",c.getString(0));assertEquals(123,c.getInt(1));}
   try(Cursor c=store.db.rawQuery("SELECT original,translated FROM chapters WHERE url='u119'",null)){assertTrue(c.moveToFirst());assertEquals("original",c.getString(0));assertEquals("saved",c.getString(1));}
  }
 }
 public void testInvalidRangesDoNotChangeExistingBatch(){
  try(MemoryStore store=new MemoryStore(getContext())){
   chapters(store,12);store.db.execSQL("INSERT INTO batches(book,start_index,chapter_count,token) VALUES('b',2,5,'keep')");
   for(int[] range:new int[][]{{-1,1},{0,0},{0,-1},{0,13},{12,1},{11,2},{1,Integer.MAX_VALUE}}){
    try{OfflineWorker.startRange(getContext(),store,"b",false,range[0],range[1]);fail("Invalid range accepted");}catch(IllegalArgumentException expected){}
   }
   assertEquals(2,store.batchStart("b"));assertEquals(5,store.batchCount("b"));
   try(Cursor c=store.db.rawQuery("SELECT token FROM batches",null)){assertTrue(c.moveToFirst());assertEquals("keep",c.getString(0));}
   store.validateBatchRange("b",11,1);
  }
 }
 public void testVersionEightUpgradeKeepsExistingBatchAndLibrary(){
  try(MemoryStore store=new MemoryStore(getContext())){
   chapters(store,387);store.db.execSQL("DROP TABLE batches");
   store.db.execSQL("CREATE TABLE batches(book TEXT PRIMARY KEY,token TEXT,status TEXT,error TEXT,target TEXT,target_model TEXT,start_index INTEGER NOT NULL DEFAULT 0)");
   store.db.execSQL("INSERT INTO batches VALUES('b','keep','Pausado','','gemini','model',33)");
   store.onUpgrade(store.db,8,9);
   assertEquals(33,store.batchStart("b"));assertEquals(67,store.batchCount("b"));assertEquals(67,store.batchProgress("b")[0]);
   try(Cursor c=store.db.rawQuery("SELECT token,status,target,target_model FROM batches",null)){assertTrue(c.moveToFirst());assertEquals("keep",c.getString(0));assertEquals("Pausado",c.getString(1));assertEquals("gemini",c.getString(2));assertEquals("model",c.getString(3));}
   try(Cursor c=store.db.rawQuery("SELECT count(*),sum(original='original'),sum(translated='saved') FROM chapters",null)){assertTrue(c.moveToFirst());assertEquals(387,c.getInt(0));assertEquals(387,c.getInt(1));assertEquals(387,c.getInt(2));}
  }
 }
}
