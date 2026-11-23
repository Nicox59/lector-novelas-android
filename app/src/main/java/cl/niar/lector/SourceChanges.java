package cl.niar.lector;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.util.*;

/** Source replacement is atomic, and each prior edition remains restorable locally. */
final class SourceChanges {
 private static final String[] TABLES={"chapters","history","translation_versions","translation_failures","invalid_translation_titles","batches"};
 record Plan(String book,String previous,NovelSources.Catalog catalog,int matches,int saved,int visited,String lastTitle) {}
 static void createTables(SQLiteDatabase db){db.execSQL("CREATE TABLE IF NOT EXISTS source_backups(id TEXT PRIMARY KEY,book TEXT NOT NULL,source_id TEXT NOT NULL,created_at INTEGER NOT NULL,data TEXT NOT NULL)");}
 static void deleteBackups(SQLiteDatabase db,String book){db.delete("source_backups","book=?",new String[]{book});}
 static Map<String,String> uniqueKeys(List<NovelSources.Chapter> chapters){
  Map<String,String> result=new HashMap<>();Set<String> duplicates=new HashSet<>();
  for(var c:chapters){String key=NovelSources.chapterKey(c.title());if(key.isEmpty())continue;if(result.putIfAbsent(key,c.url())!=null)duplicates.add(key);}
  duplicates.forEach(result::remove);return result;
 }
 static Map<String,String> matches(Store store,String book,NovelSources.Catalog catalog){
  List<NovelSources.Chapter> old=new ArrayList<>();try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url,title FROM chapters WHERE book=? ORDER BY ord",new String[]{book})){while(c.moveToNext())old.add(new NovelSources.Chapter(c.getString(0),c.getString(1),false));}
  Map<String,String> target=uniqueKeys(catalog.chapters()),source=uniqueKeys(old),result=new HashMap<>();
  source.forEach((key,url)->{if(target.containsKey(key))result.put(url,target.get(key));});return result;
 }
 static Plan prepare(Store store,String book,String url)throws Exception{
  String target=Store.bookId(url),previous=store.sourceId(book);if(previous.equals(target))throw new Exception("Este libro ya usa esa fuente.");
  if(!store.activeBook(book))throw new Exception("El libro ya no está en la biblioteca.");
  NovelSources.Catalog catalog=store.loadCatalog(target);
  if(!NovelSources.normalized(store.bookTitle(book)).equals(NovelSources.normalized(catalog.details().title)))throw new Exception("El título original de la nueva edición no coincide con este libro. Revisa el enlace.");
  Map<String,String> map=matches(store,book,catalog);int saved=0,visited=0;String lastTitle="";
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url,translated,title FROM chapters WHERE book=?",new String[]{book})){while(c.moveToNext()){if(map.containsKey(c.getString(0))&&!c.isNull(1))saved++;}}
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url FROM history WHERE book=?",new String[]{book})){while(c.moveToNext())if(map.containsKey(c.getString(0)))visited++;}
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT c.title FROM books b JOIN chapters c ON c.url=b.last WHERE b.id=?",new String[]{book})){if(c.moveToFirst())lastTitle=c.getString(0);}
  // Exact original titles avoid silently merging unrelated editions or a corrupted catalog.
  if(map.isEmpty())throw new Exception("No hay capítulos con número y título coincidentes. No se puede conservar el avance con seguridad.");
  return new Plan(book,previous,catalog,map.size(),saved,visited,lastTitle);
 }
 static void apply(Store store,Plan plan,int resumeNumber)throws Exception{
  SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();
  try{
   if(!store.activeBook(plan.book)||!plan.previous.equals(store.sourceId(plan.book)))throw new Exception("La fuente cambió desde la revisión. Vuelve a comprobarla.");
   if(!NovelSources.normalized(store.bookTitle(plan.book)).equals(NovelSources.normalized(plan.catalog.details().title)))throw new Exception("El libro cambió desde la revisión.");
   String resume="";int found=0;for(var c:plan.catalog.chapters())if(NovelSources.chapterNumber(c.title())==resumeNumber){resume=c.url();found++;}
   if(resumeNumber>0&&found!=1)throw new Exception("El capítulo para retomar no existe o aparece repetido en la nueva edición.");
   JSONObject snapshot=capture(db,plan.book,store.sourceId(plan.book));backup(db,plan.book,plan.previous,snapshot);
   Map<String,String> mapping=matches(store,plan.book,plan.catalog);Map<String,ContentValues> carried=new HashMap<>();
   try(Cursor c=db.rawQuery("SELECT * FROM chapters WHERE book=?",new String[]{plan.book})){while(c.moveToNext()){ContentValues row=values(c);String next=mapping.get(row.getAsString("url"));if(next!=null)carried.put(next,row);}}
   clear(db,plan.book);
   int order=0;for(var chapter:plan.catalog.chapters()){
    ContentValues row=carried.get(chapter.url());if(row==null)row=new ContentValues();row.put("url",chapter.url());row.put("book",plan.book);row.put("title",chapter.title());row.put("ord",order++);row.put("source_locked",chapter.locked()?1:0);
    db.insertOrThrow("chapters",null,row);
   }
   for(String table:new String[]{"history","translation_versions","translation_failures","invalid_translation_titles"}){
    JSONArray rows=snapshot.getJSONArray(table);for(int i=0;i<rows.length();i++){ContentValues row=values(rows.getJSONObject(i));String next=mapping.get(row.getAsString("url"));if(next==null)continue;row.put("url",next);if(table.equals("translation_versions"))row.remove("id");db.insertOrThrow(table,null,row);}
   }
   ContentValues book=new ContentValues();book.put("source_id",plan.catalog.sourceId());book.put("last",resume);book.put("scroll",0);
   // Restore the old scroll only when the chosen resume chapter is the matched old chapter.
   String oldLast=snapshot.optString("last"),matchedLast=mapping.get(oldLast);
   if(resume.equals(matchedLast))book.put("scroll",snapshot.optInt("scroll"));
   db.update("books",book,"id=?",new String[]{plan.book});db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 static JSONObject capture(SQLiteDatabase db,String book,String source)throws JSONException{
  JSONObject result=new JSONObject();result.put("source",source);
  try(Cursor c=db.rawQuery("SELECT last,scroll FROM books WHERE id=?",new String[]{book})){if(!c.moveToFirst())throw new IllegalStateException("Libro no encontrado");result.put("last",c.getString(0));result.put("scroll",c.getInt(1));}
  for(String table:TABLES){JSONArray rows=new JSONArray();String condition=table.equals("chapters")||table.equals("history")||table.equals("batches")?"book=?":"url IN (SELECT url FROM chapters WHERE book=?)";
   try(Cursor c=db.rawQuery("SELECT * FROM "+table+" WHERE "+condition,new String[]{book})){while(c.moveToNext()){JSONObject row=new JSONObject();for(int col=0;col<c.getColumnCount();col++){Object value=c.isNull(col)?JSONObject.NULL:c.getType(col)==Cursor.FIELD_TYPE_INTEGER?c.getLong(col):c.getType(col)==Cursor.FIELD_TYPE_FLOAT?c.getDouble(col):c.getString(col);row.put(c.getColumnName(col),value);}rows.put(row);}}
   result.put(table,rows);
  }return result;
 }
 private static void backup(SQLiteDatabase db,String book,String source,JSONObject data){ContentValues row=new ContentValues();row.put("id",UUID.randomUUID().toString());row.put("book",book);row.put("source_id",source);row.put("created_at",System.currentTimeMillis());row.put("data",data.toString());db.insertOrThrow("source_backups",null,row);}
 private static void clear(SQLiteDatabase db,String book){
  for(String table:new String[]{"translation_versions","translation_failures","invalid_translation_titles"})db.delete(table,"url IN (SELECT url FROM chapters WHERE book=?)",new String[]{book});
  for(String table:new String[]{"chapters","history","batches"})db.delete(table,"book=?",new String[]{book});
 }
 static void restore(Store store,String book,String backupId)throws Exception{
  SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();try{
   if(!store.activeBook(book))throw new Exception("El libro ya no está en la biblioteca.");JSONObject old;
   try(Cursor c=db.rawQuery("SELECT data FROM source_backups WHERE id=? AND book=?",new String[]{backupId,book})){if(!c.moveToFirst())throw new Exception("Respaldo no encontrado.");old=new JSONObject(c.getString(0));}
   backup(db,book,store.sourceId(book),capture(db,book,store.sourceId(book)));clear(db,book);
   for(String table:TABLES){if(table.equals("batches"))continue;JSONArray rows=old.getJSONArray(table);for(int i=0;i<rows.length();i++){ContentValues row=values(rows.getJSONObject(i));if(table.equals("translation_versions"))row.remove("id");db.insertOrThrow(table,null,row);}}
   ContentValues row=new ContentValues();row.put("source_id",old.getString("source"));row.put("last",old.optString("last"));row.put("scroll",old.optInt("scroll"));db.update("books",row,"id=?",new String[]{book});db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 static ContentValues values(Cursor c){ContentValues v=new ContentValues();for(int i=0;i<c.getColumnCount();i++){String key=c.getColumnName(i);if(c.isNull(i))v.putNull(key);else if(c.getType(i)==Cursor.FIELD_TYPE_INTEGER)v.put(key,c.getLong(i));else if(c.getType(i)==Cursor.FIELD_TYPE_FLOAT)v.put(key,c.getDouble(i));else v.put(key,c.getString(i));}return v;}
 static ContentValues values(JSONObject json)throws JSONException{ContentValues v=new ContentValues();for(Iterator<String> it=json.keys();it.hasNext();){String k=it.next();Object value=json.get(k);if(value==JSONObject.NULL)v.putNull(k);else if(value instanceof Float||value instanceof Double)v.put(k,((Number)value).doubleValue());else if(value instanceof Number)v.put(k,((Number)value).longValue());else v.put(k,String.valueOf(value));}return v;}
}
