package cl.niar.lector;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.jsoup.*;
import org.jsoup.nodes.*;
import java.util.*;

public class Store extends SQLiteOpenHelper {
 public Store(Context c){super(c,"library.db",null,4);}
 public void onCreate(SQLiteDatabase d){createExtras(d);d.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY,title TEXT NOT NULL,last TEXT DEFAULT '',scroll INTEGER DEFAULT 0,title_en TEXT)"); d.execSQL("CREATE TABLE chapters(url TEXT PRIMARY KEY,book TEXT,title TEXT,ord INTEGER,original TEXT,translated TEXT,title_en TEXT)");}
 public void onUpgrade(SQLiteDatabase d,int a,int b){if(a<4)createExtras(d);if(a<2)d.execSQL("ALTER TABLE chapters ADD COLUMN title_en TEXT");if(a<3)d.execSQL("ALTER TABLE books ADD COLUMN title_en TEXT");}
 void createExtras(SQLiteDatabase d){d.execSQL("CREATE TABLE IF NOT EXISTS collections(name TEXT PRIMARY KEY)");d.execSQL("CREATE TABLE IF NOT EXISTS book_groups(book TEXT, name TEXT, PRIMARY KEY(book,name))");d.execSQL("CREATE TABLE IF NOT EXISTS history(url TEXT PRIMARY KEY,book TEXT,scroll INTEGER DEFAULT 0,fraction REAL DEFAULT 0,visited INTEGER)");d.execSQL("CREATE TABLE IF NOT EXISTS batches(book TEXT PRIMARY KEY,token TEXT,status TEXT,error TEXT DEFAULT '')");}
 public static String bookId(String u){java.util.regex.Matcher x=java.util.regex.Pattern.compile("^https://xszj\\.org/b/(\\d+)/?$").matcher(u.trim());if(x.matches())return "x"+x.group(1);java.util.regex.Matcher m=java.util.regex.Pattern.compile("^https://(?:www\\.)?69shuba\\.com/book/(\\d+)(?:/|\\.htm)?(?:\\?.*)?$").matcher(u.trim()); if(!m.matches()) throw new IllegalArgumentException("Usa un enlace de libro de 69shuba o xszj.org."); return m.group(1);}
 public int sync(String id) throws Exception {
  if(id.startsWith("x"))return syncX(id);
  Document doc=Jsoup.connect("https://www.69shuba.com/book/"+id+"/").userAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36").timeout(20000).get();
  String title=doc.select(".catalog h1").text().replace("最新章节","").trim(); if(title.isEmpty()) title=doc.title().split("[-_,，]")[0];
  ArrayList<Element> links=new ArrayList<>(doc.select(".catalog a[href*=/txt/"+id+"/], a[href*=/txt/"+id+"/]") );
  if(links.isEmpty()) throw new Exception("No se encontró el catálogo. El sitio puede requerir verificación o haber cambiado.");
  // The source can return ascending or descending order; chapter identifiers increase chronologically.
  links.sort(Comparator.comparingLong(e -> chapterNumber(e.absUrl("href"))));
  SQLiteDatabase d=getWritableDatabase(); d.beginTransaction(); int added=0;
  try {ContentValues b=new ContentValues(); b.put("id",id); b.put("title",title); d.insertWithOnConflict("books",null,b,SQLiteDatabase.CONFLICT_IGNORE); int n=0;
   for(Element e:links){String url=e.absUrl("href"); if(!url.matches("https://www\\.69shuba\\.com/txt/"+id+"/\\d+/?")) continue; ContentValues v=new ContentValues();v.put("url",url);v.put("book",id);v.put("title",e.text());v.put("ord",n++); if(d.insertWithOnConflict("chapters",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1) added++;} if(n==0)throw new Exception("No hay enlaces de capítulos válidos."); d.setTransactionSuccessful();
  } finally {d.endTransaction();} return added;
 }
 static long chapterNumber(String u){java.util.regex.Matcher m=java.util.regex.Pattern.compile("/(\\d+)/?$").matcher(u);return m.find()?Long.parseLong(m.group(1)):0;}
 public String download(String url) throws Exception {if(url.matches("https://xszj\\.org/b/\\d+/c/\\d+"))return downloadX(url);if(!url.matches("https://www\\.69shuba\\.com/txt/\\d+/\\d+/?"))throw new Exception("Enlace no permitido"); Document d=fetch(url); Element body=d.selectFirst(".txtnav, #content, .content");if(body==null)throw new Exception("No se encontró el texto del capítulo."); body.select("script,style,ins,iframe,.bottom-ad,.txtinfo").remove();body.select("br").after("\n");body.select("p").before("\n\n");String t=body.wholeText().replace(' ',' ').trim();if(t.length()<100)throw new Exception("El capítulo está vacío o bloqueado.");save(url,t);return t;}
 Document fetch(String url)throws Exception{return Jsoup.connect(url).userAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36").timeout(20000).get();}
 void save(String url,String t){ContentValues v=new ContentValues();v.put("original",t);getWritableDatabase().update("chapters",v,"url=?",new String[]{url});}
 int syncX(String id)throws Exception{String num=id.substring(1),base="https://xszj.org/b/"+num;Document info=fetch(base);String title=info.select("h1").first().text();Document first=fetch(base+"/cs/1");java.util.LinkedHashSet<String> pages=new java.util.LinkedHashSet<>();pages.add(base+"/cs/1");for(Element o:first.select("option[value]")){String u=o.absUrl("value");if(u.matches(base+"/cs/\\d+"))pages.add(u);}java.util.LinkedHashMap<String,String> chapters=new java.util.LinkedHashMap<>();for(String page:pages){Document d=page.endsWith("/cs/1")?first:fetch(page);for(Element a:d.select("a[rel=chapter]")){String u=a.absUrl("href");if(u.matches(base+"/c/\\d+"))chapters.put(u,a.text());}}if(chapters.isEmpty())throw new Exception("No se encontraron capítulos en la fuente.");SQLiteDatabase db=getWritableDatabase();db.beginTransaction();int added=0;try{ContentValues b=new ContentValues();b.put("id",id);b.put("title",title);db.insertWithOnConflict("books",null,b,SQLiteDatabase.CONFLICT_IGNORE);int n=0;for(java.util.Map.Entry<String,String> e:chapters.entrySet()){ContentValues v=new ContentValues();v.put("url",e.getKey());v.put("book",id);v.put("title",e.getValue());v.put("ord",n++);if(db.insertWithOnConflict("chapters",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1)added++;}db.setTransactionSuccessful();}finally{db.endTransaction();}return added;}
 String downloadX(String url)throws Exception{StringBuilder result=new StringBuilder();String next=url;java.util.HashSet<String> seen=new java.util.HashSet<>();while(next!=null){if(!seen.add(next)||seen.size()>20)throw new Exception("Paginación inesperada; capítulo no guardado.");Document d=fetch(next);Element body=d.selectFirst("#booktxt");if(body==null)throw new Exception("No se encontró el texto de una página.");body.select("script,style,ins,iframe").remove();body.select("br").after("\n");body.select("p").before("\n\n");String t=body.wholeText().replace(' ',' ').trim();if(t.length()<100)throw new Exception("Página vacía; capítulo no guardado.");result.append(t).append("\n\n");next=null;for(Element a:d.select("a[href]")){if(a.text().contains("下一页")){String u=a.absUrl("href");if(u.matches(java.util.regex.Pattern.quote(url)+"\\?page=\\d+")){next=u;break;}}}}String text=result.toString().trim();save(url,text);return text;}
}
