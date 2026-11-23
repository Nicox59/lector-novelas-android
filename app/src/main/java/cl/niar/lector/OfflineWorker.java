package cl.niar.lector;
import android.content.*;
import android.database.Cursor;
import androidx.work.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class OfflineWorker extends Worker {
 public OfflineWorker(Context c,WorkerParameters p){super(c,p);}
 static String name(String book){return "offline-"+book;}
 static void start(Context context,Store store,String book){start(context,store,book,false);}
 static void start(Context context,Store store,String book,boolean improve){
  startFrom(context,store,book,improve,0);
 }
 static Operation startFrom(Context context,Store store,String book,boolean improve,int start){
  return startRange(context,store,book,improve,start,Math.min(100,store.chapterCount(book))-start);
 }
 static Operation startRange(Context context,Store store,String book,boolean improve,int start,int count){
  store.validateBatchRange(book,start,count);
  TranslationPrefs prefs=new TranslationPrefs(context);String target=improve?NovelTranslator.preferred(context):"",model="gemini".equals(target)?prefs.model():"galaxy".equals(target)?"android-system":"";
  if(SamsungPackTranslator.ID.equals(target))model=SamsungPackTranslator.MODEL;
  if(improve&&"mlkit".equals(target))throw new IllegalStateException("Selecciona Samsung local, Gemini o Galaxy AI en Traducción antes de mejorar el lote.");
  return enqueue(context,store,book,target,model,start,count);
 }
 static void resume(Context context,Store store,String book){
  String target="",model="";try(Cursor c=store.getReadableDatabase().rawQuery("SELECT target,target_model FROM batches WHERE book=?",new String[]{book})){if(c.moveToFirst()){target=c.getString(0);model=c.getString(1);}}
  enqueue(context,store,book,target==null?"":target,model==null?"":model,store.batchStart(book),store.batchCount(book));
 }
 private static Operation enqueue(Context context,Store store,String book,String target,String model,int start,int count){
  store.validateBatchRange(book,start,count);
  if("gemini".equals(target)&&!new TranslationPrefs(context).hasKey())throw new IllegalStateException("Guarda tu clave de Gemini en Traducción.");
  String token=UUID.randomUUID().toString();List<OneTimeWorkRequest> jobs=chapterJobs(store,book,target,model,token,start,count);
  ContentValues v=new ContentValues();v.put("book",book);v.put("token",token);v.put("status","En cola");v.put("error","");v.put("target",target);v.put("target_model",model);v.put("start_index",start);v.put("chapter_count",count);store.getWritableDatabase().insertWithOnConflict("batches",null,v,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
  WorkContinuation chain=WorkManager.getInstance(context).beginUniqueWork(name(book),ExistingWorkPolicy.REPLACE,jobs.get(0));
  for(int i=1;i<jobs.size();i++)chain=chain.then(jobs.get(i));return chain.enqueue();
 }
 static List<OneTimeWorkRequest> chapterJobs(Store store,String book,String target,String model,String token,int start,int count){
  store.validateBatchRange(book,start,count);
  List<OneTimeWorkRequest> jobs=new ArrayList<>();
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url,original FROM chapters WHERE book=? ORDER BY ord LIMIT ? OFFSET ?",new String[]{book,String.valueOf(count),String.valueOf(start)})){
   while(c.moveToNext()){
    boolean needsNetwork=c.isNull(1)||"gemini".equals(target);
    jobs.add(new OneTimeWorkRequest.Builder(OfflineWorker.class)
     .setInputData(new Data.Builder().putString("book",book).putString("url",c.getString(0)).putString("token",token).putString("target",target).putString("model",model).putBoolean("last",c.isLast()).build())
     .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,60,TimeUnit.SECONDS)
     .setConstraints(new Constraints.Builder().setRequiredNetworkType(needsNetwork?NetworkType.CONNECTED:NetworkType.NOT_REQUIRED).build()).build());
   }
  }
  if(jobs.isEmpty())throw new IllegalStateException("No hay capítulos en el tramo seleccionado.");
  return jobs;
 }
 public Result doWork(){
  String book=getInputData().getString("book"),url=getInputData().getString("url"),token=getInputData().getString("token"),target=getInputData().getString("target"),model=getInputData().getString("model");
  if(target==null)target="";if(model==null)model="";
  try(Store store=new Store(getApplicationContext())){
   if(!store.currentBatch(book,token))return Result.success();
   status(store,book,token,"Descargando y traduciendo","");
   try{
    String original,translated,title,titleEn,engine,oldModel;
    try(Cursor c=store.getReadableDatabase().rawQuery("SELECT original,translated,title,title_en,translation_engine,translation_model FROM chapters WHERE url=?",new String[]{url})){
     if(!c.moveToFirst())throw new Exception("Capítulo no encontrado");
     original=c.getString(0);translated=c.getString(1);title=c.getString(2);titleEn=c.getString(3);engine=c.getString(4);oldModel=c.getString(5);
    }
    if(original==null){
     String fetched=store.downloadText(url);
     if(isStopped()||!store.writeForBatch(book,token,()->store.save(url,fetched)))return Result.success();
     original=fetched;
     Thread.sleep(700);
    }
    if(!store.currentBatch(book,token)||isStopped())return Result.success();
    boolean upgrade=!target.isEmpty()&&(!target.equals(engine)||!model.equals(oldModel));
    if(translated==null||upgrade){
     try(NovelTranslator english=new NovelTranslator(getApplicationContext(),store.bookTitle(book),store.glossary(book),target,model)){
      String input=original.startsWith(title)?title+"\n\n"+original.substring(title.length()).stripLeading():original;
      NovelTranslator.Result result=english.text(input);
      if(isStopped()||!store.writeForBatch(book,token,()->{
       if(result.fallbackReason.isEmpty()||translated==null)store.saveTranslation(url,result,null);
       if(!result.fallbackReason.isEmpty())store.recordTranslationFailure(url,"gemini",result.fallbackModel,"Gemini: "+result.fallbackReason+(translated==null?". Se usó traducción local.":". Se conserva la traducción anterior."));
      }))return Result.success();
     }
    }
    finishOrContinue(store,book,token);return Result.success();
   }catch(Exception error){
    if(isStopped()||!store.currentBatch(book,token))return Result.success();
    // A content-specific refusal must not fail the dependent jobs for other chapters.
    if(error instanceof GeminiEnglish.GenerationException){
     String failedModel=model.isEmpty()?new TranslationPrefs(getApplicationContext()).model():model;
     String reason=GeminiEnglish.safeCode(((GeminiEnglish.GenerationException)error).reason);
     if(!store.writeForBatch(book,token,()->store.recordTranslationFailure(url,"gemini",failedModel,"Gemini: "+reason+". Se conserva la versión anterior.")))return Result.success();
     finishOrContinue(store,book,token);return Result.success();
    }
    String message=error.getMessage()==null?"Error de conexión o traducción":error.getMessage();
    boolean temporary=error instanceof java.io.IOException||error instanceof java.util.concurrent.TimeoutException||error instanceof java.util.concurrent.ExecutionException;
    if(error instanceof org.jsoup.HttpStatusException){int code=((org.jsoup.HttpStatusException)error).getStatusCode();temporary=code==429||code>=500;}
    if(error instanceof GeminiEnglish.CloudException)temporary=((GeminiEnglish.CloudException)error).retryable;
    if(temporary&&getRunAttemptCount()<4){status(store,book,token,"Esperando para reintentar automáticamente",message);return Result.retry();}
    status(store,book,token,"Interrumpido",message);return Result.failure();
   }
  }
 }
 void finishOrContinue(Store store,String book,String token){
  int[] progress=store.batchProgress(book);
  if(progress[0]==progress[1])status(store,book,token,"Completado","");
  else if(getInputData().getBoolean("last",false))status(store,book,token,"Finalizado con pendientes","");
  else status(store,book,token,"Traduciendo; los pendientes conservan la versión anterior","");
 }
 void status(Store s,String b,String t,String status,String error){ContentValues v=new ContentValues();v.put("status",status);v.put("error",error);s.getWritableDatabase().update("batches",v,"book=? AND token=?",new String[]{b,t});}
}
