package cl.niar.lector;

import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.test.AndroidTestCase;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

public class BookRemovalTest extends AndroidTestCase {
 private static final String BOOK="x123";
 private static final String CHAPTER="https://xszj.org/b/123/c/1";

 private final class MemoryStore extends Store {
  final SQLiteDatabase db=SQLiteDatabase.create(null);
  MemoryStore(){super(BookRemovalTest.this.getContext());onCreate(db);}
  @Override public SQLiteDatabase getReadableDatabase(){return db;}
  @Override public SQLiteDatabase getWritableDatabase(){return db;}
  @Override public synchronized void close(){db.close();super.close();}
  @Override Document fetch(String url){
   return Jsoup.parse("<h1>Book</h1><a href='"+CHAPTER+"'>One</a>",url);
  }
 }

 public void testRemovedBookCanBeRestoredWithDownloadsAndProgress() throws Exception {
  try(MemoryStore store=new MemoryStore()){
   seed(store,BOOK,CHAPTER);
   store.removeBook(BOOK,false);
   assertFalse(store.activeBook(BOOK));
   assertEquals(0,store.refreshCatalog(BOOK));
   assertFalse(store.activeBook(BOOK));
   assertTrue(store.restoreBook(BOOK));
   assertTrue(store.activeBook(BOOK));
   assertEquals("saved translation",value(store,"SELECT translated FROM chapters WHERE url=?",CHAPTER));
   assertEquals(CHAPTER,value(store,"SELECT last FROM books WHERE id=?",BOOK));
   assertEquals("Pausado",value(store,"SELECT status FROM batches WHERE book=?",BOOK));
   assertFalse(store.writeForBatch(BOOK,"running",()->fail("An old download wrote after restore")));
  }
 }

 public void testPermanentRemovalPurgesOnlySelectedBookAndBlocksLateWrites() throws Exception {
  try(MemoryStore store=new MemoryStore()){
   String other="x456",otherChapter="https://xszj.org/b/456/c/1";
   seed(store,BOOK,CHAPTER);
   seed(store,other,otherChapter);
   store.removeBook(BOOK,true);
   assertEquals(0,store.refreshCatalog(BOOK));
   assertFalse(store.restoreBook(BOOK));
   for(String table:new String[]{"books","chapters","history","book_groups","batches",
       "translation_versions","translation_failures","invalid_translation_titles"}){
    assertEquals(table,1,DatabaseUtils.queryNumEntries(store.db,table));
   }
   assertTrue(store.activeBook(other));
   assertEquals("saved translation",value(store,"SELECT translated FROM chapters WHERE url=?",otherChapter));
   assertEquals(1,store.sync(BOOK));
   assertFalse(store.writeForBatch(BOOK,"running",()->fail("An old download wrote after reimport")));
   assertNull(value(store,"SELECT translated FROM chapters WHERE url=?",CHAPTER));
  }
 }

 private void seed(MemoryStore store,String book,String chapter){
  store.db.execSQL("INSERT INTO books(id,title,last) VALUES(?,'Book',?)",new Object[]{book,chapter});
  store.db.execSQL("INSERT INTO chapters(url,book,title,ord,original,translated) VALUES(?,?,'One',0,'original','saved translation')",new Object[]{chapter,book});
  store.db.execSQL("INSERT INTO history(url,book,scroll) VALUES(?,?,12)",new Object[]{chapter,book});
  store.db.execSQL("INSERT INTO book_groups(book,name) VALUES(?,'Group')",new Object[]{book});
  store.db.execSQL("INSERT INTO batches(book,token,status) VALUES(?,'running','En cola')",new Object[]{book});
  store.db.execSQL("INSERT INTO translation_versions(url,translated) VALUES(?,'previous')",new Object[]{chapter});
  store.recordTranslationFailure(chapter,"gemini","model","failure");
  store.db.execSQL("INSERT INTO invalid_translation_titles(url,title_en) VALUES(?,'invalid')",new Object[]{chapter});
 }

 private String value(MemoryStore store,String query,String arg){
  try(var cursor=store.db.rawQuery(query,new String[]{arg})){
   assertTrue(cursor.moveToFirst());
   return cursor.getString(0);
  }
 }
}
