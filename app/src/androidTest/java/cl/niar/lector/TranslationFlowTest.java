package cl.niar.lector;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.test.AndroidTestCase;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;

public class TranslationFlowTest extends AndroidTestCase {
 public void testTruncatedResponseCannotBecomeSavedTranslation() throws Exception {
  JSONObject partial=new JSONObject("{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\",\"content\":{\"parts\":[{\"text\":\"Only half a chapter\"}]}}]}");
  try{GeminiEnglish.parse(partial);fail("An incomplete translation must be rejected");}catch(java.io.IOException expected){assertTrue(expected.getMessage().contains("incompleta"));}
 }
 public void testThinkingIsNotPartOfTheNovel() throws Exception {
  JSONObject response=new JSONObject("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"thought\":true,\"text\":\"Internal analysis\"},{\"text\":\"Harry switched on the light.\"}]}}]}");
  assertEquals("Harry switched on the light.",GeminiEnglish.parse(response));
  try{GeminiEnglish.parse(new JSONObject("{\"candidates\":[]}"));fail("Blocked output is not a translation");}catch(java.io.IOException expected){}
 }
 public void testRecitationAndPromptBlocksKeepTheirReason() throws Exception {
  for(String json:new String[]{"{\"candidates\":[{\"finishReason\":\"RECITATION\"}]}","{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"}){
   try{GeminiEnglish.parse(new JSONObject(json));fail("Blocked text must not become a translation");}
   catch(GeminiEnglish.GenerationException expected){assertTrue(expected.reason.equals("RECITATION")||expected.reason.equals("SAFETY"));assertTrue(expected.getMessage().contains(expected.reason));}
  }
 }
 public void testBlockedGeminiUsesWholeChapterLocally() throws Exception {
  String original="第一段\n第二段";final String[] received={null};
  NovelTranslator.Result result=NovelTranslator.translateWithFallback(original,"model",()->{throw new GeminiEnglish.GenerationException("PROHIBITED_CONTENT");},()->{received[0]=original;return "First paragraph\nSecond paragraph";});
  assertEquals(original,received[0]);assertEquals("mlkit",result.engine);assertEquals("model",result.fallbackModel);assertEquals("PROHIBITED_CONTENT",result.fallbackReason);assertEquals("First paragraph\nSecond paragraph",result.text);
  try{NovelTranslator.translateWithFallback(original,"model",()->{throw new GeminiEnglish.GenerationException("PROHIBITED_CONTENT");},()->{throw new Exception("offline model failed");});fail("Fallback failure must propagate");}catch(java.io.IOException expected){assertTrue(expected.getMessage().contains("local"));}
  final boolean[] used={false};try{NovelTranslator.translateWithFallback(original,"model",()->{throw GeminiEnglish.cloudError(429,new JSONObject());},()->{used[0]=true;return "unexpected";});fail("429 must retain retry behavior");}catch(GeminiEnglish.CloudException expected){assertFalse(used[0]);}
 }
 public void testBlockedGeminiFallsBackToRealMlKit() throws Exception {
  String source="你好，世界。";
  try(English local=new English()){
   NovelTranslator.Result result=NovelTranslator.translateWithFallback(source,"model",()->{throw new GeminiEnglish.GenerationException("PROHIBITED_CONTENT");},()->local.text(source));
   assertEquals("mlkit",result.engine);assertEquals("PROHIBITED_CONTENT",result.fallbackReason);assertFalse(result.text.isBlank());assertFalse(source.equals(result.text));
  }
 }
 public void testRateLimitsSeparateDailyQuotaAndTransientErrors() throws Exception {
  JSONObject daily=new JSONObject("{\"error\":{\"message\":\"secret must not appear\",\"details\":[{\"violations\":[{\"quotaId\":\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\"}]}]}}");
  GeminiEnglish.CloudException error=GeminiEnglish.cloudError(429,daily);assertFalse(error.retryable);assertTrue(error.getMessage().contains("diaria"));assertFalse(error.getMessage().contains("secret"));
  assertTrue(GeminiEnglish.cloudError(429,new JSONObject()).retryable);assertTrue(GeminiEnglish.cloudError(503,new JSONObject()).retryable);assertFalse(GeminiEnglish.cloudError(403,new JSONObject()).retryable);
 }
 public void testChunkingRetainsChineseAndSupplementaryCharacters(){
  StringBuilder input=new StringBuilder();for(int i=0;i<1000;i++)input.append("哈利😀。\n\n");
  List<String> chunks=GeminiEnglish.blocks(input.toString(),241);assertEquals(input.toString(),String.join("",chunks));
  for(String chunk:chunks){assertTrue(chunk.length()<=241);assertFalse(Character.isHighSurrogate(chunk.charAt(chunk.length()-1)));assertFalse(Character.isLowSurrogate(chunk.charAt(0)));}
 }
 private static final class MemoryStore extends Store {
  final SQLiteDatabase db=SQLiteDatabase.create(null);
  MemoryStore(Context context){super(context);}
  @Override public SQLiteDatabase getReadableDatabase(){return db;}
  @Override public SQLiteDatabase getWritableDatabase(){return db;}
  @Override public synchronized void close(){db.close();super.close();}
 }
 public void testVersionFourUpgradeAndRetranslationPreserveOriginalAndProgress(){
  try(MemoryStore store=new MemoryStore(getContext())){
   SQLiteDatabase db=store.db;
   db.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY,title TEXT,last TEXT,scroll INTEGER,title_en TEXT)");
   db.execSQL("CREATE TABLE chapters(url TEXT PRIMARY KEY,book TEXT,title TEXT,ord INTEGER,original TEXT,translated TEXT,title_en TEXT)");
   db.execSQL("CREATE TABLE history(url TEXT PRIMARY KEY,book TEXT,scroll INTEGER,fraction REAL,visited INTEGER)");
   db.execSQL("CREATE TABLE batches(book TEXT PRIMARY KEY,token TEXT,status TEXT,error TEXT)");
   db.execSQL("INSERT INTO books VALUES('b','哈利','u',123,'Harry')");
   db.execSQL("INSERT INTO chapters VALUES('u','b','第1章',0,'原文😀','old text','old title')");
   db.execSQL("INSERT INTO history VALUES('u','b',123,0.39,1000)");
   store.onUpgrade(db,4,5);
   store.saveTranslation("u",new NovelTranslator.Result("Complete new text","gemini","test-model"),"new title");
   try(Cursor c=db.rawQuery("SELECT original,translated,translation_engine FROM chapters",null)){assertTrue(c.moveToFirst());assertEquals("原文😀",c.getString(0));assertEquals("Complete new text",c.getString(1));assertEquals("gemini",c.getString(2));}
   try(Cursor c=db.rawQuery("SELECT translated,engine FROM translation_versions",null)){assertTrue(c.moveToFirst());assertEquals("old text",c.getString(0));assertEquals("mlkit",c.getString(1));}
   try(Cursor c=db.rawQuery("SELECT scroll,fraction,visited FROM history",null)){assertTrue(c.moveToFirst());assertEquals(123,c.getInt(0));assertEquals(0.39,c.getDouble(1));assertEquals(1000,c.getLong(2));}
   try{store.saveTranslation("u",new NovelTranslator.Result(" ","gemini","test-model"),null);fail("Empty output must not replace a chapter");}catch(IllegalArgumentException expected){}
   db.execSQL("INSERT INTO batches(book,target,target_model) VALUES('b','gemini','different-model')");assertEquals(0,store.batchProgress("b")[1]);
   db.execSQL("UPDATE batches SET target_model='test-model'");assertEquals(1,store.batchProgress("b")[1]);
  }
 }
 public void testVersionOneMigrationCreatesMissingExtras(){
  try(MemoryStore store=new MemoryStore(getContext())){store.db.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY,title TEXT,last TEXT,scroll INTEGER)");store.db.execSQL("CREATE TABLE chapters(url TEXT PRIMARY KEY,book TEXT,title TEXT,ord INTEGER,original TEXT,translated TEXT)");store.onUpgrade(store.db,1,5);assertTrue(Store.hasColumn(store.db,"books","glossary"));assertTrue(Store.hasColumn(store.db,"batches","target"));assertTrue(Store.hasColumn(store.db,"chapters","translation_engine"));}
 }
 public void testVersionFiveMigrationAndPendingChaptersPreserveSavedText(){
  try(MemoryStore store=new MemoryStore(getContext())){
   SQLiteDatabase db=store.db;store.onCreate(db);db.execSQL("DROP TABLE translation_failures");
   db.execSQL("INSERT INTO books(id,title,last,scroll) VALUES('b','Book','u',123)");
   db.execSQL("INSERT INTO chapters(url,book,title,ord,original,translated,title_en,translation_engine,translation_model) VALUES('u','b','title',8,'source','old translation','old title','mlkit','zh-en')");
   db.execSQL("INSERT INTO batches(book,target,target_model) VALUES('b','gemini','model')");
   store.onUpgrade(db,5,6);
   store.recordTranslationFailure("u","gemini","model","RECITATION");
   assertTrue(store.batchIssues("b").contains("Cap. 9: RECITATION"));assertEquals(0,store.batchProgress("b")[1]);
   try(Cursor c=db.rawQuery("SELECT original,translated FROM chapters WHERE url='u'",null)){assertTrue(c.moveToFirst());assertEquals("source",c.getString(0));assertEquals("old translation",c.getString(1));}
   store.saveTranslation("u",new NovelTranslator.Result("complete","gemini","model"),"title");
   assertEquals("",store.batchIssues("b"));assertEquals(1,store.batchProgress("b")[1]);
   try(Cursor c=db.rawQuery("SELECT last,scroll FROM books",null)){assertTrue(c.moveToFirst());assertEquals("u",c.getString(0));assertEquals(123,c.getInt(1));}
  }
 }
 public void testRangeFrom34Through100AndTitlesArePreserved(){
  try(MemoryStore store=new MemoryStore(getContext())){
   SQLiteDatabase db=store.db;store.onCreate(db);db.execSQL("INSERT INTO books(id,title,last,scroll) VALUES('b','Book','u33',123)");
   for(int i=0;i<110;i++){android.content.ContentValues v=new android.content.ContentValues();v.put("url","u"+i);v.put("book","b");v.put("ord",i);v.put("title","Chapter "+(i+1));v.put("title_en","Offline title "+(i+1));v.put("original","original");v.put("translated","old");v.put("translation_engine",i==33?"gemini":"mlkit");v.put("translation_model",i==33?"model":"zh-en");db.insertOrThrow("chapters",null,v);}
   db.execSQL("INSERT INTO batches(book,target,target_model,start_index,chapter_count) VALUES('b','gemini','model',33,67)");
   assertEquals(67,store.batchProgress("b")[0]);assertEquals(1,store.batchProgress("b")[1]);
   store.recordTranslationFailure("u8","gemini","model","earlier");store.recordTranslationFailure("u34","gemini","model","current");store.recordTranslationFailure("u100","gemini","model","later");
   assertFalse(store.batchIssues("b").contains("earlier"));assertTrue(store.batchIssues("b").contains("current"));assertFalse(store.batchIssues("b").contains("later"));
   store.saveTranslation("u34",new NovelTranslator.Result("improved","gemini","model"),null);
   try(Cursor c=db.rawQuery("SELECT title_en,translated FROM chapters WHERE url='u34'",null)){assertTrue(c.moveToFirst());assertEquals("Offline title 35",c.getString(0));assertEquals("improved",c.getString(1));}
   try(Cursor c=db.rawQuery("SELECT title_en,translated FROM translation_versions WHERE url='u34'",null)){assertTrue(c.moveToFirst());assertEquals("Offline title 35",c.getString(0));assertEquals("old",c.getString(1));}
   assertEquals(2,store.batchProgress("b")[1]);assertEquals("",store.batchIssues("b"));
  }
 }
 public void testApiKeyRoundTripIsEncryptedAndExcludedFromBackup() throws Exception {
  File directory=new File(getContext().getCacheDir(),"key-test-"+UUID.randomUUID());assertTrue(directory.mkdir());
  Context context=new ContextWrapper(getContext()){@Override public File getNoBackupFilesDir(){return directory;}};
  TranslationPrefs prefs=new TranslationPrefs(context);String secret="test-secret-not-a-real-api-key-0123456789";
  try{prefs.setApiKey(secret);assertEquals(secret,prefs.apiKey());byte[] bytes=Files.readAllBytes(new File(directory,"gemini-key.enc").toPath());assertFalse(new String(bytes,StandardCharsets.UTF_8).contains(secret));}finally{prefs.forgetKey();directory.delete();}
 }
}
