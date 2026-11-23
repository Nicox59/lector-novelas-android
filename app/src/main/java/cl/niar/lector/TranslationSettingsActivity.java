package cl.niar.lector;

import android.app.*;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TranslationSettingsActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private TranslationPrefs prefs;
 private EditText model;
 private RadioGroup modes;
 private TextView keyStatus,result;
 private ScrollView scroll;
 private final java.util.List<Button> testButtons=new java.util.ArrayList<>();
 private final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
 private boolean testing;
 private long testStarted;
 private String testEngine;
 private final Runnable tick=new Runnable(){public void run(){if(testing){result.setText("Probando "+NovelTranslator.label(testEngine)+" · "+((System.currentTimeMillis()-testStarted)/1000)+" s…\nEspera el resultado antes de iniciar otra prueba.");timer.postDelayed(this,1000);}}};
 private final String[] modeValues={"auto","gemini",SamsungPackTranslator.ID,"galaxy","mlkit"};
 private final String[] modeLabels={"Automático: Gemini con internet, respaldo local sin conexión","Gemini: esperar si no hay conexión","Samsung local (requiere el paquete chino simplificado)","Galaxy AI / sistema (experimental)","Google local (calidad básica)"};
 private final int[] choiceIds=new int[modeValues.length];
 private static final String SAMPLE="哈利打开灯，戴上放在他身后柜子上的眼镜。达力正在敲门。";
 @Override public void onCreate(Bundle state){
  super.onCreate(state);prefs=new TranslationPrefs(this);getWindow().setStatusBarColor(0xfff5f3ed);getWindow().setNavigationBarColor(0xfff5f3ed);getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f3ed);scroll.setOnApplyWindowInsetsListener((view,insets)->{view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);int padding=(int)(24*getResources().getDisplayMetrics().density);page.setPadding(padding,12,padding,24);page.setBackgroundColor(0xfff5f3ed);scroll.addView(page);setContentView(scroll);
  title(page,"Traducción",26);title(page,"Las traducciones terminadas quedan guardadas para leer sin internet.",15);
  modes=new RadioGroup(this);for(int i=0;i<modeValues.length;i++){RadioButton choice=new RadioButton(this);choiceIds[i]=android.view.View.generateViewId();choice.setId(choiceIds[i]);choice.setText(modeLabels[i]);modes.addView(choice);if(modeValues[i].equals(prefs.mode()))modes.check(choiceIds[i]);}page.addView(modes);
  title(page,"Modelo de Gemini",18);model=new EditText(this);model.setSingleLine();model.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);model.setText(prefs.model());page.addView(model);
  keyStatus=title(page,prefs.hasKey()?"Clave de Gemini guardada en este dispositivo":"Gemini todavía no tiene clave",15);
  button(page,"Guardar / cambiar clave de Gemini",this::keyDialog);
  button(page,"Guardar configuración",()->{try{saveSettings();Toast.makeText(this,"Configuración guardada",Toast.LENGTH_SHORT).show();}catch(Exception e){showError(e);}});
  testButtons.add(button(page,"Probar Gemini con un fragmento",()->test("gemini")));
  testButtons.add(button(page,"Probar Samsung local",()->test(SamsungPackTranslator.ID)));
  testButtons.add(button(page,"Comprobar Galaxy AI",()->test("galaxy")));
  testButtons.add(button(page,"Preparar y probar respaldo local",()->test("mlkit")));
  result=title(page,"Gemini usa internet y la cuota de tu proyecto de Google. Si una respuesta falla o queda incompleta, se conserva la traducción anterior.\n\nEl respaldo automático intenta el servicio del sistema y después Google local. Este último necesita haber descargado su modelo previamente.",15);result.setTextIsSelectable(true);
  button(page,"Volver al lector",this::finish);
 }
 private TextView title(LinearLayout page,String text,int size){TextView view=new TextView(this);view.setText(text);view.setTextSize(size);view.setTextColor(0xff203b37);view.setPadding(0,16,0,16);page.addView(view);return view;}
 private Button button(LinearLayout page,String text,Runnable action){Button button=new Button(this);button.setText(text);button.setOnClickListener(v->action.run());page.addView(button);return button;}
 private void saveSettings(){String selected=model.getText().toString().trim();if(!selected.matches("gemini-[a-zA-Z0-9._-]+"))throw new IllegalArgumentException("Revisa el nombre del modelo Gemini.");int index=0;for(int i=0;i<choiceIds.length;i++)if(choiceIds[i]==modes.getCheckedRadioButtonId())index=i;prefs.save(modeValues[index],selected);}
 private void keyDialog(){
  EditText input=new EditText(this);input.setHint("Pega aquí tu clave de Google AI Studio");input.setSingleLine();input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);input.setSaveEnabled(false);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Clave de Gemini").setMessage("La clave se cifra en este dispositivo y no se incluye en copias de seguridad.").setView(input).setPositiveButton("Guardar",null).setNegativeButton("Cancelar",null).create();
  dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{try{prefs.setApiKey(input.getText().toString());input.setText("");keyStatus.setText("Clave de Gemini guardada en este dispositivo");dialog.dismiss();}catch(Exception e){input.setError("No se pudo guardar la clave. Revisa el formato e intenta otra vez.");}}));
  dialog.setOnDismissListener(v->input.setText(""));dialog.show();
 }
 private void test(String engine){
  if(testing)return;
  try{saveSettings();}catch(Exception e){showError(e);return;}
  testing=true;testStarted=System.currentTimeMillis();testEngine=engine;for(Button button:testButtons)button.setEnabled(false);timer.post(tick);result.post(()->scroll.smoothScrollTo(0,result.getTop()));
  io.execute(()->{
   String message;long start=System.currentTimeMillis();
   try(NovelTranslator translator=new NovelTranslator(this,"Harry Potter / Marvel","哈利 = Harry\n达力 = Dudley\n佩妮 = Petunia",engine)){
    NovelTranslator.Result translation=translator.text(SAMPLE);message=NovelTranslator.label(translation.engine)+" · "+((System.currentTimeMillis()-start)/1000.0)+" s\n\n"+SAMPLE+"\n\n"+translation.text;
   }catch(Exception error){message="No disponible: "+(error.getMessage()==null?error.getClass().getSimpleName():error.getMessage());}
   String report=message;runOnUiThread(()->{testing=false;timer.removeCallbacks(tick);if(!isFinishing()&&!isDestroyed()){for(Button button:testButtons)button.setEnabled(true);result.setText(report);result.post(()->scroll.smoothScrollTo(0,result.getTop()));}});
  });
 }
 private void showError(Exception error){new AlertDialog.Builder(this).setMessage(error.getMessage()).setPositiveButton("Entendido",null).show();}
 @Override protected void onDestroy(){testing=false;timer.removeCallbacks(tick);io.shutdownNow();super.onDestroy();}
}
