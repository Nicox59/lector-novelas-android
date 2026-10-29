package cl.niar.lector;

import android.content.Context;
import android.icu.util.ULocale;
import android.os.Build;
import android.os.CancellationSignal;
import android.view.translation.*;
import java.util.Collections;
import java.util.concurrent.*;

/** Uses only the public Android translation API; no Samsung private permissions. */
@android.annotation.TargetApi(31)
final class GalaxyEnglish implements AutoCloseable {
 private final Translator translator;
 GalaxyEnglish(Context context) throws Exception {
  if(Build.VERSION.SDK_INT<31)throw new IllegalStateException("La traducción del sistema requiere Android 12 o posterior.");
  TranslationManager manager=context.getSystemService(TranslationManager.class);
  if(manager==null)throw new IllegalStateException("Este dispositivo no ofrece traducción del sistema.");
  CompletableFuture<Translator> pending=new CompletableFuture<>();
  TranslationContext request=new TranslationContext.Builder(new TranslationSpec(ULocale.SIMPLIFIED_CHINESE,TranslationSpec.DATA_FORMAT_TEXT),new TranslationSpec(ULocale.ENGLISH,TranslationSpec.DATA_FORMAT_TEXT)).build();
  manager.createOnDeviceTranslator(request,Runnable::run,value->{if(!pending.complete(value)&&value!=null)value.destroy();});
  Translator created;
  try{created=pending.get(20,TimeUnit.SECONDS);}catch(TimeoutException e){pending.complete(null);throw new IllegalStateException("El servicio del sistema no respondió al iniciar la sesión (20 s). Usa Gemini o Google local.",e);}catch(Exception e){pending.complete(null);throw e;}
  if(created==null)throw new IllegalStateException("El servicio del sistema no admite chino → inglés para esta app.");
  translator=created;
 }
 String text(String source) throws Exception {
  StringBuilder output=new StringBuilder();
  for(String block:GeminiEnglish.blocks(source,1800)){
   if(block.codePoints().noneMatch(Character::isLetterOrDigit)){output.append(block);continue;}
   CompletableFuture<TranslationResponse> pending=new CompletableFuture<>();CancellationSignal cancel=new CancellationSignal();
   TranslationRequest request=new TranslationRequest.Builder().setTranslationRequestValues(Collections.singletonList(TranslationRequestValue.forText(block))).setFlags(TranslationRequest.FLAG_TRANSLATION_RESULT).build();
   TranslationResponse response;
   try{translator.translate(request,cancel,Runnable::run,pending::complete);response=pending.get(40,TimeUnit.SECONDS);}catch(TimeoutException e){throw new IllegalStateException("El servicio del sistema no respondió a la traducción (40 s). Usa Gemini o Google local.",e);}finally{cancel.cancel();}
   if(response.getTranslationStatus()!=TranslationResponse.TRANSLATION_STATUS_SUCCESS||response.getTranslationResponseValues().size()!=1)throw new IllegalStateException("Galaxy AI / sistema no devolvió una traducción utilizable (estado "+response.getTranslationStatus()+"). Usa Gemini o Google local.");
   TranslationResponseValue value=response.getTranslationResponseValues().valueAt(0);
   if(value.getStatusCode()!=TranslationResponseValue.STATUS_SUCCESS||value.getText()==null||value.getText().toString().isBlank())throw new IllegalStateException("El servicio del sistema devolvió texto vacío.");
   if(output.length()>0)output.append("\n\n");output.append(value.getText());
  }
  return output.toString().trim();
 }
 public void close(){translator.destroy();}
}
