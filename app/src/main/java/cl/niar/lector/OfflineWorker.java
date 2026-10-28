package cl.niar.lector;
import android.content.*;
import android.database.Cursor;
import androidx.work.*;
import java.util.*;

public class OfflineWorker extends Worker {
 public OfflineWorker(Context c,WorkerParameters p){super(c,p);}
 static String name(String book){return "offline-"+book;}
 static void start(Context context,Store store,String book){
  String token=UUID.randomUUID().toString();ContentValues v=new ContentValues();v.put("book",book);v.put("token",token);v.put("status","En cola");v.put("error","");store.getWritableDatabase().insertWithOnConflict("batches",null,v,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
  List<OneTimeWorkRequest> jobs=new ArrayList<>();try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url FROM chapters WHERE book=? ORDER BY ord LIMIT 100",new String[]{book})){while(c.moveToNext()){jobs.add(new OneTimeWorkRequest.Builder(OfflineWorker.class).setInputData(new Data.Builder().putString("book",book).putString("url",c.getString(0)).putString("token",token).build()).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build());}}
  if(jobs.isEmpty())return;WorkContinuation chain=WorkManager.getInstance(context).beginUniqueWork(name(book),ExistingWorkPolicy.REPLACE,jobs.get(0));for(int i=1;i<jobs.size();i++)chain=chain.then(jobs.get(i));chain.enqueue();
 }
 public Result doWork(){String book=getInputData().getString("book"),url=getInputData().getString("url"),token=getInputData().getString("token");try(Store s=new Store(getApplicationContext())){
   if(!current(s,book,token))return Result.success();status(s,book,token,"Descargando y traduciendo","");
   try{String original=null,translated=null,title=null,titleEn=null;try(Cursor c=s.getReadableDatabase().rawQuery("SELECT original,translated,title,title_en FROM chapters WHERE url=?",new String[]{url})){if(!c.moveToFirst())throw new Exception("Capítulo no encontrado");original=c.getString(0);translated=c.getString(1);title=c.getString(2);titleEn=c.getString(3);}
    if(original==null){original=s.download(url);Thread.sleep(700);}if(!current(s,book,token)||isStopped())return Result.success();
    if(translated==null||titleEn==null){try(English english=new English()){ContentValues v=new ContentValues();if(translated==null)v.put("translated",english.text(original));if(titleEn==null)v.put("title_en",english.text(title));if(!current(s,book,token)||isStopped())return Result.success();s.getWritableDatabase().update("chapters",v,"url=?",new String[]{url});}}
    try(Cursor c=s.getReadableDatabase().rawQuery("SELECT count(*) FROM (SELECT translated FROM chapters WHERE book=? ORDER BY ord LIMIT 100) WHERE translated IS NULL",new String[]{book})){c.moveToFirst();if(c.getInt(0)==0)status(s,book,token,"Completado","");}return Result.success();
   }catch(Exception e){if(isStopped()||!current(s,book,token))return Result.success();String error=e.getMessage()==null?"Error de conexión o traducción":e.getMessage();boolean temporary=e instanceof java.io.IOException||e instanceof java.util.concurrent.TimeoutException||e instanceof java.util.concurrent.ExecutionException; if(e instanceof org.jsoup.HttpStatusException){int code=((org.jsoup.HttpStatusException)e).getStatusCode();temporary=code==429||code>=500;}if(temporary&&getRunAttemptCount()<3){status(s,book,token,"Reintentando automáticamente",error);return Result.retry();}status(s,book,token,"Interrumpido",error);return Result.failure();}
  }}
 boolean current(Store s,String b,String t){try(Cursor c=s.getReadableDatabase().rawQuery("SELECT token,status FROM batches WHERE book=?",new String[]{b})){return c.moveToFirst()&&t.equals(c.getString(0))&&!"Pausado".equals(c.getString(1));}}
 void status(Store s,String b,String t,String status,String error){ContentValues v=new ContentValues();v.put("status",status);v.put("error",error);s.getWritableDatabase().update("batches",v,"book=? AND token=?",new String[]{b,t});}
}
