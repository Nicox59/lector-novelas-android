package cl.niar.lector;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.android.gms.tasks.Tasks;
import java.util.concurrent.TimeUnit;

public class English implements AutoCloseable {
 private final Translator translator=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.CHINESE).setTargetLanguage(TranslateLanguage.ENGLISH).build());
 public English() throws Exception {try{Tasks.await(translator.downloadModelIfNeeded(new DownloadConditions.Builder().build()),180,TimeUnit.SECONDS);}catch(Exception e){translator.close();throw e;}}
 public String text(String source) throws Exception {
  StringBuilder output=new StringBuilder();
  for(String paragraph:source.split("\\n",-1)){if(!paragraph.isBlank()){for(int start=0;start<paragraph.length();start+=900){if(Thread.currentThread().isInterrupted())throw new InterruptedException();String result=Tasks.await(translator.translate(paragraph.substring(start,Math.min(start+900,paragraph.length()))),60,TimeUnit.SECONDS);if(result.isBlank())throw new Exception("La traducción quedó vacía");output.append(result);}}output.append('\n');}
  return output.toString().trim();
 }
 public void close(){translator.close();}
}
