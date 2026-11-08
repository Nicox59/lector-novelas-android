package cl.niar.lector;
import android.content.Context;
import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.work.*;
import java.util.ArrayList;
public class SyncWorker extends Worker {
 public SyncWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
 @NonNull public Result doWork(){
  boolean failed=false;
  try(Store store=new Store(getApplicationContext())){
   ArrayList<String> books=new ArrayList<>();
   try(Cursor cursor=store.getReadableDatabase().rawQuery("SELECT id FROM books WHERE archived=0",null)){
    while(cursor.moveToNext())books.add(cursor.getString(0));
   }
   for(String id:books){
    try{store.refreshCatalog(id);}catch(Exception error){failed=true;}
   }
  }
  return failed?Result.retry():Result.success();
 }
}
