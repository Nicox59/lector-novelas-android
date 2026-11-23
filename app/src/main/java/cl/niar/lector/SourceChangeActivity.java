package cl.niar.lector;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import android.database.Cursor;
import androidx.work.WorkManager;
import java.util.*;
import java.util.concurrent.*;

public class SourceChangeActivity extends Activity {
 private Store store;private String book;private EditText link,resume;private TextView review;private Button apply;private SourceChanges.Plan plan;
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 @Override public void onCreate(Bundle state){
  super.onCreate(state);store=new Store(this);book=getIntent().getStringExtra("book");if(book==null||!store.activeBook(book)){finish();return;}
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f3ed);scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,24,24,24);scroll.addView(root);setContentView(scroll);
  button(root,"← Volver",this::finish);label(root,"Cambiar fuente",25);label(root,store.bookTitle(book),18);label(root,"Fuente actual: "+store.sourceLabel(book),15);
  label(root,"Pega la ficha de la misma novela en otra fuente. Se comprobarán el título del libro, el número y el título original de cada capítulo. Los datos anteriores quedarán en un respaldo local.",16);
  link=new EditText(this);link.setHint("Enlace del libro en piaotia.com, xszj o 69shuba");link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);root.addView(link);
  if("中世纪的猎魔人".equals(store.bookTitle(book))&&!store.sourceId(book).startsWith("p"))link.setText("https://www.piaotia.com/bookinfo/11/11526.html");
  button(root,"Buscar otra edición en Piaotia",()->startActivityForResult(new Intent(this,FreeSearchActivity.class).putExtra("source","p").putExtra("query",store.bookTitle(book)).putExtra("choose_source",true),1));
  button(root,"Comprobar nueva fuente",()->prepare(link.getText().toString()));review=label(root,"",16);
  label(root,"Retomar en el capítulo (número del título original)",15);resume=new EditText(this);resume.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);resume.setText("0");root.addView(resume);
  apply=button(root,"Cambiar y guardar respaldo",()->{if(plan==null)return;try{int number=Integer.parseInt(resume.getText().toString());if(number<0)throw new NumberFormatException();SourceChanges.Plan selected=plan;
   new AlertDialog.Builder(this).setTitle("Confirmar cambio de fuente").setMessage("Se usará "+NovelSources.label(selected.catalog().sourceId())+". Solo se reutilizarán capítulos con número y título original coincidentes. La descarga pendiente se detendrá y podrás recuperarla desde Descargas. El respaldo permite volver a la edición anterior.").setNegativeButton("Cancelar",null).setPositiveButton("Cambiar",(d,w)->run("Cambiando fuente…",()->{SourceChanges.apply(store,selected,number);WorkManager.getInstance(this).cancelUniqueWork(OfflineWorker.name(book));return "Fuente actualizada";},()->{setResult(RESULT_OK);finish();})).show();
  }catch(NumberFormatException e){message("Indica un número de capítulo válido. Usa 0 para empezar sin avance.");}});apply.setEnabled(false);
  button(root,"Respaldos de fuentes anteriores",this::backups);
  link.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){plan=null;apply.setEnabled(false);review.setText("Comprueba el enlace antes de cambiar.");}public void afterTextChanged(android.text.Editable e){}});
 }
 private TextView label(LinearLayout root,String value,int size){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(0xff203b37);v.setPadding(0,12,0,12);root.addView(v);return v;}
 private Button button(LinearLayout root,String value,Runnable action){Button v=new Button(this);v.setText(value);v.setOnClickListener(w->action.run());root.addView(v);return v;}
 private void message(String text){if(!isFinishing())new AlertDialog.Builder(this).setMessage(text).setPositiveButton("Entendido",null).show();}
 private void run(String title,Callable<String> work,Runnable after){ProgressDialog progress=new ProgressDialog(this);progress.setMessage(title);progress.setCancelable(false);progress.show();io.execute(()->{try{String message=work.call();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;progress.dismiss();if(after!=null)after.run();Toast.makeText(this,message,Toast.LENGTH_LONG).show();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;progress.dismiss();message(e.getMessage());});}});}
 private void prepare(String url){plan=null;apply.setEnabled(false);run("Comprobando catálogo…",()->{SourceChanges.Plan next=SourceChanges.prepare(store,book,url);runOnUiThread(()->{
   if(isFinishing()||!link.getText().toString().equals(url))return;plan=next;int locked=0;for(var c:next.catalog().chapters())if(c.locked())locked++;
   review.setText("Nueva fuente: "+NovelSources.label(next.catalog().sourceId())+"\nAutor: "+next.catalog().details().author+"\nCatálogo: "+next.catalog().chapters().size()+" capítulos · "+locked+" bloqueados en la fuente\nCoincidencias por número y título: "+next.matches()+"\nTraducciones que se conservarán: "+next.saved()+"\nLecturas coincidentes: "+next.visited()+"\nÚltima lectura: "+(next.lastTitle().isEmpty()?"Sin avance":next.lastTitle())+"\nLos capítulos que no coincidan se guardarán solo en el respaldo. Revisa el capítulo para retomar.");resume.setText(String.valueOf(Math.max(0,NovelSources.chapterNumber(next.lastTitle()))));apply.setEnabled(true);
  });return "Catálogo comprobado";},null);}
 private void backups(){List<String> ids=new ArrayList<>(),labels=new ArrayList<>();try(Cursor c=store.getReadableDatabase().rawQuery("SELECT id,source_id,created_at FROM source_backups WHERE book=? ORDER BY created_at DESC",new String[]{book})){while(c.moveToNext()){ids.add(c.getString(0));labels.add(NovelSources.label(c.getString(1))+" · "+android.text.format.DateFormat.format("dd MMM yyyy HH:mm",c.getLong(2)));}}
  if(ids.isEmpty()){message("Todavía no hay cambios de fuente guardados.");return;}
  new AlertDialog.Builder(this).setTitle("Respaldos locales").setItems(labels.toArray(new String[0]),(d,index)->new AlertDialog.Builder(this).setTitle("¿Restaurar esta edición?").setMessage("Se recuperarán sus capítulos y el avance que tenía en ese momento. La edición actual también quedará respaldada.").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(dialog,w)->run("Restaurando fuente…",()->{SourceChanges.restore(store,book,ids.get(index));WorkManager.getInstance(this).cancelUniqueWork(OfflineWorker.name(book));return "Edición restaurada";},()->{setResult(RESULT_OK);finish();})).show()).setNegativeButton("Cerrar",null).show();
 }
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==1&&result==RESULT_OK&&data!=null){link.setText(data.getStringExtra("url"));prepare(link.getText().toString());}}
 @Override protected void onDestroy(){io.shutdownNow();store.close();super.onDestroy();}
}
