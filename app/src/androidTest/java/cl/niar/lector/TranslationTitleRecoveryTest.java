package cl.niar.lector;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.test.AndroidTestCase;
import android.util.Log;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class TranslationTitleRecoveryTest extends AndroidTestCase {
 private static final class MemoryStore extends Store {
  final SQLiteDatabase db=SQLiteDatabase.create(null);
  MemoryStore(Context context){super(context);}
  @Override public SQLiteDatabase getReadableDatabase(){return db;}
  @Override public SQLiteDatabase getWritableDatabase(){return db;}
  @Override public synchronized void close(){db.close();super.close();}
 }
 public void testChapterMasqueradingAsHeadingIsRejectedAtomically(){
  try(MemoryStore store=new MemoryStore(getContext())){
   SQLiteDatabase db=store.db;store.onCreate(db);
   db.execSQL("INSERT INTO books(id,title,last,scroll) VALUES('b','Book','u',123)");
   db.execSQL("INSERT INTO chapters(url,book,title,original,translated,title_en) VALUES('u','b','Chapter 34','original','faithful translation','Correct heading')");
   try{store.saveTranslation("u",new NovelTranslator.Result("new body","gemini","model"),"Chapter 34\n\nA completely invented story");fail("A generated chapter cannot be saved as a title");}catch(IllegalArgumentException expected){}
   try(Cursor c=db.rawQuery("SELECT original,translated,title_en FROM chapters",null)){assertTrue(c.moveToFirst());assertEquals("original",c.getString(0));assertEquals("faithful translation",c.getString(1));assertEquals("Correct heading",c.getString(2));}
   try(Cursor c=db.rawQuery("SELECT count(*) FROM translation_versions",null)){assertTrue(c.moveToFirst());assertEquals(0,c.getInt(0));}
  }
 }
 public void testMigrationRestoresHeadingAndPausesWithoutChangingReading(){
  try(MemoryStore store=new MemoryStore(getContext())){
   SQLiteDatabase db=store.db;store.onCreate(db);
   db.execSQL("INSERT INTO books(id,title,last,scroll) VALUES('b','Book','u',123)");
   db.execSQL("INSERT INTO chapters(url,book,title,original,translated,title_en) VALUES('u','b','Chapter 34','original','faithful translation','Chapter 34\n\nInvented Kryptonian plot')");
   db.execSQL("INSERT INTO translation_versions(url,translated,title_en,engine) VALUES('u','older body','Tony wants to learn magic','mlkit')");
   db.execSQL("INSERT INTO history(url,book,scroll,fraction,visited) VALUES('u','b',123,0.64,1000)");
   db.execSQL("INSERT INTO batches(book,token,status,target,target_model) VALUES('b','old-token','Running','gemini','model')");
   store.onUpgrade(db,6,7);
   try(Cursor c=db.rawQuery("SELECT original,translated,title_en FROM chapters",null)){assertTrue(c.moveToFirst());assertEquals("original",c.getString(0));assertEquals("faithful translation",c.getString(1));assertEquals("Tony wants to learn magic",c.getString(2));}
   try(Cursor c=db.rawQuery("SELECT last,scroll FROM books",null)){assertTrue(c.moveToFirst());assertEquals("u",c.getString(0));assertEquals(123,c.getInt(1));}
   try(Cursor c=db.rawQuery("SELECT scroll,fraction,visited FROM history",null)){assertTrue(c.moveToFirst());assertEquals(123,c.getInt(0));assertEquals(0.64,c.getDouble(1));assertEquals(1000,c.getLong(2));}
   try(Cursor c=db.rawQuery("SELECT token,status FROM batches",null)){assertTrue(c.moveToFirst());assertFalse("old-token".equals(c.getString(0)));assertEquals("Pausado",c.getString(1));}
   try(Cursor c=db.rawQuery("SELECT title_en,restored_title FROM invalid_translation_titles",null)){assertTrue(c.moveToFirst());assertTrue(c.getString(0).contains("Kryptonian"));assertEquals("Tony wants to learn magic",c.getString(1));}
   assertEquals(0,Store.repairInvalidTitles(db));
  }
 }
 public void testNoBackupHeadingFallsBackToOriginalAndDisplayRejectsOversizedText(){
  try(MemoryStore store=new MemoryStore(getContext())){
   SQLiteDatabase db=store.db;store.onCreate(db);db.execSQL("INSERT INTO chapters(url,title,title_en) VALUES('u','Chapter 34','Invalid\nStory')");
   assertEquals(1,Store.repairInvalidTitles(db));assertEquals("Chapter 34",store.savedTitle("u"));
  }
  assertEquals("Chapter 34",TranslationTitles.display("Chapter 34","x".repeat(500)));
  assertTrue(TranslationTitles.valid("Chapter 34","Tony Wants to Learn Magic"));
 }
 private List<String> rows(SQLiteDatabase db,String query){
  ArrayList<String> result=new ArrayList<>();try(Cursor c=db.rawQuery(query,null)){while(c.moveToNext()){StringBuilder row=new StringBuilder();for(int i=0;i<c.getColumnCount();i++){String value=c.isNull(i)?null:c.getString(i);row.append(value==null?-1:value.length()).append(':').append(value).append(';');}result.add(row.toString());}}return result;
 }
 /** Optional real incident fixture, copied explicitly into cache; never opens library.db. */
 public void testIncidentFixtureRecoversTitlesOnly(){
  File file=new File(getContext().getCacheDir(),"title-recovery-fixture.db");if(!file.exists())return;
  try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getAbsolutePath(),null,SQLiteDatabase.OPEN_READWRITE);Store store=new Store(getContext())){
   List<String> chapters=rows(db,"SELECT url,book,title,ord,original,translated,translation_engine,translation_model,translated_at FROM chapters ORDER BY url"),history=rows(db,"SELECT * FROM history ORDER BY url"),books=rows(db,"SELECT * FROM books ORDER BY id"),versions=rows(db,"SELECT * FROM translation_versions ORDER BY id");
   store.onUpgrade(db,6,7);
   assertEquals(chapters,rows(db,"SELECT url,book,title,ord,original,translated,translation_engine,translation_model,translated_at FROM chapters ORDER BY url"));assertEquals(history,rows(db,"SELECT * FROM history ORDER BY url"));assertEquals(books,rows(db,"SELECT * FROM books ORDER BY id"));assertEquals(versions,rows(db,"SELECT * FROM translation_versions ORDER BY id"));
   try(Cursor c=db.rawQuery("SELECT title,title_en FROM chapters WHERE title_en IS NOT NULL",null)){while(c.moveToNext())assertTrue(TranslationTitles.valid(c.getString(0),c.getString(1)));}
   try(Cursor c=db.rawQuery("SELECT count(*) FROM invalid_translation_titles",null)){assertTrue(c.moveToFirst());assertTrue(c.getInt(0)>0);Log.i("LectorRecovery","Recovered titles in incident fixture: "+c.getInt(0));}
  }finally{file.delete();}
 }
}
