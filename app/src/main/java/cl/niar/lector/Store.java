package cl.niar.lector;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.jsoup.*;
import org.jsoup.nodes.*;
import java.util.*;

public class Store extends SQLiteOpenHelper {
 public Store(Context c){super(c,"library.db",null,11);}
 public void onCreate(SQLiteDatabase d){createExtras(d);d.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY,title TEXT NOT NULL,last TEXT DEFAULT '',scroll INTEGER DEFAULT 0,title_en TEXT,glossary TEXT DEFAULT '',archived INTEGER NOT NULL DEFAULT 0,source_id TEXT NOT NULL DEFAULT '')"); d.execSQL("CREATE TABLE chapters(url TEXT PRIMARY KEY,book TEXT,title TEXT,ord INTEGER,original TEXT,translated TEXT,title_en TEXT,translation_engine TEXT,translation_model TEXT,translated_at INTEGER DEFAULT 0,source_locked INTEGER NOT NULL DEFAULT 0)");}
 public void onUpgrade(SQLiteDatabase d,int a,int b){
  createExtras(d);
  if(a<2)d.execSQL("ALTER TABLE chapters ADD COLUMN title_en TEXT");
  if(a<3)d.execSQL("ALTER TABLE books ADD COLUMN title_en TEXT");
  if(a<5){
   if(!hasColumn(d,"batches","target"))d.execSQL("ALTER TABLE batches ADD COLUMN target TEXT DEFAULT ''");
   if(!hasColumn(d,"batches","target_model"))d.execSQL("ALTER TABLE batches ADD COLUMN target_model TEXT DEFAULT ''");
   d.execSQL("ALTER TABLE books ADD COLUMN glossary TEXT DEFAULT ''");d.execSQL("ALTER TABLE chapters ADD COLUMN translation_engine TEXT");d.execSQL("ALTER TABLE chapters ADD COLUMN translation_model TEXT");d.execSQL("ALTER TABLE chapters ADD COLUMN translated_at INTEGER DEFAULT 0");d.execSQL("UPDATE chapters SET translation_engine='mlkit',translation_model='zh-en' WHERE translated IS NOT NULL");
  }
  if(a<7&&repairInvalidTitles(d)>0){ContentValues pause=new ContentValues();pause.put("status","Pausado");pause.put("token",UUID.randomUUID().toString());pause.put("error","Títulos recuperados. La cola queda pausada para revisar la lectura.");d.update("batches",pause,"target=?",new String[]{"gemini"});}
  if(a<8&&!hasColumn(d,"batches","start_index"))d.execSQL("ALTER TABLE batches ADD COLUMN start_index INTEGER NOT NULL DEFAULT 0");
  if(a<9&&!hasColumn(d,"batches","chapter_count")){
   d.execSQL("ALTER TABLE batches ADD COLUMN chapter_count INTEGER NOT NULL DEFAULT 100");
   d.execSQL("UPDATE batches SET chapter_count=MAX(1,100-start_index)");
  }
  if(a<10&&b>=10)d.execSQL("ALTER TABLE books ADD COLUMN archived INTEGER NOT NULL DEFAULT 0");
  if(a<11&&b>=11){d.execSQL("ALTER TABLE books ADD COLUMN source_id TEXT NOT NULL DEFAULT ''");d.execSQL("ALTER TABLE chapters ADD COLUMN source_locked INTEGER NOT NULL DEFAULT 0");}
 }
 void createExtras(SQLiteDatabase d){SourceChanges.createTables(d);d.execSQL("CREATE TABLE IF NOT EXISTS invalid_translation_titles(url TEXT PRIMARY KEY,title_en TEXT,restored_title TEXT,quarantined_at INTEGER)");d.execSQL("CREATE TABLE IF NOT EXISTS collections(name TEXT PRIMARY KEY)");d.execSQL("CREATE TABLE IF NOT EXISTS book_groups(book TEXT, name TEXT, PRIMARY KEY(book,name))");d.execSQL("CREATE TABLE IF NOT EXISTS history(url TEXT PRIMARY KEY,book TEXT,scroll INTEGER DEFAULT 0,fraction REAL DEFAULT 0,visited INTEGER)");d.execSQL("CREATE TABLE IF NOT EXISTS batches(book TEXT PRIMARY KEY,token TEXT,status TEXT,error TEXT DEFAULT '',target TEXT DEFAULT '',target_model TEXT DEFAULT '',start_index INTEGER NOT NULL DEFAULT 0,chapter_count INTEGER NOT NULL DEFAULT 100)");d.execSQL("CREATE TABLE IF NOT EXISTS translation_versions(id INTEGER PRIMARY KEY AUTOINCREMENT,url TEXT,translated TEXT,title_en TEXT,engine TEXT,model TEXT,saved_at INTEGER)");d.execSQL("CREATE TABLE IF NOT EXISTS translation_failures(url TEXT PRIMARY KEY,engine TEXT,model TEXT,error TEXT,updated_at INTEGER)");}
 static int repairInvalidTitles(SQLiteDatabase db){
  ArrayList<String[]> invalid=new ArrayList<>();
  try(Cursor c=db.rawQuery("SELECT url,title,title_en FROM chapters WHERE title_en IS NOT NULL",null)){while(c.moveToNext())if(!TranslationTitles.valid(c.getString(1),c.getString(2)))invalid.add(new String[]{c.getString(0),c.getString(1),c.getString(2)});}
  for(String[] item:invalid){
   String restored=item[1];
   try(Cursor c=db.rawQuery("SELECT title_en FROM translation_versions WHERE url=? ORDER BY id DESC",new String[]{item[0]})){while(c.moveToNext())if(TranslationTitles.valid(item[1],c.getString(0))){restored=c.getString(0);break;}}
   ContentValues archive=new ContentValues();archive.put("url",item[0]);archive.put("title_en",item[2]);archive.put("restored_title",restored);archive.put("quarantined_at",System.currentTimeMillis());db.insertWithOnConflict("invalid_translation_titles",null,archive,SQLiteDatabase.CONFLICT_IGNORE);
   ContentValues values=new ContentValues();values.put("title_en",restored);db.update("chapters",values,"url=?",new String[]{item[0]});
  }
  return invalid.size();
 }
 String savedTitle(String url){try(Cursor c=getReadableDatabase().rawQuery("SELECT title,title_en FROM chapters WHERE url=?",new String[]{url})){return c.moveToFirst()&&TranslationTitles.valid(c.getString(0),c.getString(1))?c.getString(1):null;}}
 void removeBook(String id,boolean deleteDownloads){
  SQLiteDatabase db=getWritableDatabase();
  String[] args={id};
  db.beginTransaction();
  try{
   if(deleteDownloads){
    SourceChanges.deleteBackups(db,id);
    for(String table:new String[]{"translation_versions","translation_failures","invalid_translation_titles"}){
     db.delete(table,"url IN (SELECT url FROM chapters WHERE book=?)",args);
    }
    for(String table:new String[]{"chapters","history","book_groups","batches"}){
     db.delete(table,"book=?",args);
    }
    db.delete("books","id=?",args);
   }else{
    ContentValues hidden=new ContentValues();
    hidden.put("archived",1);
    db.update("books",hidden,"id=?",args);
    ContentValues paused=new ContentValues();
    paused.put("status","Pausado");
    paused.put("token",UUID.randomUUID().toString());
    db.update("batches",paused,"book=?",args);
   }
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 boolean restoreBook(String id){
  ContentValues visible=new ContentValues();
  visible.put("archived",0);
  return getWritableDatabase().update("books",visible,"id=? AND archived=1",new String[]{id})>0;
 }
 boolean activeBook(String id){
  try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM books WHERE id=? AND archived=0",new String[]{id})){
   return c.moveToFirst();
  }
 }
 boolean currentBatch(String book,String token){
  try(Cursor c=getReadableDatabase().rawQuery(
    "SELECT 1 FROM batches b JOIN books ON books.id=b.book WHERE b.book=? AND b.token=? AND b.status<>'Pausado' AND books.archived=0",
    new String[]{book,token})){
   return c.moveToFirst();
  }
 }
 boolean writeForBatch(String book,String token,Runnable write){
  SQLiteDatabase db=getWritableDatabase();
  db.beginTransaction();
  try{
   if(!currentBatch(book,token))return false;
   write.run();
   db.setTransactionSuccessful();
   return true;
  }finally{db.endTransaction();}
 }
 static boolean hasColumn(SQLiteDatabase db,String table,String name){try(Cursor c=db.rawQuery("PRAGMA table_info("+table+")",null)){while(c.moveToNext())if(name.equals(c.getString(1)))return true;}return false;}
 void recordTranslationFailure(String url,String engine,String model,String error){ContentValues values=new ContentValues();values.put("url",url);values.put("engine",engine);values.put("model",model);values.put("error",error);values.put("updated_at",System.currentTimeMillis());getWritableDatabase().insertWithOnConflict("translation_failures",null,values,SQLiteDatabase.CONFLICT_REPLACE);}
 String batchIssues(String book){
  ArrayList<String> issues=new ArrayList<>();
  int start=batchStart(book);try(Cursor c=getReadableDatabase().rawQuery("SELECT c.ord,f.error FROM (SELECT url,ord FROM chapters WHERE book=? ORDER BY ord LIMIT ? OFFSET ?) c JOIN translation_failures f ON f.url=c.url JOIN batches b ON b.book=? AND (b.target='' OR (b.target=f.engine AND b.target_model=f.model)) ORDER BY c.ord",new String[]{book,String.valueOf(batchCount(book)),String.valueOf(start),book})){while(c.moveToNext())issues.add("Cap. "+(c.getInt(0)+1)+": "+c.getString(1));}
  return String.join("\n",issues);
 }
 int[] batchProgress(String book){
  String target="",model="";int start=batchStart(book);try(Cursor c=getReadableDatabase().rawQuery("SELECT target,target_model FROM batches WHERE book=?",new String[]{book})){if(c.moveToFirst()){target=c.getString(0);model=c.getString(1);}}
  try(Cursor c=getReadableDatabase().rawQuery("SELECT count(*),sum(translated IS NOT NULL AND (?='' OR (translation_engine=? AND translation_model=?))) FROM (SELECT translated,translation_engine,translation_model FROM chapters WHERE book=? ORDER BY ord LIMIT ? OFFSET ?)",new String[]{target,target,model,book,String.valueOf(batchCount(book)),String.valueOf(start)})){c.moveToFirst();return new int[]{c.getInt(0),c.getInt(1)};}
 }
 int batchStart(String book){try(Cursor c=getReadableDatabase().rawQuery("SELECT start_index FROM batches WHERE book=?",new String[]{book})){return c.moveToFirst()?Math.max(0,c.getInt(0)):0;}}
 int chapterCount(String book){try(Cursor c=getReadableDatabase().rawQuery("SELECT count(*) FROM chapters WHERE book=?",new String[]{book})){c.moveToFirst();return c.getInt(0);}}
 // Position after the last chapter with an offline English translation, in catalog order.
 int nextDownloadIndex(String book){
  try(Cursor c=getReadableDatabase().rawQuery("SELECT translated FROM chapters WHERE book=? ORDER BY ord, rowid",new String[]{book})){
   int index=0,next=0;while(c.moveToNext()){index++;if(!c.isNull(0))next=index;}return next;
  }
 }
 int missingBeforeDownloadIndex(String book,int next){
  try(Cursor c=getReadableDatabase().rawQuery("SELECT count(*) FROM (SELECT translated FROM chapters WHERE book=? ORDER BY ord, rowid LIMIT ?) WHERE translated IS NULL",new String[]{book,String.valueOf(next)})){c.moveToFirst();return c.getInt(0);}
 }
 boolean hasBatch(String book){try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM batches WHERE book=?",new String[]{book})){return c.moveToFirst();}}
 int batchCount(String book){try(Cursor c=getReadableDatabase().rawQuery("SELECT chapter_count FROM batches WHERE book=?",new String[]{book})){return c.moveToFirst()?Math.max(1,c.getInt(0)):Math.min(100,chapterCount(book));}}
 void validateBatchRange(String book,int start,int count){
  int total=chapterCount(book);
  if(start<0||start>=total)throw new IllegalArgumentException("Elige un capítulo inicial entre 1 y "+total+".");
  if(count<1||count>total-start)throw new IllegalArgumentException("Indica una cantidad entre 1 y "+(total-start)+" capítulos.");
 }
 String bookTitle(String id){try(Cursor c=getReadableDatabase().rawQuery("SELECT title FROM books WHERE id=?",new String[]{id})){return c.moveToFirst()?c.getString(0):"";}}
 String glossary(String id){try(Cursor c=getReadableDatabase().rawQuery("SELECT glossary FROM books WHERE id=?",new String[]{id})){return c.moveToFirst()&&!c.isNull(0)?c.getString(0):"";}}
 String translationLabel(String url){try(Cursor c=getReadableDatabase().rawQuery("SELECT translation_engine,translation_model FROM chapters WHERE url=?",new String[]{url})){return c.moveToFirst()&&!c.isNull(0)?NovelTranslator.label(c.getString(0))+("gemini".equals(c.getString(0))?" · "+c.getString(1):""):"Google local · traducción anterior";}}
 void saveTranslation(String url,NovelTranslator.Result result,String titleEn){
  if(result.text==null||result.text.isBlank())throw new IllegalArgumentException("No se guardará una traducción vacía.");
  SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
   try(Cursor c=db.rawQuery("SELECT translated,title_en,translation_engine,translation_model,title FROM chapters WHERE url=?",new String[]{url})){
    if(!c.moveToFirst())throw new IllegalArgumentException("Capítulo no encontrado");
    if(titleEn!=null)titleEn=TranslationTitles.require(c.getString(4),titleEn);
    if(!c.isNull(0)&&!c.getString(0).equals(result.text)){ContentValues old=new ContentValues();old.put("url",url);old.put("translated",c.getString(0));old.put("title_en",c.getString(1));old.put("engine",c.isNull(2)?"mlkit":c.getString(2));old.put("model",c.getString(3));old.put("saved_at",System.currentTimeMillis());db.insertOrThrow("translation_versions",null,old);}
   }
   ContentValues values=new ContentValues();values.put("translated",result.text);if(titleEn!=null)values.put("title_en",titleEn);values.put("translation_engine",result.engine);values.put("translation_model",result.model);values.put("translated_at",System.currentTimeMillis());db.update("chapters",values,"url=?",new String[]{url});db.delete("translation_failures","url=? AND engine=? AND model=?",new String[]{url,result.engine,result.model});db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 public static String bookId(String u){
  if(u==null)throw new IllegalArgumentException("Pega un enlace de libro de xszj.org, piaotia.com o 69shuba.");
  String free=NovelSources.freeBookId(u);if(free!=null)return free;
  java.util.regex.Matcher x=java.util.regex.Pattern.compile("^https://xszj\\.org/b/(\\d+)/?$").matcher(u.trim());if(x.matches())return "x"+x.group(1);
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("^https://(?:www\\.)?69shuba\\.com/book/(\\d+)(?:/|\\.htm)?(?:\\?.*)?$").matcher(u.trim());
  if(!m.matches())throw new IllegalArgumentException("Usa un enlace de libro de xszj.org, piaotia.com o 69shuba.");return m.group(1);
 }
 String sourceId(String book){try(Cursor c=getReadableDatabase().rawQuery("SELECT source_id FROM books WHERE id=?",new String[]{book})){return c.moveToFirst()&&!c.getString(0).isBlank()?c.getString(0):book;}}
 String sourceLabel(String book){return NovelSources.label(sourceId(book));}
 public int sync(String id)throws Exception{return sync(id,true);}
 int refreshCatalog(String id)throws Exception{return sync(id,false);}
 NovelSources.Catalog loadCatalog(String source)throws Exception{
  String base=NovelSources.bookUrl(source);
  if(NovelSources.freeSource(source))return FreeSources.catalog(this,source);
  Document doc=fetch(base);BookDetails details=BookDetails.parse(doc);
  LinkedHashMap<String,String> links=new LinkedHashMap<>();
  if(source.startsWith("x")){
   if(details.title.isBlank())throw new Exception("No se pudo leer la ficha en xszj.org.");
   String number=source.substring(1),firstUrl=base+"/cs/1";Document first=fetch(firstUrl);
   Set<String> pages=BookDetails.catalogPages(first,number);if(pages.size()>50)throw new Exception("El catálogo tiene demasiadas páginas para verificarlo completo.");
   for(String page:pages){LinkedHashMap<String,String> part=new LinkedHashMap<>();BookDetails.addChapterLinks(page.equals(firstUrl)?first:fetch(page),number,part);if(part.isEmpty())throw new Exception("No se pudo leer una página del catálogo de xszj.org.");part.forEach(links::putIfAbsent);}
  }else{
   String title=doc.select(".catalog h1").text().replace("最新章节","").trim();if(title.isEmpty())title=doc.title().split("[-_,，]")[0];
   details=new BookDetails(title,details.author,details.status,details.updated,details.latest,details.description);
   ArrayList<Element> elements=new ArrayList<>(doc.select("a[href*=/txt/"+source+"/]"));elements.sort(Comparator.comparingLong(e->chapterNumber(e.absUrl("href"))));
   for(Element e:elements){String url=e.absUrl("href");if(url.matches("https://www\\.69shuba\\.com/txt/"+source+"/\\d+/?"))links.putIfAbsent(url,e.text());}
  }
  if(links.isEmpty())throw new Exception("No se encontró el catálogo. El sitio puede requerir verificación o haber cambiado.");
  ArrayList<NovelSources.Chapter> chapters=new ArrayList<>();links.forEach((url,title)->chapters.add(new NovelSources.Chapter(url,title,false)));
  return new NovelSources.Catalog(source,details,List.copyOf(chapters));
 }
 private int sync(String id,boolean allowAdd)throws Exception{
  String provider=sourceId(id);NovelSources.Catalog catalog=loadCatalog(provider);SQLiteDatabase db=getWritableDatabase();db.beginTransaction();int added=0;
  try{
   if(!provider.equals(sourceId(id))||!prepareBook(db,id,catalog.details().title,allowAdd))return 0;
   int order=0;
   for(NovelSources.Chapter chapter:catalog.chapters()){
    ContentValues values=new ContentValues();values.put("url",chapter.url());values.put("book",id);values.put("title",chapter.title());values.put("ord",order++);values.put("source_locked",chapter.locked()?1:0);
    try(Cursor c=db.rawQuery("SELECT book FROM chapters WHERE url=?",new String[]{chapter.url()})){if(c.moveToFirst()&&!id.equals(c.getString(0)))throw new Exception("Este catálogo ya está asociado a otro libro de tu biblioteca.");}
    if(db.insertWithOnConflict("chapters",null,values,SQLiteDatabase.CONFLICT_IGNORE)!=-1)added++;
    else{ContentValues lock=new ContentValues();lock.put("source_locked",chapter.locked()?1:0);db.update("chapters",lock,"url=? AND book=?",new String[]{chapter.url(),id});}
   }
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}return added;
 }
 private boolean prepareBook(SQLiteDatabase db,String id,String title,boolean allowAdd){
  if(!allowAdd)return activeBook(id);ContentValues book=new ContentValues();book.put("id",id);book.put("title",title);db.insertWithOnConflict("books",null,book,SQLiteDatabase.CONFLICT_IGNORE);restoreBook(id);return true;
 }
 static long chapterNumber(String u){java.util.regex.Matcher m=java.util.regex.Pattern.compile("/(\\d+)/?$").matcher(u);return m.find()?Long.parseLong(m.group(1)):0;}
 public String download(String url) throws Exception {
  String text=downloadText(url);
  save(url,text);
  return text;
 }
 String downloadText(String url) throws Exception {if(NovelSources.freeChapterIds(url)!=null)return FreeSources.download(this,url);if(url.matches("https://xszj\\.org/b/\\d+/c/\\d+"))return downloadX(url);if(!url.matches("https://www\\.69shuba\\.com/txt/\\d+/\\d+/?"))throw new Exception("Enlace no permitido"); Document d=fetch(url); Element body=d.selectFirst(".txtnav, #content, .content");if(body==null)throw new Exception("No se encontró el texto del capítulo."); body.select("script,style,ins,iframe,.bottom-ad,.txtinfo").remove();body.select("br").after("\n");body.select("p").before("\n\n");String t=body.wholeText().replace(' ',' ').trim();if(t.length()<100)throw new Exception("El capítulo está vacío o bloqueado.");return t;}
 Document fetch(String url)throws Exception{
  String agent="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36";
  if(!NovelSources.piaotiaHost(java.net.URI.create(url).getHost()))return Jsoup.connect(url).userAgent(agent).timeout(20000).get();
  // The search redirects to an HTTP book URL even though the same page supports HTTPS.
  // Upgrade that declared URL before making a request; cleartext stays disabled app-wide.
  for(int attempt=0;attempt<5;attempt++){
   java.net.URI address=java.net.URI.create(url);if(!"https".equals(address.getScheme())||!NovelSources.piaotiaHost(address.getHost()))throw new Exception("Redirección de Piaotia no permitida.");
   org.jsoup.Connection.Response response=Jsoup.connect(url).userAgent(agent).timeout(20000).followRedirects(false).execute();
   if(response.statusCode()<300||response.statusCode()>=400)return response.parse();
   String location=response.header("Location");if(location==null)throw new Exception("La fuente devolvió una redirección vacía.");
   java.net.URI next=address.resolve(location);if(!NovelSources.piaotiaHost(next.getHost())||next.getUserInfo()!=null||next.getPort()!=-1)throw new Exception("Redirección de Piaotia no permitida.");
   url=("http".equals(next.getScheme())?"https"+next.toString().substring(4):next.toString());
  }throw new Exception("Demasiadas redirecciones de la fuente.");
 }
 void save(String url,String t){ContentValues v=new ContentValues();v.put("original",t);getWritableDatabase().update("chapters",v,"url=?",new String[]{url});}
 String downloadX(String url)throws Exception{StringBuilder result=new StringBuilder();String next=url;java.util.HashSet<String> seen=new java.util.HashSet<>();while(next!=null){if(!seen.add(next)||seen.size()>20)throw new Exception("Paginación inesperada; capítulo no guardado.");Document d=fetch(next);Element body=d.selectFirst("#booktxt");if(body==null)throw new Exception("No se encontró el texto de una página.");body.select("script,style,ins,iframe").remove();body.select("br").after("\n");body.select("p").before("\n\n");String t=body.wholeText().replace(' ',' ').trim();if(t.length()<100)throw new Exception("Página vacía; capítulo no guardado.");result.append(t).append("\n\n");next=null;for(Element a:d.select("a[href]")){if(a.text().contains("下一页")){String u=a.absUrl("href");if(u.matches(java.util.regex.Pattern.quote(url)+"\\?page=\\d+")){next=u;break;}}}}return result.toString().trim();}
}
