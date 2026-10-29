package cl.niar.lector;

import android.database.Cursor;
import android.test.AndroidTestCase;
import java.io.File;

/** Explicitly armed action for the currently open book; otherwise makes no requests. */
public class StartReadingBatch extends AndroidTestCase {
 public void testStartAtChapter34() throws Exception {
  File marker=new File(getContext().getCacheDir(),"allow-start-chapter-34");
  if(!marker.exists()||!marker.delete())return;
  assertEquals("gemini",NovelTranslator.preferred(getContext()));
  try(Store store=new Store(getContext());Cursor c=store.getReadableDatabase().rawQuery("SELECT b.id,c.ord FROM books b JOIN chapters c ON c.url=b.last ORDER BY (SELECT max(visited) FROM history WHERE book=b.id) DESC LIMIT 1",null)){
   assertTrue(c.moveToFirst());assertEquals(33,c.getInt(1));String book=c.getString(0);
   OfflineWorker.startFrom(getContext(),store,book,true,33).getResult().get(15,java.util.concurrent.TimeUnit.SECONDS);
   assertEquals(33,store.batchStart(book));assertEquals(67,store.batchProgress(book)[0]);
  }
 }
}
