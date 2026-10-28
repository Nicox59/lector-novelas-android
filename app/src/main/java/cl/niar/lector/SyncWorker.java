package cl.niar.lector;
import android.content.Context;
import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.work.*;
public class SyncWorker extends Worker {
 public SyncWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
 @NonNull public Result doWork(){Store s=new Store(getApplicationContext());boolean failed=false;try(Cursor c=s.getReadableDatabase().rawQuery("SELECT id FROM books",null)){while(c.moveToNext()){try{s.sync(c.getString(0));}catch(Exception e){failed=true;}}}finally{s.close();}return failed?Result.retry():Result.success();}
}
