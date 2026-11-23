package cl.niar.lector;

import android.test.InstrumentationTestCase;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import org.json.JSONObject;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

/** Explicit live checks. A real-library repair requires a caller-created cache request. */
public class SourceLiveCheck extends InstrumentationTestCase {
 public void testPublicCatalogSearchAndDownloads()throws Exception{
  var context=getInstrumentation().getTargetContext();
  for(String key:new String[]{"p"})try(SQLiteDatabase db=SQLiteDatabase.create(null);Store store=new Store(context){@Override public SQLiteDatabase getReadableDatabase(){return db;}@Override public SQLiteDatabase getWritableDatabase(){return db;}}){
   store.onCreate(db);String book="p11526";var search=FreeSources.search(store.fetch(FreeSources.searchUrl("中世纪的猎魔人",1)),key,1);assertTrue(search.books().stream().anyMatch(b->b.id().equals(book)));
   var catalog=store.loadCatalog(book);assertEquals("中世纪的猎魔人",catalog.details().title);assertTrue(catalog.chapters().size()>300);assertTrue(catalog.chapters().stream().noneMatch(NovelSources.Chapter::locked));
   var eleven=catalog.chapters().stream().filter(c->NovelSources.chapterNumber(c.title())==11).findFirst().orElseThrow();String text=store.downloadText(eleven.url());assertTrue(text.contains("李昂"));assertTrue(text.contains("安洁莉娜"));assertFalse(text.contains("郭振东"));
   var late=catalog.chapters().stream().filter(c->c.title().contains("三百一十六章")).findFirst().orElseThrow();String finalText=store.downloadText(late.url());assertTrue(finalText.length()>1000);assertFalse(finalText.contains("郭振东"));
   store.sync(book);assertEquals(catalog.chapters().size(),store.chapterCount(book));assertEquals(0,store.refreshCatalog(book));
   android.util.Log.i("SourceLiveCheck",key+": "+catalog.chapters().size()+" chapters, chapter 11 chars "+text.length()+", late chapter chars "+finalText.length());
  }
 }
 public void testApplyRequestedSourceRepair()throws Exception{
  var context=getInstrumentation().getTargetContext();File request=new File(context.getCacheDir(),"source-repair-request.json");if(!request.isFile())return;
  JSONObject params=new JSONObject(new String(Files.readAllBytes(request.toPath()),StandardCharsets.UTF_8));if(!params.optBoolean("apply"))return;
  try(Store store=new Store(context)){
   String book=params.getString("book"),url=params.getString("url");int resume=params.getInt("resume");SourceChanges.Plan plan=null;if(!store.sourceId(book).equals(Store.bookId(url))){plan=SourceChanges.prepare(store,book,url);SourceChanges.apply(store,plan,resume);}
   androidx.work.WorkManager.getInstance(context).cancelUniqueWork(OfflineWorker.name(book));
   String chapterUrl="";try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url,title FROM chapters WHERE book=? ORDER BY ord",new String[]{book})){while(c.moveToNext())if(NovelSources.chapterNumber(c.getString(1))==resume+1){chapterUrl=c.getString(0);break;}}
   assertFalse(chapterUrl.isEmpty());String original=store.download(chapterUrl);
   try(NovelTranslator translator=new NovelTranslator(context,store.bookTitle(book),store.glossary(book),params.optString("engine","mlkit"))){store.saveTranslation(chapterUrl,translator.text(original),null);}
   context.getSharedPreferences("sources",android.content.Context.MODE_PRIVATE).edit().putString("selected","p").commit();
   android.util.Log.i("SourceLiveCheck","Repair applied; next chapter downloaded and translated.");
  }finally{Files.deleteIfExists(request.toPath());}
 }
}
