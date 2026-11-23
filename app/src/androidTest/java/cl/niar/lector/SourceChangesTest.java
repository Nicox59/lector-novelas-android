package cl.niar.lector;

import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.test.AndroidTestCase;
import java.util.*;

public class SourceChangesTest extends AndroidTestCase {
 private static final String OLD="https://xszj.org/b/123/c/1",BAD="https://xszj.org/b/123/c/2",NEW="https://www.piaotia.com/html/0/456/1.html",NEXT="https://www.piaotia.com/html/0/456/2.html";
 private final class MemoryStore extends Store {
  final SQLiteDatabase db=SQLiteDatabase.create(null);NovelSources.Catalog catalog;
  MemoryStore(){super(SourceChangesTest.this.getContext());onCreate(db);catalog=new NovelSources.Catalog("p456",new BookDetails("故事","Writer","","","",""),List.of(new NovelSources.Chapter(NEW,"第一章开始",false),new NovelSources.Chapter(NEXT,"第二章母亲",false)));}
  @Override public SQLiteDatabase getReadableDatabase(){return db;}@Override public SQLiteDatabase getWritableDatabase(){return db;}
  @Override NovelSources.Catalog loadCatalog(String source){return catalog;}
  @Override public synchronized void close(){db.close();super.close();}
 }
 private void seed(MemoryStore s){
  s.db.execSQL("INSERT INTO books(id,title,last,scroll,title_en,glossary) VALUES('x123','故事',?,42,'Story','Names')",new Object[]{OLD});
  s.db.execSQL("INSERT INTO chapters(url,book,title,ord,original,translated,title_en,translation_engine) VALUES(?,'x123','第1章 开始',0,'original','saved English','Chapter 1 Start','gemini')",new Object[]{OLD});
  s.db.execSQL("INSERT INTO chapters(url,book,title,ord,original,translated) VALUES(?,'x123','第2章错误的故事',1,'wrong original','wrong translation')",new Object[]{BAD});
  s.db.execSQL("INSERT INTO history(url,book,scroll,fraction,visited) VALUES(?,'x123',42,0.5,100)",new Object[]{OLD});
  s.db.execSQL("INSERT INTO translation_versions(url,translated,engine) VALUES(?,'older English','mlkit')",new Object[]{OLD});
  s.db.execSQL("INSERT INTO batches(book,token,status) VALUES('x123','stale','En cola')");
  s.db.execSQL("INSERT INTO book_groups(book,name) VALUES('x123','Favorites')");
  s.db.execSQL("INSERT INTO books(id,title) VALUES('x999','Other')");s.db.execSQL("INSERT INTO chapters(url,book,title,ord,original) VALUES('other','x999','Other',0,'unchanged')");
 }
 public void testSwitchPreservesMatchingDownloadsAndHistoryAndCanRestore()throws Exception{
  try(MemoryStore s=new MemoryStore()){
   seed(s);var plan=SourceChanges.prepare(s,"x123","https://www.piaotia.com/bookinfo/0/456.html");assertEquals(1,plan.matches());assertEquals(1,plan.saved());SourceChanges.apply(s,plan,1);
   assertEquals("p456",s.sourceId("x123"));assertEquals(NEW,value(s,"SELECT last FROM books WHERE id='x123'"));assertEquals("saved English",value(s,"SELECT translated FROM chapters WHERE url='"+NEW+"'"));assertNull(value(s,"SELECT translated FROM chapters WHERE url='"+NEXT+"'"));
   assertEquals("42",value(s,"SELECT scroll FROM history WHERE url='"+NEW+"'"));assertEquals("older English",value(s,"SELECT translated FROM translation_versions WHERE url='"+NEW+"'"));assertFalse(s.currentBatch("x123","stale"));
   assertEquals("unchanged",value(s,"SELECT original FROM chapters WHERE url='other'"));assertEquals("Favorites",value(s,"SELECT name FROM book_groups WHERE book='x123'"));
   String backup=value(s,"SELECT id FROM source_backups WHERE book='x123'");SourceChanges.restore(s,"x123",backup);
   assertEquals("x123",s.sourceId("x123"));assertEquals("wrong translation",value(s,"SELECT translated FROM chapters WHERE url='"+BAD+"'"));assertEquals(OLD,value(s,"SELECT last FROM books WHERE id='x123'"));assertFalse(s.currentBatch("x123","stale"));assertEquals(2,DatabaseUtils.queryNumEntries(s.db,"source_backups"));
  }
 }
 public void testFailedSwitchRollsBackAndDoesNotOverwriteAnotherBook()throws Exception{
  try(MemoryStore s=new MemoryStore()){
   seed(s);s.db.execSQL("INSERT INTO chapters(url,book,title,ord) VALUES(?,'x999','Already imported',1)",new Object[]{NEW});var plan=SourceChanges.prepare(s,"x123","https://www.piaotia.com/bookinfo/0/456.html");
   try{SourceChanges.apply(s,plan,1);fail("Overwrote another book");}catch(android.database.sqlite.SQLiteConstraintException expected){}
   assertEquals("x123",s.sourceId("x123"));assertEquals("saved English",value(s,"SELECT translated FROM chapters WHERE url='"+OLD+"'"));assertEquals(0,DatabaseUtils.queryNumEntries(s.db,"source_backups"));assertTrue(s.currentBatch("x123","stale"));
  }
 }
 public void testRejectsOtherTitleInvalidResumeAndStaleReview()throws Exception{
  try(MemoryStore s=new MemoryStore()){
   seed(s);var good=s.catalog;s.catalog=new NovelSources.Catalog("p456",new BookDetails("Wrong book","","","","",""),good.chapters());
   try{SourceChanges.prepare(s,"x123","https://www.piaotia.com/bookinfo/0/456.html");fail();}catch(Exception expected){assertTrue(expected.getMessage().contains("título"));}
   s.catalog=good;var plan=SourceChanges.prepare(s,"x123","https://www.piaotia.com/bookinfo/0/456.html");
   try{SourceChanges.apply(s,plan,99);fail();}catch(Exception expected){assertTrue(expected.getMessage().contains("no existe"));}
   SourceChanges.apply(s,plan,1);try{SourceChanges.apply(s,plan,1);fail();}catch(Exception expected){assertTrue(expected.getMessage().contains("cambió"));}
  }
 }
 public void testCatalogRefreshUsesSelectedSourceAndDeletionPurgesBackups()throws Exception{
  try(MemoryStore s=new MemoryStore()){
   seed(s);var plan=SourceChanges.prepare(s,"x123","https://www.piaotia.com/bookinfo/0/456.html");SourceChanges.apply(s,plan,1);assertEquals(0,s.refreshCatalog("x123"));assertEquals(2,s.chapterCount("x123"));
   s.removeBook("x123",true);assertEquals(0,DatabaseUtils.queryNumEntries(s.db,"source_backups"));assertEquals("unchanged",value(s,"SELECT original FROM chapters WHERE url='other'"));
  }
 }
 public void testVersionTenMigrationPreservesLibrary()throws Exception{
  try(MemoryStore s=new MemoryStore()){
   s.db.execSQL("DROP TABLE books");s.db.execSQL("DROP TABLE chapters");s.db.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY,title TEXT,last TEXT,scroll INTEGER,title_en TEXT,glossary TEXT,archived INTEGER DEFAULT 0)");s.db.execSQL("CREATE TABLE chapters(url TEXT PRIMARY KEY,book TEXT,title TEXT,ord INTEGER,original TEXT,translated TEXT,title_en TEXT,translation_engine TEXT,translation_model TEXT,translated_at INTEGER)");s.db.execSQL("INSERT INTO books(id,title,last) VALUES('x123','故事',?)",new Object[]{OLD});s.db.execSQL("INSERT INTO chapters(url,book,title,original) VALUES(?,'x123','第1章 开始','original')",new Object[]{OLD});s.onUpgrade(s.db,10,11);
   assertEquals("x123",s.sourceId("x123"));assertEquals("original",value(s,"SELECT original FROM chapters"));assertEquals("0",value(s,"SELECT source_locked FROM chapters"));assertEquals(OLD,value(s,"SELECT last FROM books"));
  }
 }
 private String value(MemoryStore s,String sql){try(Cursor c=s.db.rawQuery(sql,null)){assertTrue(sql,c.moveToFirst());return c.getString(0);}}
}
