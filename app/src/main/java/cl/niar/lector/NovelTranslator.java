package cl.niar.lector;

import android.content.Context;
import android.net.*;
import android.os.Build;

final class NovelTranslator implements AutoCloseable {
 static final class Result {
  final String text,engine,model,fallbackReason,fallbackModel;
  Result(String text,String engine,String model){this(text,engine,model,"","");}
  Result(String text,String engine,String model,String reason,String fallbackModel){this.text=text;this.engine=engine;this.model=model;this.fallbackReason=reason;this.fallbackModel=fallbackModel;}
 }
 private final Context context;
 private final String book,glossary,forced,forcedModel;
 private English local;
 private GalaxyEnglish galaxy;
 private SamsungPackTranslator samsung;
 private String selectedEngine="",selectedModel="";
 NovelTranslator(Context context,String book,String glossary){this(context,book,glossary,"");}
 NovelTranslator(Context context,String book,String glossary,String forced){this(context,book,glossary,forced,"");}
 NovelTranslator(Context context,String book,String glossary,String forced,String forcedModel){this.context=context.getApplicationContext();this.book=book;this.glossary=glossary;this.forced=forced;this.forcedModel=forcedModel;}
 static boolean online(Context context){ConnectivityManager manager=context.getSystemService(ConnectivityManager.class);if(manager==null)return false;NetworkCapabilities caps=manager.getNetworkCapabilities(manager.getActiveNetwork());return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);}
 static String preferred(Context context){TranslationPrefs prefs=new TranslationPrefs(context);String mode=prefs.mode();if(!"auto".equals(mode))return mode;return prefs.hasKey()?"gemini":"mlkit";}
 static String label(String engine){
  if(SamsungPackTranslator.ID.equals(engine))return "Samsung local";
  return "gemini".equals(engine)?"Gemini · nube":"galaxy".equals(engine)?"Galaxy AI / sistema":"Google local · respaldo";
 }
 Result text(String source) throws Exception {
  TranslationPrefs prefs=new TranslationPrefs(context);String engine=!selectedEngine.isEmpty()?selectedEngine:forced.isEmpty()?preferred(context):forced;
  if(SamsungPackTranslator.ID.equals(engine))return samsungText(source);
  if("gemini".equals(engine)){
   if(online(context)){String model=!selectedModel.isEmpty()?selectedModel:forcedModel.isEmpty()?prefs.model():forcedModel;return remember(translateWithFallback(source,model,()->new GeminiEnglish(prefs.apiKey(),model,book,glossary).text(source),()->localText(source)));}
   if(!selectedEngine.isEmpty()||!forced.isEmpty()||!"auto".equals(prefs.mode()))throw new java.io.IOException("Sin internet. La traducción anterior se conserva; retoma cuando vuelva la conexión.");
   engine="local";
  }
  if("galaxy".equals(engine)){
   if(Build.VERSION.SDK_INT<31)throw new IllegalStateException("Galaxy AI / sistema requiere Android 12 o posterior.");
   try{if(galaxy==null)galaxy=new GalaxyEnglish(context);String translated=galaxy.text(source);prefs.galaxyResult(true);return remember(new Result(translated,"galaxy","android-system"));}
   catch(Exception failure){if(!(failure instanceof InterruptedException))prefs.galaxyResult(false);throw failure;}
  }
  if("local".equals(engine)&&Build.VERSION.SDK_INT>=31&&!prefs.galaxyUnavailable()){
   try{if(galaxy==null)galaxy=new GalaxyEnglish(context);String translated=galaxy.text(source);prefs.galaxyResult(true);return remember(new Result(translated,"galaxy","android-system"));}
   catch(Exception failure){if(failure instanceof InterruptedException)throw failure;prefs.galaxyResult(false);if(galaxy!=null){galaxy.close();galaxy=null;}}
  }
  if(local==null)local=new English();return remember(new Result(local.text(source),"mlkit","zh-en"));
 }
 interface TranslationAttempt {String run() throws Exception;}
 static Result translateWithFallback(String source,String model,TranslationAttempt cloud,TranslationAttempt fallback) throws Exception {
  try{return new Result(cloud.run(),"gemini",model);}
  catch(GeminiEnglish.GenerationException blocked){
   try{return new Result(fallback.run(),"mlkit","zh-en",GeminiEnglish.safeCode(blocked.reason),model);}
   catch(InterruptedException interrupted){throw interrupted;}
   catch(Exception failure){throw new java.io.IOException("Gemini no pudo traducir ("+GeminiEnglish.safeCode(blocked.reason)+") y falló el traductor local. Se conserva el contenido anterior.",failure);}
  }
 }
 private String localText(String source) throws Exception {if(local==null)local=new English();return local.text(source);}
 private Result samsungText(String source) throws Exception {
  try{
   if(samsung==null)samsung=new SamsungPackTranslator(context);
   return remember(new Result(samsung.translate(source),SamsungPackTranslator.ID,SamsungPackTranslator.MODEL));
  }catch(InterruptedException|IllegalArgumentException|IllegalStateException error){throw error;}
  catch(Exception|LinkageError error){throw new IllegalStateException("Samsung local no pudo traducir con el paquete de idiomas instalado.",error);}
 }
 private Result remember(Result result){selectedEngine=result.engine;selectedModel=result.model;return result;}
 // Translate only the heading with the local translator, without generative book context.
 String title(String source) throws Exception {if(local==null)local=new English();return TranslationTitles.require(source,local.text(source));}
 public void close(){if(local!=null)local.close();if(galaxy!=null)galaxy.close();if(samsung!=null)samsung.close();}
}
