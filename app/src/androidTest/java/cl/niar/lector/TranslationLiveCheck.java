package cl.niar.lector;

import android.database.Cursor;
import android.test.AndroidTestCase;
import android.util.Log;
import java.io.File;

/** Explicitly armed, device-only diagnostics. Never logs credentials or chapter content. */
public class TranslationLiveCheck extends AndroidTestCase {
 public void testNextUntranslatedChapter() throws Exception {
  File consent=new File(getContext().getCacheDir(),"allow-live-translation-check");
  if(!consent.exists()||!consent.delete())return;
  TranslationPrefs prefs=new TranslationPrefs(getContext());
  try(Store store=new Store(getContext());Cursor c=store.getReadableDatabase().rawQuery("SELECT book,ord,title,original FROM chapters WHERE original IS NOT NULL AND (translation_engine IS NULL OR translation_engine!='gemini' OR translation_model!=?) ORDER BY book,ord LIMIT 1",new String[]{prefs.model()})){
   assertTrue(c.moveToFirst());String book=c.getString(0),title=c.getString(2),original=c.getString(3);
   String input=original.startsWith(title)?title+"\n\n"+original.substring(title.length()).stripLeading():original;
   Log.i("LectorLiveCheck","Chapter order="+c.getInt(1)+", chars="+input.length());
   try{
    GeminiEnglish english=new GeminiEnglish(prefs.apiKey(),prefs.model(),store.bookTitle(book),store.glossary(book));
    String result=english.text(input);Log.i("LectorLiveCheck","Body complete, chars="+result.length());
   }catch(GeminiEnglish.GenerationException e){Log.i("LectorLiveCheck","Generation reason="+GeminiEnglish.safeCode(e.reason));}
   catch(GeminiEnglish.CloudException e){Log.i("LectorLiveCheck","Cloud status="+e.status+", "+e.getMessage());}
  }
 }
}
